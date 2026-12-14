package com.pixelwebdev.pulse.data.drive

import com.pixelwebdev.pulse.domain.DriveUpload
import java.net.HttpURLConnection
import java.net.URL

data class DriveHttpResult(val code: Int, val body: String)

interface DriveTransport {
    fun post(url: String, json: String): DriveHttpResult
}

/**
 * Apps Script web apps answer a POST with a redirect. Following that redirect
 * as a GET would drop the CSV, so each hop is posted again. Redirects are
 * limited to the Apps Script hosts.
 */
class HttpDriveTransport : DriveTransport {
    override fun post(url: String, json: String): DriveHttpResult {
        val bytes = json.toByteArray(Charsets.UTF_8)
        var current = url
        var redirects = 0
        while (redirects < MAX_REDIRECTS) {
            DriveUpload.urlError(current)?.let { throw DriveTransportException(it) }
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 20_000
                readTimeout = 90_000
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(bytes.size)
            }
            try {
                connection.outputStream.use { it.write(bytes) }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: return DriveHttpResult(code, "")
                    current = URL(URL(current), location).toString()
                    redirects += 1
                    continue
                }
                val stream = if (code in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                return DriveHttpResult(code, body)
            } finally {
                connection.disconnect()
            }
        }
        return DriveHttpResult(0, "")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
    }
}

class DriveTransportException(message: String) : Exception(message)
