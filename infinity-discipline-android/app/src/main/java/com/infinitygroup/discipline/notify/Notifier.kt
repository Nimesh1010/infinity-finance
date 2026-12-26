package com.infinitygroup.discipline.notify

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.infinitygroup.discipline.MainActivity
import com.infinitygroup.discipline.R

object Notifier {
    const val DAILY = "daily"
    const val HABITS = "habits"
    const val TIMERS = "timers"

    fun createChannels(ctx: Context) {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        fun channel(id: String, name: String, about: String) =
            NotificationChannel(id, name, NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = about
                lockscreenVisibility = NotificationCompat.VISIBILITY_PRIVATE
            }
        manager.createNotificationChannels(
            listOf(
                channel(DAILY, ctx.getString(R.string.daily_prompts), ctx.getString(R.string.morning_midday_workout_and_evening_prompts)),
                channel(HABITS, ctx.getString(R.string.habit_reminders), ctx.getString(R.string.reminders_you_set_on_individual_habits)),
                channel(TIMERS, ctx.getString(R.string.timers), ctx.getString(R.string.tells_you_when_a_countdown_has)),
            )
        )
    }

    fun allowed(ctx: Context): Boolean {
        val granted = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return granted && NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    @SuppressLint("MissingPermission") // Checked by allowed().
    fun show(ctx: Context, id: Int, channel: String, title: String, text: String, snooze: PendingIntent? = null) {
        if (!allowed(ctx)) return
        val open = PendingIntent.getActivity(
            ctx, 0,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_infinity)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        if (snooze != null) builder.addAction(0, ctx.getString(R.string.snooze_10_minutes), snooze)
        NotificationManagerCompat.from(ctx).notify(id, builder.build())
    }
}
