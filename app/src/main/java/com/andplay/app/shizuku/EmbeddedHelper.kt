package com.andplay.app.shizuku

import android.content.AttributionSource
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.os.Parcel
import android.os.Process
import android.os.SystemClock
import androidx.annotation.StringRes
import com.andplay.app.R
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

    @StringRes
    fun setup(
        context: Context,
        port: Int?,
        code: String,
    ): Int {
        if (port != null) {
            val paired =
                runCatching { pair(context, port, code) }
                    .onFailure { android.util.Log.w("AndplayHelper", "Wireless debugging pairing failed: ${it.javaClass.simpleName}") }
                    .getOrDefault(false)
            if (!paired) return R.string.andplay_helper_pair_failed
        }
        return if (start(context, timeoutMs = 6_000)) R.string.andplay_helper_ready else R.string.andplay_helper_failed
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
            val port = discoverPort(context, (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0) / 2)
            if (port == null) {
                android.util.Log.w("AndplayHelper", "Local wireless debugging service was not discovered")
                return false
            }
            val apk = shellQuote(context.applicationInfo.sourceDir)
            val entry = EmbeddedHelperMain::class.java.name
            val command =
                "CLASSPATH=$apk nohup app_process /system/bin --nice-name=andplay_helper $entry " +
                    "${shellQuote(context.packageName)} ${Process.myUid()} ${launch.token} </dev/null >/dev/null 2>&1 & wait $!"
            AdbClient(LOOPBACK, port, adbKey, deadline).use { client ->
                client.connect()
                client.startShellCommand(command)
                // Keep the ADB shell alive until the child has attached and can survive its disconnect.
                launch.completion.await((deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0), TimeUnit.MILLISECONDS)
            }
            ready
        } catch (e: Exception) {
            android.util.Log.w("AndplayHelper", "Wireless debugging start failed: ${e.javaClass.simpleName}")
            false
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
        val resolved = java.util.concurrent.CopyOnWriteArrayList<NsdManager.ServiceInfoCallback>()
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
                        if (Build.VERSION.SDK_INT >= 34) {
                            val callback =
                                object : NsdManager.ServiceInfoCallback {
                                    override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) = Unit

                                    override fun onServiceUpdated(info: NsdServiceInfo) {
                                        if (info.hostAddresses.any { it.isLoopbackAddress || it in localAddresses }) {
                                            results.offer(info.port)
                                        }
                                    }

                                    override fun onServiceLost() = Unit

                                    override fun onServiceInfoCallbackUnregistered() = Unit
                                }
                            resolved.add(callback)
                            nsd.registerServiceInfoCallback(info, context.mainExecutor, callback)
                        } else {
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
            }
        nsd.discoverServices("_adb-tls-connect._tcp", NsdManager.PROTOCOL_DNS_SD, listener)
        return try {
            results.poll(timeoutMs, TimeUnit.MILLISECONDS)?.takeIf { it in 1..65535 }
        } finally {
            runCatching { nsd.stopServiceDiscovery(listener) }
            if (Build.VERSION.SDK_INT >= 34) resolved.forEach { runCatching { nsd.unregisterServiceInfoCallback(it) } }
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
        val input = CarInputServiceImpl(systemContext.createPackageContext(packageName, 0), ownerUid)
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
                            process.inputStream.use { stream ->
                                val output = java.io.ByteArrayOutputStream()
                                val chunk = ByteArray(4096)
                                val limit = 128 * 1024
                                while (output.size() < limit) {
                                    val count = stream.read(chunk, 0, minOf(chunk.size, limit - output.size()))
                                    if (count == -1) break
                                    output.write(chunk, 0, count)
                                }
                                output.toByteArray().decodeToString().trim()
                            }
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
        val authority = "$packageName${EmbeddedHelper.AUTHORITY}"
        val extras = Bundle().apply { putBinder("helper", service) }
        val owner = deliverBinder(authority, ownerUid, token, extras)?.getBinder("owner") ?: return
        android.util.Log.i("AndplayHelper", "App-private shell service attached")
        owner.linkToDeath({ Process.killProcess(Process.myPid()) }, 0)
        Looper.loop()
    }

    // Like Shizuku's ServiceStarter, use the provider API for shell processes without an app thread.
    private fun deliverBinder(
        authority: String,
        ownerUid: Int,
        token: String,
        extras: Bundle,
    ): Bundle? {
        val am = Class.forName("android.app.ActivityManager").getMethod("getService").invoke(null)
        val api = Class.forName("android.app.IActivityManager")
        val handle = Binder()
        val user =
            android.os.UserHandle
                .getUserHandleForUid(Process.myUid())
                .hashCode()
        val holder =
            api
                .getMethod(
                    "getContentProviderExternal",
                    String::class.java,
                    Int::class.javaPrimitiveType,
                    IBinder::class.java,
                    String::class.java,
                ).invoke(am, authority, user, handle, authority) ?: return null
        return try {
            val provider = holder.javaClass.getField("provider").get(holder)
            val caller = AttributionSource.Builder(Process.myUid()).setPackageName("com.android.shell").build()
            Class
                .forName("android.content.IContentProvider")
                .getMethod(
                    "call",
                    AttributionSource::class.java,
                    String::class.java,
                    String::class.java,
                    String::class.java,
                    Bundle::class.java,
                ).invoke(provider, caller, authority, "attach", token, extras) as? Bundle
        } finally {
            api
                .getMethod(
                    "removeContentProviderExternalAsUser",
                    String::class.java,
                    IBinder::class.java,
                    Int::class.javaPrimitiveType,
                ).invoke(am, authority, handle, user)
        }
    }
}
