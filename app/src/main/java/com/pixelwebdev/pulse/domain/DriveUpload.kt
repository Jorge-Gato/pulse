package com.pixelwebdev.pulse.domain

import java.net.URI
import java.time.LocalDate
import java.util.Locale

/**
 * Rules for posting a day's CSV to the owner's Apps Script web app.
 * The phone still keeps the local file. The script overwrites one Drive
 * file per name, so a retry updates today instead of adding a second copy.
 */
object DriveUpload {
    const val DEFAULT_FOLDER = "PULSE"
    const val MIN_UPLOAD_GAP_MS = 15 * 60_000L

    private val FILE_NAME = Regex("""pulse-\d{4}-\d{2}-\d{2}\.csv""")

    fun fileName(day: LocalDate): String = LogExport.fileName(day)

    fun daysToUpload(
        today: LocalDate,
        daysWithData: Collection<LocalDate>,
        uploadedComplete: Set<LocalDate>,
    ): List<LocalDate> = NasUpload.daysToUpload(today, daysWithData, uploadedComplete, includeOpenDay = true)

    fun markUploaded(
        today: LocalDate,
        sent: Collection<LocalDate>,
        already: Set<LocalDate>,
    ): Set<LocalDate> = NasUpload.markUploaded(today, sent, already)

    /** A single Drive folder name. Empty means the default [DEFAULT_FOLDER]. */
    fun folderError(folder: String): String? {
        val trimmed = folder.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.length > 80) return "Folder name is too long"
        if (trimmed.contains('/') || trimmed.contains('\\') || trimmed.contains(':')) {
            return "Use a single Drive folder name"
        }
        if (trimmed == "." || trimmed == "..") return "Use a single Drive folder name"
        return null
    }

    fun folderName(folder: String): String = folder.trim().ifEmpty { DEFAULT_FOLDER }

    /**
     * Only the Apps Script web-app hosts. The token and the CSV must not be
     * posted to an arbitrary address.
     */
    fun urlError(url: String): String? {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return "Web app URL is required"
        val uri = try {
            URI(trimmed)
        } catch (_: Exception) {
            return "Web app URL is not valid"
        }
        if (!uri.scheme.equals("https", ignoreCase = true)) return "Web app URL must be https"
        if (!uri.userInfo.isNullOrEmpty()) return "Web app URL is not valid"
        val host = uri.host?.lowercase(Locale.US) ?: return "Web app URL is not valid"
        val allowed = host == "script.google.com" || host == "script.googleusercontent.com"
        if (!allowed) return "Web app URL must be a Google Apps Script address"
        val path = uri.path
        if (path.isNullOrBlank() || path == "/") return "Web app URL is not valid"
        val webApp = path.startsWith("/macros/s/")
        val echo = host == "script.googleusercontent.com" && path.startsWith("/macros/echo")
        if (!webApp && !echo) return "Web app URL is not valid"
        return null
    }

    /** Pasted URL and token. Spaces from the share sheet or a password manager are dropped. */
    fun storedUrl(raw: String): String = raw.trim()

    fun storedToken(raw: String): String = raw.trim()

    fun fileNameError(name: String): String? =
        if (FILE_NAME.matches(name)) null else "File name was rejected"

    fun payload(token: String, folder: String, name: String?, csv: String?, probe: Boolean): String {
        val builder = StringBuilder()
        builder.append('{')
        builder.append("\"token\":").append(jsonString(token))
        builder.append(",\"folder\":").append(jsonString(folder))
        builder.append(",\"probe\":").append(if (probe) "true" else "false")
        if (name != null) builder.append(",\"name\":").append(jsonString(name))
        if (csv != null) builder.append(",\"csv\":").append(jsonString(csv))
        builder.append('}')
        return builder.toString()
    }

    fun responseOk(body: String): Boolean {
        val compact = body.replace(Regex("\\s+"), "")
        return "\"ok\":true" in compact
    }

    fun responseError(body: String): String? =
        Regex("\"error\"\\s*:\\s*\"([^\"]*)\"").find(body)?.groupValues?.get(1)

    fun shouldRetry(code: Int, error: String?): Boolean = when (error) {
        "unauthorized", "bad name", "bad folder", "too large" -> false
        "failed" -> true
        else -> code == 0 || code == 429 || code >= 500
    }

    fun failureMessage(code: Int, error: String?): String = when (error) {
        "unauthorized" -> "Token was rejected"
        "bad folder" -> "Folder name was rejected"
        "bad name" -> "File name was rejected"
        "too large" -> "That day's log is too large"
        else -> if (code == 0) "Could not reach Google Drive" else "Drive upload failed ($code)"
    }

    fun nextNote(enabled: Boolean, configured: Boolean, lastStatus: String): String = when {
        !enabled -> "Off"
        !configured -> "Add the web app URL and token"
        lastStatus.contains("reach", ignoreCase = true) ||
            lastStatus.contains("offline", ignoreCase = true) ||
            lastStatus.contains("failed", ignoreCase = true) -> "When the phone is online"
        else -> "When today's log changes"
    }

    private fun jsonString(value: String): String {
        val out = StringBuilder(value.length + 2)
        out.append('"')
        value.forEach { ch ->
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch.code < 0x20) out.append("\\u%04x".format(ch.code)) else out.append(ch)
            }
        }
        out.append('"')
        return out.toString()
    }
}
