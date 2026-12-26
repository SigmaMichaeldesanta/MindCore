package com.mindcore.oss.alarm

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Re-registers all upcoming reminder alarms after device reboot, clock/timezone changes,
 * or exact-alarm permission changes.
 */
class ReminderBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val shouldReschedule = action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED

        if (!shouldReschedule) return

        val appCtx = context.applicationContext
        val pendingResult = goAsync()
        Thread {
            try {
                ReminderAlarmScheduler.rescheduleAllUpcoming(appCtx)
            } finally {
                pendingResult.finish()
            }
        }.start()
    }
}
