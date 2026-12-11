package com.postclock.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.postclock.data.Repo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

private fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try { block() } catch (e: Exception) { android.util.Log.e("PostClock", "receiver failed", e) } finally { pending.finish() }
    }
}

/** A scheduled reminder fired. The repository decides whether it is still due (status, version, duplicate). */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidAlarmGateway.ACTION_FIRE) return
        val spec = AndroidAlarmGateway.specFrom(intent) ?: return
        runAsync { Repo.get(context).handleAlarm(spec) }
    }
}

/** Notification actions that do not open UI: Snooze 15 min and Mark posted. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("occ") ?: return
        val repo = Repo.get(context)
        when (intent.action) {
            ACTION_SNOOZE -> runAsync { repo.snooze(id); Notifier.cancel(context, id) }
            ACTION_POSTED -> runAsync { repo.markPosted(id); Notifier.cancel(context, id) }
        }
    }

    companion object {
        const val ACTION_SNOOZE = "com.postclock.SNOOZE"
        const val ACTION_POSTED = "com.postclock.POSTED"
        fun intent(ctx: Context, action: String, occId: String): Intent =
            Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra("occ", occId)
                .setData(android.net.Uri.parse("postclock://action/${android.net.Uri.encode(occId)}/$action"))
    }
}

/** Reboot, app update, clock or time-zone change, exact-alarm access change: rebuild upcoming alarms. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in HANDLED) return
        runAsync { Repo.get(context).onSystemEvent(action) }
        RefillWorker.runSoon(context, full = true)
    }

    companion object {
        val HANDLED = setOf(
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED, "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        )
    }
}

/** Background reconciliation: refills the rolling 30-day plan and the alarm window even if the app is never opened. */
class RefillWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        return try {
            Repo.get(applicationContext).refresh(full = inputData.getBoolean("full", false))
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun schedulePeriodic(ctx: Context) {
            val req = PeriodicWorkRequestBuilder<RefillWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("postclock-refill", ExistingPeriodicWorkPolicy.KEEP, req)
        }

        fun runSoon(ctx: Context, full: Boolean) {
            val req = OneTimeWorkRequestBuilder<RefillWorker>().setInputData(workDataOf("full" to full)).build()
            WorkManager.getInstance(ctx).enqueueUniqueWork("postclock-refill-now", ExistingWorkPolicy.REPLACE, req)
        }
    }
}
