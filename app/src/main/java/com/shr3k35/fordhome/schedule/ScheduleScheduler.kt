package com.shr3k35.fordhome.schedule

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import com.shr3k35.fordhome.data.Schedule
import com.shr3k35.fordhome.data.ScheduleStore

/**
 * Pose (ou retire) les alarmes exactes du système pour chaque démarrage programmé.
 * Une alarme par programmation, identifiée par un code dérivé de son id.
 */
object ScheduleScheduler {
    const val ACTION_FIRE = "com.shr3k35.fordhome.SCHEDULE_FIRE"
    const val EXTRA_ID = "schedule_id"

    private fun alarmManager(context: Context) =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    private fun requestCode(id: String): Int = id.hashCode()

    private fun intentFor(context: Context, id: String): PendingIntent {
        val intent = Intent(context, ScheduleReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ID, id)
        }
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags = flags or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, requestCode(id), intent, flags)
    }

    fun canScheduleExact(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) alarmManager(context).canScheduleExactAlarms() else true

    /** Pose l'alarme du prochain déclenchement d'une programmation. */
    fun arm(context: Context, schedule: Schedule) {
        val am = alarmManager(context)
        val pi = intentFor(context, schedule.id)
        am.cancel(pi)
        val next = schedule.nextTrigger(System.currentTimeMillis()) ?: return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                if (canScheduleExact(context)) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pi)
                } else {
                    // Pas l'autorisation des alarmes exactes : fenêtre approximative.
                    am.setWindow(AlarmManager.RTC_WAKEUP, next, 5 * 60_000L, pi)
                }
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, next, pi)
            }
            Log.i("FordHome", "Programmation ${schedule.id} armée pour $next")
        } catch (e: SecurityException) {
            am.set(AlarmManager.RTC_WAKEUP, next, pi)
        }
    }

    fun cancel(context: Context, id: String) {
        alarmManager(context).cancel(intentFor(context, id))
    }

    /** Ré-arme toutes les programmations actives (après modif, ou au redémarrage). */
    fun syncAll(context: Context) {
        for (s in ScheduleStore(context).load()) {
            if (s.enabled) arm(context, s) else cancel(context, s.id)
        }
    }
}
