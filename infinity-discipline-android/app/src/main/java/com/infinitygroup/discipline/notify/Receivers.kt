package com.infinitygroup.discipline.notify

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.infinitygroup.discipline.AppContainer
import com.infinitygroup.discipline.InfinityApp
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private fun BroadcastReceiver.runAsync(ctx: Context, block: suspend (AppContainer) -> Unit) {
    val container = (ctx.applicationContext as InfinityApp).container
    val pending = goAsync()
    container.scope.launch {
        try {
            if (container.openError == null && container.settings.now().onboarded) block(container)
        } finally {
            pending.finish()
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.data?.lastPathSegment ?: return
        val slot = intent.getStringExtra(ReminderScheduler.EXTRA_SLOT).orEmpty()
        val snooze = intent.action == ReminderScheduler.ACTION_SNOOZE
        if (snooze) NotificationManagerCompat.from(context).cancel(ReminderScheduler.id(key))
        runAsync(context) { if (snooze) it.reminders.snooze(key) else it.reminders.deliver(key, slot) }
    }
}

/** Alarms are lost on restart and wrong after a clock or timezone change, so they are planned again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> runAsync(context) {
                it.reminders.scheduleAll()
                it.repository.dao.urgeInProgress()?.timerEndsAt?.let(it.reminders::scheduleUrgeEnd)
            }
        }
    }
}

/** Finalises ended days even when the app is not opened. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as InfinityApp).container
        if (container.openError == null && container.settings.now().onboarded) {
            container.repository.catchUp()
            container.reminders.scheduleAll()
        }
        return Result.success()
    }

    companion object {
        fun enqueue(ctx: Context) {
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                "daily", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(12, TimeUnit.HOURS).build(),
            )
        }
    }
}
