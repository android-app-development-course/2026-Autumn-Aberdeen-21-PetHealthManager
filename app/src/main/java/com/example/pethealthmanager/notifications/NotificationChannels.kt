package com.example.pethealthmanager.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.example.pethealthmanager.i18n.AppLocale

object NotificationChannels {

    const val REMINDERS = "pet_care_reminders"

    fun ensure(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            REMINDERS,
            AppLocale.l("Pet care reminders"),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = AppLocale.l("Vaccine, deworming, medication and custom care reminders")
        }
        manager.createNotificationChannel(channel)
    }
}
