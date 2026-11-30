package com.mcarplay.app.video

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.view.Surface
import com.mcarplay.app.BuildConfig
import java.io.File

/** Developer-only source for isolating transport and display routing from CarWith. */
internal enum class ScreenVideoBench(
    private val label: String,
    private val color: Int,
) {
    MAIN("MAIN 110", Color.rgb(23, 61, 135)),
    CLUSTER("CLUSTER 111", Color.rgb(12, 105, 62)),
    ;

    fun drawFrames(
        surface: Surface,
        sender: VideoSender,
        log: (String) -> Unit,
    ) {
        Thread({
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            var frame = 0
            try {
                while (sender.isRunning) {
                    val canvas = surface.lockHardwareCanvas()
                    try {
                        canvas.drawColor(color)
                        text.textSize = minOf(canvas.width / 12f, canvas.height / 6f)
                        canvas.drawText("$label   ${++frame}", canvas.width * 0.12f, canvas.height * 0.52f, text)
                    } finally {
                        surface.unlockCanvasAndPost(canvas)
                    }
                    Thread.sleep(200)
                }
            } catch (error: Exception) {
                if (sender.isRunning) {
                    log("BENCH: $label 画面生成失败 - ${error.message}")
                    sender.stop()
                }
            }
        }, "video-bench-${name.lowercase()}").apply {
            isDaemon = true
            start()
        }
    }

    companion object {
        fun usesUsbRelay(mode: String?): Boolean = mode == "usb-diplay" || mode == "usb-minimap" || mode == "usb-local-map"

        fun lanReceiver(mode: String?): String? {
            val address = mode?.takeIf { it.startsWith("lan-diplay:") }?.substringAfter(':') ?: return null
            val octets = address.split('.').map { it.toIntOrNull() ?: return null }
            if (octets.size != 4 || octets.any { it !in 0..255 }) return null
            val (first, second) = octets
            val privateAddress = first == 10 || (first == 172 && second in 16..31) || (first == 192 && second == 168)
            return octets.joinToString(".").takeIf { privateAddress }
        }

        /** `usb-diplay` uses local CarWith and a USB receiver; `cluster` uses normal transport; `dual` uses test surfaces. */
        fun mode(context: Context): String? =
            if (BuildConfig.DEBUG) {
                runCatching { File(context.filesDir, "screen-video-bench").bufferedReader().use { it.readLine() } }.getOrNull()
            } else {
                null
            }
    }
}
