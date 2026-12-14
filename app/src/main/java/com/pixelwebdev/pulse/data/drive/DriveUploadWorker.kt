package com.pixelwebdev.pulse.data.drive

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pixelwebdev.pulse.PulseApp
import java.time.LocalDate

class DriveUploadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val graph = (applicationContext as PulseApp).graph
        val prefs = graph.settings.current()
        if (!prefs.driveEnabled) return Result.success()
        return try {
            graph.driveSync.sync(LocalDate.now(), force = inputData.getBoolean(FORCE, false))
            Result.success()
        } catch (_: DriveRetryException) {
            Result.retry()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val FORCE = "force"
    }
}
