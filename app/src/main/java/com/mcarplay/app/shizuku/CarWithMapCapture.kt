package com.mcarplay.app.shizuku

import android.os.SharedMemory
import android.os.SystemClock
import android.system.OsConstants
import java.io.ByteArrayOutputStream
import java.io.File

/** Runs in the authorized Shizuku shell service. The caller cannot select an arbitrary display. */
internal class CarWithMapCapture {
    private var dumpAt = 0L
    private var displayId: String? = null

    @Synchronized
    fun capture(): SharedMemory? {
        val now = SystemClock.elapsedRealtime()
        if (now >= dumpAt) {
            val dump = readCommand(8_000_000, "/system/bin/dumpsys", "SurfaceFlinger")
            displayId = dump?.decodeToString()?.let(::findDisplay)
            dumpAt = now + 1_000
        }
        val target = displayId ?: return null
        val png = readCommand(4_000_000, "/system/bin/screencap", "-p", "-d", target)
        if (png == null || png.size < 24 || !png.copyOfRange(0, 8).contentEquals(PNG_HEADER)) {
            displayId = null
            dumpAt = 0L
            return null
        }
        val memory = SharedMemory.create("carwith-map", png.size)
        return try {
            val buffer = memory.mapReadWrite()
            try {
                buffer.put(png)
            } finally {
                SharedMemory.unmap(buffer)
            }
            if (memory.setProtect(OsConstants.PROT_READ)) memory else null.also { memory.close() }
        } catch (error: Exception) {
            memory.close()
            throw error
        }
    }

    private fun readCommand(
        limit: Int,
        vararg command: String,
    ): ByteArray? =
        runCatching {
            val process =
                ProcessBuilder(listOf("/system/bin/timeout", "3") + command)
                    .redirectError(ProcessBuilder.Redirect.to(File("/dev/null")))
                    .start()
            try {
                val output = ByteArrayOutputStream()
                process.inputStream.use { input ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (output.size() + count > limit) return null
                        output.write(buffer, 0, count)
                    }
                }
                output.toByteArray().takeIf { process.waitFor() == 0 }
            } finally {
                process.destroy()
            }
        }.getOrNull()

    companion object {
        private val PNG_HEADER = byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)
        private val DISPLAY_HEADER = Regex("""^Display (\d+) \((physical|virtual), "([^"\n]*)"\)$""", RegexOption.MULTILINE)
        private val MAP_LAYER =
            Regex(
                """^ +\- Output Layer [^\n]*SurfaceView\[com\.autonavi\.minimap/com\.autonavi\.map\.activity\.UcarMapActivity\]""",
                RegexOption.MULTILINE,
            )

        internal fun findDisplay(dump: String): String? {
            val displays = DISPLAY_HEADER.findAll(dump).toList()
            var foregroundMap: String? = null
            for ((index, display) in displays.withIndex()) {
                val (id, kind, name) = display.destructured
                if (kind != "virtual" || (name != "com.xiaomi.ucar.minimap" && name != "com.miui.carlink")) continue
                val end = displays.getOrNull(index + 1)?.range?.first ?: dump.length
                val mapLayer = MAP_LAYER.find(dump, display.range.last + 1)
                if (mapLayer == null || mapLayer.range.first >= end) continue
                if (name == "com.xiaomi.ucar.minimap") return id
                foregroundMap = id
            }
            return foregroundMap
        }
    }
}
