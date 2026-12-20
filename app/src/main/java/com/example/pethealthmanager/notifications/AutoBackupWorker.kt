package com.example.pethealthmanager.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.pethealthmanager.PetHealthApp
import com.example.pethealthmanager.i18n.AppLocale

/** Writes the daily plain-JSON backup into the app's external files folder. */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? PetHealthApp ?: return Result.failure()
        val actor = app.container.settings.currentUser.value ?: AppLocale.l("Local user")
        return try {
            app.container.backupManager.runAutoBackup(actor)
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
