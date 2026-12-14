package com.pixelwebdev.pulse.data.drive

import com.pixelwebdev.pulse.data.db.PulseDatabase
import com.pixelwebdev.pulse.data.export.DailyCsvExport
import com.pixelwebdev.pulse.data.settings.SettingsStore
import com.pixelwebdev.pulse.domain.DriveUpload
import java.time.LocalDate

class DriveSync(
    private val database: PulseDatabase,
    private val settings: SettingsStore,
    private val tokens: DriveCredentialStore,
    private val dailyExport: DailyCsvExport,
    private val flush: suspend () -> Unit = {},
    private val transport: DriveTransport = HttpDriveTransport(),
) {
    suspend fun test(): String {
        val prefs = settings.current()
        val problem = configError(prefs.driveUrl, prefs.driveFolder, tokens.read())
        if (problem != null) return problem
        val folder = DriveUpload.folderName(prefs.driveFolder)
        val body = DriveUpload.payload(tokens.read(), folder, name = null, csv = null, probe = true)
        return try {
            val result = transport.post(prefs.driveUrl.trim(), body)
            interpret(result, probe = true).message
        } catch (error: DriveTransportException) {
            error.message ?: "Could not reach Google Drive"
        } catch (_: Exception) {
            "Could not reach Google Drive"
        }
    }

    /**
     * @param force the Retry button and the end of a recording. A periodic run
     * skips today's file when it was sent in the last 15 minutes.
     */
    suspend fun sync(today: LocalDate, force: Boolean) {
        val prefs = settings.current()
        if (!prefs.driveEnabled) return
        flush()
        val token = tokens.read()
        val problem = configError(prefs.driveUrl, prefs.driveFolder, token)
        if (problem != null) {
            settings.setDriveStatus(0L, problem)
            return
        }
        val folder = DriveUpload.folderName(prefs.driveFolder)
        val withData = database.daily().days().mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        val uploaded = prefs.driveUploadedDays.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }.toSet()
        var due = DriveUpload.daysToUpload(today, withData, uploaded)
        val recent = !force &&
            prefs.driveLastSyncMs > 0L &&
            System.currentTimeMillis() - prefs.driveLastSyncMs < DriveUpload.MIN_UPLOAD_GAP_MS
        if (recent) due = due.filter { it < today }
        if (due.isEmpty()) {
            if (prefs.driveLastStatus.isBlank()) {
                settings.setDriveStatus(0L, "Nothing new to upload")
            }
            return
        }
        val url = prefs.driveUrl.trim()
        val age = prefs.age
        var completed = uploaded
        try {
            for (day in due) {
                val name = DriveUpload.fileName(day)
                val nameError = DriveUpload.fileNameError(name)
                if (nameError != null) {
                    settings.setDriveStatus(System.currentTimeMillis(), nameError)
                    return
                }
                val csv = dailyExport.renderDay(day, age)
                val body = DriveUpload.payload(token, folder, name, csv, probe = false)
                val result = transport.post(url, body)
                val outcome = interpret(result, probe = false)
                if (!outcome.ok) {
                    settings.setDriveStatus(System.currentTimeMillis(), outcome.message)
                    if (outcome.retry) throw DriveRetryException(outcome.message)
                    return
                }
                completed = DriveUpload.markUploaded(today, listOf(day), completed)
                settings.setDriveUploadedDays(completed)
            }
            val label = if (due.size == 1) "Uploaded 1 day" else "Uploaded ${due.size} days"
            settings.setDriveStatus(System.currentTimeMillis(), label)
        } catch (error: DriveRetryException) {
            throw error
        } catch (error: DriveTransportException) {
            val message = error.message ?: "Could not reach Google Drive"
            settings.setDriveStatus(System.currentTimeMillis(), message)
            throw DriveRetryException(message)
        } catch (_: Exception) {
            settings.setDriveStatus(System.currentTimeMillis(), "Could not reach Google Drive")
            throw DriveRetryException("Could not reach Google Drive")
        }
    }

    private fun configError(url: String, folder: String, token: String): String? {
        DriveUpload.urlError(url)?.let { return it }
        DriveUpload.folderError(folder)?.let { return it }
        if (token.isBlank()) return "Add the web app URL and token"
        return null
    }

    private fun interpret(result: DriveHttpResult, probe: Boolean): Outcome {
        if (DriveUpload.responseOk(result.body) && result.code in 200..299) {
            return Outcome(ok = true, retry = false, message = if (probe) "Connected" else "Uploaded")
        }
        val error = DriveUpload.responseError(result.body)
        return Outcome(
            ok = false,
            retry = DriveUpload.shouldRetry(result.code, error),
            message = DriveUpload.failureMessage(result.code, error),
        )
    }

    private data class Outcome(val ok: Boolean, val retry: Boolean, val message: String)
}

class DriveRetryException(message: String) : Exception(message)
