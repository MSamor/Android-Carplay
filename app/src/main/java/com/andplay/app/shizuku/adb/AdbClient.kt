// Adapted from RikkaApps/Shizuku v13.6.0 (Apache-2.0).
package com.andplay.app.shizuku.adb

import android.os.SystemClock
import com.andplay.app.shizuku.adb.AdbProtocol.A_CNXN
import com.andplay.app.shizuku.adb.AdbProtocol.A_MAXDATA
import com.andplay.app.shizuku.adb.AdbProtocol.A_OKAY
import com.andplay.app.shizuku.adb.AdbProtocol.A_OPEN
import com.andplay.app.shizuku.adb.AdbProtocol.A_STLS
import com.andplay.app.shizuku.adb.AdbProtocol.A_STLS_VERSION
import com.andplay.app.shizuku.adb.AdbProtocol.A_VERSION
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLSocket

class AdbClient(
    private val host: String,
    private val port: Int,
    private val key: AdbKey,
    private val deadlineMs: Long,
) : Closeable {
    private lateinit var socket: Socket
    private lateinit var plainInputStream: DataInputStream
    private lateinit var plainOutputStream: DataOutputStream

    private var useTls = false

    private lateinit var tlsSocket: SSLSocket
    private lateinit var tlsInputStream: DataInputStream
    private lateinit var tlsOutputStream: DataOutputStream

    private val inputStream get() = if (useTls) tlsInputStream else plainInputStream
    private val outputStream get() = if (useTls) tlsOutputStream else plainOutputStream

    fun connect() {
        require(host == "127.0.0.1")
        socket = Socket()
        socket.connect(InetSocketAddress(host, port), remainingMs())
        socket.tcpNoDelay = true
        plainInputStream = DataInputStream(socket.getInputStream())
        plainOutputStream = DataOutputStream(socket.getOutputStream())

        write(A_CNXN, A_VERSION, A_MAXDATA, "host::")

        check(read().command == A_STLS) { "Wireless debugging requires TLS" }
        write(A_STLS, A_STLS_VERSION, 0)
        tlsSocket = key.sslContext.socketFactory.createSocket(socket, host, port, true) as SSLSocket
        tlsSocket.soTimeout = remainingMs()
        tlsSocket.startHandshake()
        tlsInputStream = DataInputStream(tlsSocket.inputStream)
        tlsOutputStream = DataOutputStream(tlsSocket.outputStream)
        useTls = true
        check(read().command == A_CNXN) { "ADB pairing is required" }
    }

    fun startShellCommand(command: String) {
        write(A_OPEN, 1, 0, "shell:$command")
        check(read().command == A_OKAY) { "Wireless debugging refused the shell command" }
    }

    private fun write(
        command: Int,
        arg0: Int,
        arg1: Int,
        data: ByteArray? = null,
    ) = write(AdbMessage(command, arg0, arg1, data))

    private fun write(
        command: Int,
        arg0: Int,
        arg1: Int,
        data: String,
    ) = write(AdbMessage(command, arg0, arg1, data))

    private fun write(message: AdbMessage) {
        outputStream.write(message.toByteArray())
        outputStream.flush()
    }

    private fun remainingMs(): Int {
        val remaining = deadlineMs - SystemClock.elapsedRealtime()
        if (remaining <= 0) throw SocketTimeoutException("Wireless debugging timed out")
        return remaining.toInt()
    }

    private fun read(): AdbMessage {
        (if (useTls) tlsSocket else socket).soTimeout = remainingMs()
        val buffer = ByteBuffer.allocate(AdbMessage.HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)

        inputStream.readFully(buffer.array())

        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val dataLength = buffer.int
        val checksum = buffer.int
        val magic = buffer.int
        require(dataLength in 0..A_MAXDATA)
        val data: ByteArray?
        if (dataLength >= 0) {
            data = ByteArray(dataLength)
            inputStream.readFully(data, 0, dataLength)
        } else {
            data = null
        }
        val message = AdbMessage(command, arg0, arg1, dataLength, checksum, magic, data)
        message.validateOrThrow()
        return message
    }

    override fun close() {
        try {
            plainInputStream.close()
        } catch (e: Throwable) {
        }
        try {
            plainOutputStream.close()
        } catch (e: Throwable) {
        }
        try {
            socket.close()
        } catch (e: Exception) {
        }

        if (useTls) {
            try {
                tlsInputStream.close()
            } catch (e: Throwable) {
            }
            try {
                tlsOutputStream.close()
            } catch (e: Throwable) {
            }
            try {
                tlsSocket.close()
            } catch (e: Exception) {
            }
        }
    }
}
