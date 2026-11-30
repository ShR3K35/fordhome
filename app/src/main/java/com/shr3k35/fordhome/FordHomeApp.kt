package com.shr3k35.fordhome

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.shr3k35.fordhome.schedule.ScheduleScheduler

class FordHomeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "Démarrages programmés", NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = "Résultat des démarrages du véhicule programmés" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
        // Repose les alarmes au cas où (mise à jour de l'app, etc.).
        runCatching { ScheduleScheduler.syncAll(this) }
    }

    companion object {
        const val CHANNEL_ID = "fordhome_schedules"
    }
}
