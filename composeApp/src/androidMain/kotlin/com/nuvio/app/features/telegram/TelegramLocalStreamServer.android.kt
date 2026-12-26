package com.nuvio.app.features.telegram

import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.RandomAccessFile
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.min

/**
 * Loopback-only HTTP bridge for ExoPlayer. It exposes only a Telegram file selected
 * inside NuvioMS and serves bytes as TDLib's downloaded prefix becomes available.
 */
internal object TelegramLocalStreamServer {
    private val server = AtomicReference<ServerSocket?>(null)
    private val lock = Object()

    fun notifyFileChanged() {
        synchronized(lock) { lock.notifyAll() }
    }

    fun urlFor(fileId: Int): String {
        require(fileId > 0)
        val active = server.get() ?: synchronized(server) {
            server.get() ?: ServerSocket(0, 16, InetAddress.getByName("127.0.0.1")).also {
                it.soTimeout = 0
                server.set(it)
                Thread({ acceptLoop(it) }, "Nuvio-Telegram-HTTP").apply { isDaemon = true }.start()
            }
        }
        return "http://127.0.0.1:${active.localPort}/telegram/$fileId"
    }

    private fun acceptLoop(listener: ServerSocket) {
        while (!listener.isClosed) {
            try {
                val socket = listener.accept()
                Thread({ handle(socket) }, "Nuvio-Telegram-Stream").apply { isDaemon = true }.start()
            } catch (_: Exception) {
                if (listener.isClosed) return
            }
        }
    }

    private fun handle(socket: Socket) {
        socket.use { client ->
            runCatching {
                client.soTimeout = 15_000
                val reader = BufferedReader(InputStreamReader(client.getInputStream(), Charsets.US_ASCII))
                val request = reader.readLine().orEmpty().split(' ')
                if (request.size < 2 || (request[0] != "GET" && request[0] != "HEAD")) {
                    respond(client, 405, "Method Not Allowed", "Allow: GET, HEAD\r\n")
                    return
                }
                val fileId = request[1].substringBefore('?').substringAfterLast('/').toIntOrNull()
                val entry = fileId?.let(TelegramTdlibPlatform::streamSnapshot)
                if (entry == null) {
                    respond(client, 404, "Not Found")
                    return
                }
                val initialEntry: TelegramVideoEntry = requireNotNull(entry)
                var rangeHeader: String? = null
                while (true) {
                    val line = reader.readLine() ?: break
                    if (line.isEmpty()) break
                    if (line.startsWith("Range:", ignoreCase = true)) rangeHeader = line.substringAfter(':').trim()
                }

                // TDLib can publish the message before remote file metadata is ready.
                // Wait briefly for UpdateFile rather than returning a premature 503 to ExoPlayer.
                var currentEntry: TelegramVideoEntry = initialEntry
                val metadataDeadline = System.currentTimeMillis() + 30_000L
                while (currentEntry.totalBytes <= 0L && System.currentTimeMillis() < metadataDeadline) {
                    synchronized(lock) { lock.wait(500L) }
                    currentEntry = TelegramTdlibPlatform.streamSnapshot(initialEntry.fileId) ?: currentEntry
                }
                val total = currentEntry.totalBytes
                if (total <= 0L) {
                    respond(client, 503, "Service Unavailable", "Retry-After: 2\r\n")
                    return
                }
                val requested = rangeHeader?.removePrefix("bytes=")
                val start = requested?.substringBefore('-')?.toLongOrNull() ?: 0L
                val requestedEnd = requested?.substringAfter('-', "").takeIf { !it.isNullOrBlank() }?.toLongOrNull()
                if (start < 0L || start >= total) {
                    val out = client.getOutputStream()
                    out.write("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */$total\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    return
                }
                val end = min(requestedEnd ?: (total - 1L), total - 1L)
                val partial = rangeHeader != null
                val headers = buildString {
                    append(if (partial) "HTTP/1.1 206 Partial Content\r\n" else "HTTP/1.1 200 OK\r\n")
                    append("Content-Type: ${contentType(initialEntry.fileName)}\r\n")
                    append("Accept-Ranges: bytes\r\n")
                    append("Content-Length: ${end - start + 1L}\r\n")
                    if (partial) append("Content-Range: bytes $start-$end/$total\r\n")
                    append("Connection: close\r\n\r\n")
                }
                val output = client.getOutputStream()
                output.write(headers.toByteArray(Charsets.US_ASCII))
                output.flush()
                if (request[0] == "HEAD") return

                val path = awaitPath(initialEntry.fileId, start) ?: return
                RandomAccessFile(path, "r").use { file ->
                    var cursor = start
                    val buffer = ByteArray(64 * 1024)
                    while (cursor <= end && !client.isClosed) {
                        val current = TelegramTdlibPlatform.streamSnapshot(initialEntry.fileId) ?: break
                        val currentPath = current.localPath ?: break
                        val available = availableBytes(current)
                        if (cursor < available && currentPath == path) {
                            val count = min(buffer.size.toLong(), min(available - cursor, end - cursor + 1L)).toInt()
                            file.seek(cursor)
                            val read = file.read(buffer, 0, count)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            output.flush()
                            cursor += read
                        } else if (TelegramTdlibPlatform.downloads.value[initialEntry.fileId] == TelegramDownloadState.COMPLETE) {
                            break
                        } else {
                            synchronized(lock) { lock.wait(1_000L) }
                        }
                    }
                }
            }
        }
    }

    private fun awaitPath(fileId: Int, offset: Long): String? {
        val deadline = System.currentTimeMillis() + 120_000L
        while (System.currentTimeMillis() < deadline) {
            val entry = TelegramTdlibPlatform.streamSnapshot(fileId) ?: return null
            val path = entry.localPath
            if (!path.isNullOrBlank() && availableBytes(entry) > offset) return path
            if (TelegramTdlibPlatform.downloads.value[fileId] == TelegramDownloadState.COMPLETE && !path.isNullOrBlank()) return path
            synchronized(lock) { lock.wait(1_000L) }
        }
        return null
    }

    private fun availableBytes(entry: TelegramVideoEntry): Long {
        val path = entry.localPath ?: return 0L
        val length = runCatching { java.io.File(path).length() }.getOrDefault(0L)
        val downloaded = if (TelegramTdlibPlatform.downloads.value[entry.fileId] == TelegramDownloadState.COMPLETE) {
            maxOf(entry.downloadedPrefixBytes, length)
        } else {
            maxOf(0L, entry.downloadedPrefixBytes)
        }
        return min(length, downloaded)
    }

    private fun contentType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4", "m4v" -> "video/mp4"
        "mkv" -> "video/x-matroska"
        "webm" -> "video/webm"
        "mov" -> "video/quicktime"
        "avi" -> "video/x-msvideo"
        else -> "application/octet-stream"
    }

    private fun respond(socket: Socket, code: Int, reason: String, extra: String = "") {
        val out = socket.getOutputStream()
        out.write(("HTTP/1.1 $code $reason\r\n" + extra + "Content-Length: 0\r\nConnection: close\r\n\r\n").toByteArray(Charsets.US_ASCII))
        out.flush()
    }
}
