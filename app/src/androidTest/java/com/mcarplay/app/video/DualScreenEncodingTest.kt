package com.mcarplay.app.video

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.mcarplay.app.airplay.AirPlayCrypto
import com.mcarplay.app.airplay.StreamFrameCipher
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.DataInputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

@RunWith(AndroidJUnit4::class)
class DualScreenEncodingTest {
    @Test
    fun twoSurfaceEncodersSendDecryptedAccessUnitsAndClusterOutlivesMain() {
        val loopback = InetAddress.getByName("127.0.0.1")
        ServerSocket(0, 1, loopback).use { mainPort ->
            ServerSocket(0, 1, loopback).use { clusterPort ->
                mainPort.soTimeout = TIMEOUT_MS
                clusterPort.soTimeout = TIMEOUT_MS
                val mainKey = ByteArray(32) { 1 }
                val clusterKey = ByteArray(32) { 2 }
                val main = newSender(mainPort, mainKey)
                val cluster = newSender(clusterPort, clusterKey)
                try {
                    assertTrue(main.start { ScreenVideoBench.MAIN.drawFrames(it, main, {}) })
                    assertTrue(cluster.start { ScreenVideoBench.CLUSTER.drawFrames(it, cluster, {}) })
                    mainPort.accept().use { mainSocket ->
                        clusterPort.accept().use { clusterSocket ->
                            val mainWire = ScreenWire(mainSocket, mainKey)
                            val clusterWire = ScreenWire(clusterSocket, clusterKey)
                            mainWire.readFrames(2)
                            clusterWire.readFrames(2)
                            main.stop()
                            clusterWire.readFrames(12)
                            assertTrue(cluster.isRunning)
                        }
                    }
                } finally {
                    cluster.stop()
                    main.stop()
                }
            }
        }
    }

    private fun newSender(
        port: ServerSocket,
        key: ByteArray,
    ) = VideoSender(
        host = "127.0.0.1",
        dataPort = port.localPort,
        frameCipher = StreamFrameCipher.ChaCha(key),
        width = 640,
        height = 360,
        targetFps = 10,
        log = {},
    )

    private class ScreenWire(
        socket: Socket,
        private val key: ByteArray,
    ) {
        private val input = DataInputStream(socket.getInputStream())
        private var frame = 0L
        private var receivedConfig = false

        init {
            socket.soTimeout = TIMEOUT_MS
        }

        fun readFrames(count: Int) {
            var remaining = count
            while (remaining > 0) {
                val header = ByteArray(128).also(input::readFully)
                val size =
                    (header[0].toInt() and 255) or
                        ((header[1].toInt() and 255) shl 8) or
                        ((header[2].toInt() and 255) shl 16) or
                        ((header[3].toInt() and 255) shl 24)
                assertTrue(size in 0..1_000_000)
                val body = ByteArray(size).also(input::readFully)
                when (header[4].toInt()) {
                    0 -> {
                        assertTrue("AVC configuration precedes video", receivedConfig)
                        val plain = AirPlayCrypto.chachaOpen(key, AirPlayCrypto.nonce64(frame++), body, header)
                        assertTrue("Encrypted frame contains AVC data", plain.size > 4)
                        remaining--
                    }
                    1 -> {
                        assertTrue("Expected AVC decoder configuration", body.size > 8 && body[0] == 1.toByte())
                        receivedConfig = true
                    }
                }
            }
            assertTrue("Video sender never emitted AVC configuration", receivedConfig)
        }
    }

    companion object {
        private const val TIMEOUT_MS = 12_000
    }
}
