package com.mcarplay.app.session

import com.mcarplay.app.airplay.AirPlayClient
import com.mcarplay.app.video.ScreenVideoBench
import com.mcarplay.app.video.UsbMinimapSource
import com.mcarplay.app.video.VideoSender

internal fun startClusterVideoBench(
    client: AirPlayClient,
    sessionKey: ByteArray?,
    host: String,
    keepAliveWithStats: Boolean,
    log: (String) -> Unit,
    usbMinimap: Boolean = false,
) {
    val display = client.clusterDisplay
    if (display == null) {
        log("BENCH: /info 未声明可用的仪表地图显示项，保留主屏")
        return
    }
    val stream = client.runClusterStream(sessionKey, display) ?: return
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
    val resources =
        AutoCloseable {
            minimap?.close()
            sender.stop()
        }
    if (!client.ownClusterVideo(stream, resources, { sender.requestKeyFrame() })) {
        resources.close()
        return
    }
    if (!sender.start { surface ->
            if (minimap != null) minimap.start(surface, sender, log) else ScreenVideoBench.CLUSTER.drawFrames(surface, sender, log)
        }
    ) {
        client.teardownClusterStream(stream.epoch)
    }
}
