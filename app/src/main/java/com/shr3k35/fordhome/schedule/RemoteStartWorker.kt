package com.shr3k35.fordhome.schedule

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.shr3k35.fordhome.FordHomeApp
import com.shr3k35.fordhome.data.FordApi
import com.shr3k35.fordhome.data.ScheduleStore
import com.shr3k35.fordhome.data.SecureStore

/** Exécute le démarrage programmé en tâche de fond et prévient par une notification. */
class RemoteStartWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString(KEY_SCHEDULE_ID) ?: return Result.failure()
        val schedule = ScheduleStore(applicationContext).find(id) ?: return Result.failure()
        val api = FordApi(SecureStore(applicationContext))
        if (!api.isLoggedIn || !api.hasVehicle) {
            notify("Démarrage programmé annulé", "Reconnecte-toi dans FordHome.")
            return Result.failure()
        }
        return try {
            api.startWithClimate(schedule.climate)
            val temp = schedule.climate.temperatureC
            notify(
                "Voiture démarrée",
                "Démarrage programmé lancé • ${"%.0f".format(temp)} °C" +
                    (if (schedule.climate.defrost) " • dégivrage" else "")
            )
            Result.success()
        } catch (e: Exception) {
            notify("Démarrage programmé échoué", e.message ?: "Erreur inconnue")
            // Un seul nouvel essai : la voiture est peut-être hors réseau.
            if (runAttemptCount < 1) Result.retry() else Result.failure()
        }
    }

    private fun notify(title: String, text: String) {
        val notif = NotificationCompat.Builder(applicationContext, FordHomeApp.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        if (ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED ||
            android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU
        ) {
            NotificationManagerCompat.from(applicationContext).notify(System.currentTimeMillis().toInt(), notif)
        }
    }

    companion object {
        const val KEY_SCHEDULE_ID = "schedule_id"
    }
}
