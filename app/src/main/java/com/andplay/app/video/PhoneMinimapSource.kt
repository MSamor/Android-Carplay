package com.andplay.app.video

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.os.SharedMemory
import android.os.SystemClock
import android.view.Surface
import com.andplay.app.shizuku.CarInputClient
import com.andplay.app.shizuku.ShizukuGate

/** Captures the CarWith map on the phone through the authorized Shizuku UserService. */
internal class PhoneMinimapSource(
    private val context: Context,
) : AutoCloseable {
    @Volatile private var closed = false

    @Volatile var hasMapFrame = false
        private set

    @Volatile private var worker: Thread? = null

    fun start(
        surface: Surface,
        sender: VideoSender,
        log: (String) -> Unit,
        onFailure: () -> Unit,
    ) {
        worker =
            Thread({
                try {
                    val service =
                        CarInputClient.awaitReady(context, timeoutMs = 8_000)
                            ?: error("Shizuku 地图服务未就绪")
                    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
                    var lastFrameAt = Long.MIN_VALUE
                    var hasPicture = false
                    var reported = false
                    var nextPermissionCheck = 0L
                    while (!closed && sender.isRunning) {
                        val now = SystemClock.elapsedRealtime()
                        if (now >= nextPermissionCheck) {
                            check(ShizukuGate.state(context) == ShizukuGate.State.READY) { "Shizuku 已断开或授权已撤销" }
                            nextPermissionCheck = now + 2_000
                        }
                        val bitmap =
                            service.captureCarWithMap()?.use { frame ->
                                val buffer = frame.mapReadOnly()
                                try {
                                    val png = ByteArray(buffer.remaining())
                                    buffer.get(png)
                                    BitmapFactory.decodeByteArray(png, 0, png.size)
                                } finally {
                                    SharedMemory.unmap(buffer)
                                }
                            }
                        if (closed || !sender.isRunning) break
                        if (bitmap != null) {
                            drawClusterMap(surface, bitmap, paint)
                            hasPicture = true
                            hasMapFrame = true
                            lastFrameAt = SystemClock.elapsedRealtime()
                            if (!reported) {
                                reported = true
                                log("CLUSTER: 手机本地地图已出画 ${bitmap.width}x${bitmap.height}")
                            }
                        } else if (!hasPicture || SystemClock.elapsedRealtime() - lastFrameAt >= 2_500) {
                            drawClusterMap(surface, null, paint)
                            hasPicture = false
                            hasMapFrame = false
                        }
                        Thread.sleep(if (bitmap == null) 400 else 200)
                    }
                } catch (error: Exception) {
                    if (!closed && sender.isRunning) {
                        log("CLUSTER: 手机本地地图停止 - ${error.message}")
                        onFailure()
                    }
                }
            }, "phone-minimap").apply {
                isDaemon = true
                start()
            }
    }

    override fun close() {
        closed = true
        worker?.interrupt()
    }
}
