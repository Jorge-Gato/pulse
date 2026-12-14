package com.pixelwebdev.pulse.data.drive

import com.pixelwebdev.pulse.domain.DriveUpload
import java.net.HttpURLConnection
import java.net.URL

data class DriveHttpResult(val code: Int, val body: String)

interface DriveTransport {
    fun post(url: String, json: String): DriveHttpResult
}

/**
 * One request on the redirect chain. The body is written only by [post].
 * [get] must not send it.
 */
internal interface DriveSocket {
    fun post(body: ByteArray): Int
    fun get(): Int
    fun location(): String?
    fun readText(): String
    fun close()
}

/**
 * Apps Script runs doPost on the first POST, then answers 302 to
 * script.googleusercontent.com. That hop is a bodyless GET. The token and
 * CSV are never sent again. Every hop is HTTPS and on the Apps Script hosts,
 * and at most five redirects are followed.
 */
internal class DriveRedirects(
    private val open: (String) -> DriveSocket,
) {
    fun exchange(url: String, json: String): DriveHttpResult {
        val bytes = json.toByteArray(Charsets.UTF_8)
        var current = url
        var redirects = 0
        var sendBody = true
        while (true) {
            DriveUpload.urlError(current)?.let { throw DriveTransportException(it) }
            val socket = open(current)
            try {
                val code = if (sendBody) socket.post(bytes) else socket.get()
                if (code in 300..399) {
                    if (redirects >= MAX_REDIRECTS) return DriveHttpResult(0, "")
                    val location = socket.location() ?: return DriveHttpResult(code, "")
                    current = URL(URL(current), location).toString()
                    sendBody = false
                    redirects += 1
                    continue
                }
                return DriveHttpResult(code, socket.readText())
            } finally {
                socket.close()
            }
        }
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

class HttpDriveTransport : DriveTransport {
    override fun post(url: String, json: String): DriveHttpResult =
        DriveRedirects { target -> HttpDriveSocket(target) }.exchange(url, json)
}

private class HttpDriveSocket(url: String) : DriveSocket {
    private val connection = (URL(url).openConnection() as HttpURLConnection).apply {
        instanceFollowRedirects = false
        connectTimeout = 20_000
        readTimeout = 90_000
    }

    override fun post(body: ByteArray): Int {
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
        connection.setFixedLengthStreamingMode(body.size)
        connection.outputStream.use { it.write(body) }
        return connection.responseCode
    }

    override fun get(): Int {
        connection.requestMethod = "GET"
        connection.doOutput = false
        return connection.responseCode
    }

    override fun location(): String? = connection.getHeaderField("Location")

    override fun readText(): String {
        val stream = if (connection.responseCode in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader()?.use { it.readText() }.orEmpty()
    }

    override fun close() {
        connection.disconnect()
    }
}

class DriveTransportException(message: String) : Exception(message)
