package com.andplay.app.session

import android.content.Context
import android.os.SystemClock
import com.andplay.app.airplay.AirPlayClient
import com.andplay.app.shizuku.CarInputClient
import com.andplay.app.shizuku.EmbeddedHelper
import com.andplay.app.shizuku.ShizukuGate
import com.andplay.app.util.Bg
import com.andplay.app.video.PhoneMinimapSource
import com.andplay.app.video.ScreenVideoBench
import com.andplay.app.video.UsbMinimapSource
import com.andplay.app.video.VideoSender

internal fun startPhoneClusterWhenReady(
    context: Context,
    scope: AttemptScope,
    client: AirPlayClient,
    sessionKey: ByteArray?,
    host: String,
    keepAliveWithStats: Boolean,
    log: (String) -> Unit,
) {
    val app = context.applicationContext
    val generation = client.connectionGeneration

    fun isActive(): Boolean = scope.isActive && client.isConnectionCurrent(generation) && !client.controlChannelClosed

    client.markPhoneClusterStarting(generation, starting = true)
    Bg.run("phone-cluster-start") {
        try {
            val serviceReady =
                awaitPhoneClusterService(
                    isActive = ::isActive,
                    nowMs = SystemClock::elapsedRealtime,
                    sleep = scope::sleep,
                    serviceState = {
                        if (ShizukuGate.state(app) == ShizukuGate.State.READY) {
                            CarInputClient.ensure(app)
                            if (CarInputClient.service?.asBinder()?.isBinderAlive == true) {
                                PhoneClusterServiceState.READY
                            } else {
                                PhoneClusterServiceState.BINDING
                            }
                        } else {
                            PhoneClusterServiceState.WAITING
                        }
                    },
                    helperPaired = { EmbeddedHelper.isPaired(app) },
                    startHelper = { EmbeddedHelper.start(app, EmbeddedHelper.StartSource.AUTO) },
                    log = log,
                )
            if (serviceReady && isActive()) {
                log("CLUSTER: 地图服务已就绪——在当前 CarPlay 会话启动仪表导航")
                startClusterVideo(client, sessionKey, host, keepAliveWithStats, log, phoneMinimap = app, generation = generation)
            }
        } finally {
            client.markPhoneClusterStarting(generation, starting = false)
        }
    }
}

internal enum class PhoneClusterServiceState { READY, BINDING, WAITING }

internal fun awaitPhoneClusterService(
    isActive: () -> Boolean,
    nowMs: () -> Long,
    sleep: (Long) -> Boolean,
    serviceState: () -> PhoneClusterServiceState,
    helperPaired: () -> Boolean,
    startHelper: () -> Unit,
    log: (String) -> Unit,
): Boolean {
    var nextHelperStartAt = 0L
    var bindingSince: Long? = null
    var loggedWaiting = false
    while (isActive()) {
        val state = serviceState()
        if (state == PhoneClusterServiceState.READY) return isActive()
        if (!loggedWaiting) {
            log("CLUSTER: 等待仪表辅助服务或 Shizuku 授权，就绪后将自动启动仪表导航")
            loggedWaiting = true
        }

        val now = nowMs()
        bindingSince = if (state == PhoneClusterServiceState.BINDING) bindingSince ?: now else null
        val waitingForBinding = bindingSince?.let { now - it < 8_000L } == true
        if (!waitingForBinding && now >= nextHelperStartAt && helperPaired()) {
            if (!isActive()) return false
            startHelper()
            nextHelperStartAt = nowMs() + 5_000L
            continue
        }
        if (!sleep(500L)) return false
    }
    return false
}

internal fun startClusterVideo(
    client: AirPlayClient,
    sessionKey: ByteArray?,
    host: String,
    keepAliveWithStats: Boolean,
    log: (String) -> Unit,
    usbMinimap: Boolean = false,
    phoneMinimap: Context? = null,
    generation: Long = client.connectionGeneration,
) {
    val display = client.clusterDisplay
    if (display == null) {
        log("BENCH: /info 未声明可用的仪表地图显示项，保留主屏")
        return
    }
    val stream = client.runClusterStream(sessionKey, display, generation) ?: return
    val sender =
        VideoSender(
            host = host,
            dataPort = stream.dataPort,
            frameCipher = stream.cipher,
            width = display.width,
            height = display.height,
            targetFps = minOf(display.maxFps, 10),
            log = { log("CLUSTER: $it") },
            keepAliveWithStats = keepAliveWithStats,
            onEnded = { client.teardownClusterStream(stream.epoch) },
        )
    val minimap = if (usbMinimap) UsbMinimapSource() else null
    val localMap = phoneMinimap?.let { PhoneMinimapSource(it.applicationContext) }
    val resources =
        AutoCloseable {
            minimap?.close()
            localMap?.close()
            sender.stop()
        }
    if (!client.ownClusterVideo(stream, resources, { sender.requestKeyFrame() })) {
        resources.close()
        return
    }
    client.trackClusterVideo(stream) { sender.framesSentTotal > 0 && (localMap == null || localMap.hasMapFrame) }
    if (!sender.start { surface ->
            when {
                localMap != null -> localMap.start(surface, sender, log) { client.teardownClusterStream(stream.epoch) }
                minimap != null -> minimap.start(surface, sender, log)
                else -> ScreenVideoBench.CLUSTER.drawFrames(surface, sender, log)
            }
        }
    ) {
        client.teardownClusterStream(stream.epoch)
    }
}
