package com.jdluu.leafline.sync

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** A sync server on this device that knows no progress and records what it is sent. */
class FakeKoreaderServer(private val putDelayMillis: Long = 0) : AutoCloseable {

    private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
    val url = "http://127.0.0.1:${socket.localPort}"
    val received = CopyOnWriteArrayList<JsonObject>()

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                thread(isDaemon = true) { runCatching { client.use(::answer) } }
            }
        }
    }

    private fun answer(client: Socket) {
        val input = client.getInputStream().bufferedReader()
        val isPut = input.readLine().startsWith("PUT")
        val headers = generateSequence { input.readLine()?.takeIf { it.isNotEmpty() } }.toList()
        if (isPut) {
            val length = headers.first { it.startsWith("content-length", ignoreCase = true) }
                .substringAfter(':').trim().toInt()
            val body = CharArray(length)
            var read = 0
            while (read < length) read += input.read(body, read, length - read)
            received += JsonParser.parseString(String(body)).asJsonObject
            Thread.sleep(putDelayMillis)
        }
        val status = if (isPut) "200 OK" else "404 Not Found"
        client.getOutputStream().write(
            "HTTP/1.1 $status\r\nContent-Length: 2\r\nConnection: close\r\n\r\n{}".toByteArray()
        )
    }

    override fun close() = socket.close()
}
