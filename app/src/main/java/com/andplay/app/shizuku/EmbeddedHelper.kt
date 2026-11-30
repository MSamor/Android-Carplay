package com.andplay.app.shizuku

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import com.andplay.app.shizuku.adb.AdbClient
import com.andplay.app.shizuku.adb.AdbKey
import com.andplay.app.shizuku.adb.AdbPairingClient
import com.andplay.app.shizuku.adb.PreferenceAdbKeyStore
import java.net.NetworkInterface
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Starts the app-private shell service using Android's user-authorized Wireless debugging. */
internal object EmbeddedHelper {
    internal const val AUTHORITY = ".andplay-helper"
    internal const val SHELL_UID = 2000
    private const val LOOPBACK = "127.0.0.1"
    private const val PREFS = "andplay_wireless_debugging"
    private val starting = AtomicBoolean(false)
    private val owner = Binder()
    private var pending: Launch? = null

    private class Launch(
        val token: String = UUID.randomUUID().toString(),
        val completion: CountDownLatch = CountDownLatch(1),
    )

    @Volatile private var helper: IEmbeddedHelper? = null

    @Volatile var carInput: ICarInput? = null
        private set

    val ready: Boolean get() = helper?.asBinder()?.isBinderAlive == true && carInput != null

    fun isPaired(context: Context): Boolean = prefs(context).getBoolean("paired", false)

    fun pair(
        context: Context,
        port: Int,
        code: String,
    ): Boolean {
        if (port !in 1..65535 || !code.matches(Regex("[0-9]{6}"))) return false
        val paired = AdbPairingClient(LOOPBACK, port, code, key(context), 4_000).use { it.start() }
        if (paired) prefs(context).edit().putBoolean("paired", true).apply()
        return paired
    }

    fun start(
        context: Context,
        timeoutMs: Int = 3_000,
    ): Boolean {
        if (ready) return true
        if (!isPaired(context) || !starting.compareAndSet(false, true)) return false
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        val launch = Launch()
        synchronized(this) { pending = launch }
        return try {
            val adbKey = key(context)
            val port = discoverPort(context, (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0) / 2) ?: return false
            val remaining = (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(1).toInt()
            val apk = shellQuote(context.applicationInfo.sourceDir)
            val entry = EmbeddedHelperMain::class.java.name
            val command =
                "CLASSPATH=$apk app_process /system/bin --nice-name=andplay_helper $entry " +
                    "${shellQuote(context.packageName)} ${Process.myUid()} ${launch.token} </dev/null >/dev/null 2>&1 &"
            AdbClient(LOOPBACK, port, adbKey, remaining).use { client ->
                client.connect()
                client.shellCommand(command, null)
            }
            launch.completion.await((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            ready
        } finally {
            synchronized(this) { if (pending === launch) pending = null }
            starting.set(false)
        }
    }

    fun attach(
        token: String?,
        binder: IBinder,
    ): IBinder? {
        val remote = IEmbeddedHelper.Stub.asInterface(binder)
        val launch = synchronized(this) { pending?.takeIf { it.token == token } } ?: return null
        val input = remote.carInput ?: return null
        synchronized(this) {
            if (pending !== launch || !binder.isBinderAlive) return null
            binder.linkToDeath({
                synchronized(this) {
                    if (helper === remote) {
                        helper = null
                        carInput = null
                    }
                }
            }, 0)
            helper = remote
            carInput = input
            pending = null
            launch.completion.countDown()
        }
        return owner
    }

    fun execute(
        command: String,
        timeoutMs: Long,
    ): Shell.Result? {
        val remote = helper ?: return null
        return runCatching {
            val reply = remote.runCommand(command, timeoutMs)
            Shell.Result(reply.getInt("status", -1), reply.getString("output").orEmpty())
        }.getOrElse { Shell.Result(-1, "Instrument service disconnected") }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(context: Context) = AdbKey(PreferenceAdbKeyStore(prefs(context)), "andplay")

    private fun shellQuote(value: String) = "'${value.replace("'", "'\\''")}'"

    @Suppress("DEPRECATION")
    private fun discoverPort(
        context: Context,
        timeoutMs: Long,
    ): Int? {
        val nsd = context.getSystemService(NsdManager::class.java) ?: return null
        val localAddresses =
            NetworkInterface
                .getNetworkInterfaces()
                ?.toList()
                .orEmpty()
                .flatMap { it.inetAddresses.toList() }
                .toSet()
        val results = java.util.concurrent.LinkedBlockingQueue<Int>()
        val listener =
            object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) = Unit

                override fun onDiscoveryStopped(serviceType: String) = Unit

                override fun onStartDiscoveryFailed(
                    serviceType: String,
                    errorCode: Int,
                ) {
                    results.offer(0)
                }

                override fun onStopDiscoveryFailed(
                    serviceType: String,
                    errorCode: Int,
                ) = Unit

                override fun onServiceLost(info: NsdServiceInfo) = Unit

                override fun onServiceFound(info: NsdServiceInfo) {
                    runCatching {
                        nsd.resolveService(
                            info,
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(
                                    info: NsdServiceInfo,
                                    errorCode: Int,
                                ) = Unit

                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    val address = info.host ?: return
                                    if (address.isLoopbackAddress || address in localAddresses) results.offer(info.port)
                                }
                            },
                        )
                    }
                }
            }
        nsd.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
        return try {
            results.poll(timeoutMs, TimeUnit.MILLISECONDS)?.takeIf { it in 1..65535 }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
        }
    }
}

/** The provider accepts a one-time callback only from the Android shell UID. */
class EmbeddedHelperProvider : ContentProvider() {
    override fun onCreate() = true

    override fun call(
        method: String,
        arg: String?,
        extras: Bundle?,
    ): Bundle? {
        if (Binder.getCallingUid() != EmbeddedHelper.SHELL_UID || method != "attach") return null
        val binder = extras?.getBinder("helper") ?: return null
        val identity = Binder.clearCallingIdentity()
        return try {
            val owner = EmbeddedHelper.attach(arg, binder) ?: return null
            Bundle().apply { putBinder("owner", owner) }
        } finally {
            Binder.restoreCallingIdentity(identity)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(
        uri: Uri,
        values: ContentValues?,
    ): Uri? = null

    override fun delete(
        uri: Uri,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ) = 0
}

/** Entrypoint loaded from this APK by app_process under the locally paired shell identity. */
object EmbeddedHelperMain {
    @JvmStatic
    fun main(arguments: Array<String>) {
        check(Process.myUid() == EmbeddedHelper.SHELL_UID)
        val (packageName, uid, token) = arguments
        val ownerUid = uid.toInt()
        Looper.prepareMainLooper()
        val activityThread = Class.forName("android.app.ActivityThread")
        val thread = activityThread.getMethod("systemMain").invoke(null)
        val systemContext = activityThread.getMethod("getSystemContext").invoke(thread) as Context
        check(systemContext.packageManager.getApplicationInfo(packageName, 0).uid == ownerUid)
        val shellContext = systemContext.createPackageContext("com.android.shell", 0)
        val input = CarInputServiceImpl(systemContext.createPackageContext(packageName, 0))
        val service =
            object : IEmbeddedHelper.Stub() {
                override fun onTransact(
                    code: Int,
                    data: Parcel,
                    reply: Parcel?,
                    flags: Int,
                ): Boolean {
                    if (Binder.getCallingUid() != ownerUid) throw SecurityException("Wrong caller")
                    return super.onTransact(code, data, reply, flags)
                }

                override fun getCarInput() = input

                override fun runCommand(
                    command: String,
                    timeoutMs: Long,
                ): Bundle {
                    val process = ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start()
                    val read =
                        FutureTask {
                            process.inputStream.use { it.readNBytes(128 * 1024).decodeToString().trim() }
                        }
                    Thread(read, "andplay-shell-output").apply {
                        isDaemon = true
                        start()
                    }
                    return try {
                        val timeout = timeoutMs.coerceIn(1, 30_000)
                        val output = read.get(timeout, TimeUnit.MILLISECONDS)
                        val exitCode = if (process.waitFor(250, TimeUnit.MILLISECONDS)) process.exitValue() else -1
                        Bundle().apply {
                            putInt("status", exitCode)
                            putString("output", output)
                        }
                    } finally {
                        process.destroyForcibly()
                    }
                }
            }
        val uri = Uri.parse("content://$packageName${EmbeddedHelper.AUTHORITY}")
        val extras = Bundle().apply { putBinder("helper", service) }
        val owner = shellContext.contentResolver.call(uri, "attach", token, extras)?.getBinder("owner") ?: return
        owner.linkToDeath({ Process.killProcess(Process.myPid()) }, 0)
        Looper.loop()
    }
}
