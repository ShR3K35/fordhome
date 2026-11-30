package com.shr3k35.fordhome.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.shr3k35.fordhome.data.Schedule
import com.shr3k35.fordhome.data.ScheduleStore

/** Déclenché par l'alarme : lance le worker de démarrage, puis ré-arme la suite. */
class ScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(ScheduleScheduler.EXTRA_ID) ?: return
        val store = ScheduleStore(context)
        val schedule = store.find(id) ?: return
        if (!schedule.enabled) return

        // Lance le démarrage (le worker survit à la fin du receiver).
        val work = OneTimeWorkRequestBuilder<RemoteStartWorker>()
            .setInputData(workDataOf(RemoteStartWorker.KEY_SCHEDULE_ID to id))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        WorkManager.getInstance(context).enqueue(work)

        // Ponctuel : on le désactive après usage. Hebdo : on ré-arme le prochain jour.
        if (schedule.weekly) {
            ScheduleScheduler.arm(context, schedule)
        } else {
            val updated = store.load().map { if (it.id == id) it.copy(enabled = false) else it }
            store.save(updated)
            ScheduleScheduler.cancel(context, id)
        }
    }
}
