package com.mcarplay.app.video

import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.Surface
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

/** Receives captures of the CarWith map display from the local USB test harness. */
internal class UsbMinimapSource : AutoCloseable {
    private val connection = Socket()

    @Volatile private var closed = false

    fun start(
        surface: Surface,
        sender: VideoSender,
        log: (String) -> Unit,
    ) {
        Thread({
            try {
                connection.use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", 18881), 3_000)
                    socket.soTimeout = 5_000
                    val input = DataInputStream(socket.getInputStream().buffered())
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                    var reported = false
                    while (sender.isRunning) {
                        val size = input.readInt()
                        require(size in 0..4_000_000) { "Invalid minimap frame size: $size" }
                        val bitmap =
                            if (size == 0) {
                                null
                            } else {
                                val bytes = ByteArray(size)
                                input.readFully(bytes)
                                BitmapFactory.decodeByteArray(bytes, 0, size)
                            }
                        val canvas = surface.lockHardwareCanvas()
                        try {
                            canvas.drawColor(Color.BLACK)
                            if (bitmap != null) {
                                val scale = minOf(canvas.width.toFloat() / bitmap.width, canvas.height.toFloat() / bitmap.height)
                                val width = bitmap.width * scale
                                val height = bitmap.height * scale
                                val left = (canvas.width - width) / 2
                                val top = (canvas.height - height) / 2
                                canvas.drawBitmap(bitmap, null, RectF(left, top, left + width, top + height), paint)
                                if (!reported) {
                                    reported = true
                                    log("CLUSTER: 已接入 CarWith 独立地图 ${bitmap.width}x${bitmap.height}")
                                }
                            }
                        } finally {
                            surface.unlockCanvasAndPost(canvas)
                        }
                    }
                }
            } catch (error: Exception) {
                if (sender.isRunning && !closed) log("CLUSTER: USB 地图源断开 - ${error.message}")
            } finally {
                if (sender.isRunning && !closed) sender.stop()
            }
        }, "usb-minimap").apply {
            isDaemon = true
            start()
        }
    }

    override fun close() {
        closed = true
        connection.close()
    }
}
