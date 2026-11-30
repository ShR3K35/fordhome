package com.shr3k35.fordhome.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Les alarmes sont perdues au redémarrage du téléphone : on les repose. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON" -> ScheduleScheduler.syncAll(context)
        }
    }
}
