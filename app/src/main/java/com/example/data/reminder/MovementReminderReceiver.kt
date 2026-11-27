package com.example.data.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MovementReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val prefs = UserPreferencesRepository(appContext).preferencesFlow.first()
                if (!prefs.reminderEnabled) return@launch

                val shouldNotify = if (prefs.reminderSkipIfLoggedToday) {
                    val startOfToday = MovementReminderScheduler.startOfTodayMillis()
                    prefs.lastLoggedTransactionAt < startOfToday
                } else {
                    true
                }

                if (shouldNotify) {
                    MovementReminderScheduler.showMovementReminderNotification(appContext)
                }

                MovementReminderScheduler.scheduleDailyReminder(
                    context = appContext,
                    hour = prefs.reminderHour,
                    minute = prefs.reminderMinute
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
