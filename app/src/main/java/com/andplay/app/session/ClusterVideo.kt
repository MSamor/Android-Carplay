package com.andplay.app.session

import android.content.Context
import com.andplay.app.airplay.AirPlayClient
import com.andplay.app.video.PhoneMinimapSource
import com.andplay.app.video.ScreenVideoBench
import com.andplay.app.video.UsbMinimapSource
import com.andplay.app.video.VideoSender

internal fun startClusterVideo(
    client: AirPlayClient,
    sessionKey: ByteArray?,
    host: String,
    keepAliveWithStats: Boolean,
    log: (String) -> Unit,
    usbMinimap: Boolean = false,
    phoneMinimap: Context? = null,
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
