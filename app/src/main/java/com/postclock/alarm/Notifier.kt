package com.postclock.alarm

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.postclock.R
import com.postclock.core.AlarmKind
import com.postclock.core.AlarmSpec
import com.postclock.core.AppSettings
import com.postclock.core.Countries
import com.postclock.core.Fmt
import com.postclock.core.Occurrence
import com.postclock.core.Platform
import com.postclock.core.Profile
import com.postclock.ui.MainActivity

object Notifier {
    const val CH_PUBLISH = "publish"
    const val CH_PREP = "prep"
    const val EXTRA_OCC = "occurrenceId"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_PUBLISH, "Publish reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Time to publish a planned post"
        })
        nm.createNotificationChannel(NotificationChannel(CH_PREP, "Preparation and upload reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Advance notice before a planned post"
        })
    }

    fun canNotify(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    fun notificationId(occId: String) = occId.hashCode()

    fun platformIntent(ctx: Context, p: Platform): Intent {
        val launch = ctx.packageManager.getLaunchIntentForPackage(p.packageName)
        return (launch ?: Intent(Intent.ACTION_VIEW, Uri.parse(p.webUrl))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun browserIntent(p: Platform): Intent = Intent(Intent.ACTION_VIEW, Uri.parse(p.webUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openPostIntent(ctx: Context, occId: String): Intent =
        Intent(ctx, MainActivity::class.java).putExtra(EXTRA_OCC, occId)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun show(ctx: Context, occ: Occurrence, spec: AlarmSpec, profile: Profile?, settings: AppSettings) {
        Fmt.h24 = android.text.format.DateFormat.is24HourFormat(ctx)
        val home = java.time.ZoneId.systemDefault()
        val audience = Countries.safeZone(occ.anchorZone)
        val action = occ.format.reminderText(profile?.topics.orEmpty(), occ.markets)
        val title = when (spec.kind) {
            AlarmKind.PREP -> "In ${spec.minutesBefore} min: ${action.replaceFirstChar { it.lowercase() }.removePrefix("time to ")}"
            AlarmKind.UPLOAD -> "Upload now: ${occ.format.noun} publishes at ${Fmt.time(occ.publishAt, home)}"
            AlarmKind.PUBLISH -> if (occ.notifyAt != null && occ.notifyAt == spec.at) "Before quiet hours: ${occ.format.noun} is due ${Fmt.dayTime(occ.publishAt, home)}" else action
            AlarmKind.SNOOZE -> action
        }
        val body = buildString {
            if (occ.title.isNotBlank()) append(occ.title).append('\n')
            append("${Fmt.timeDate(occ.publishAt, audience)} in ${Countries.city(audience.id)}")
            append("\n${Fmt.timeDate(occ.publishAt, home)} your time")
            profile?.let { append("\nProfile: ${it.name}") }
        }
        val id = notificationId(occ.id)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val open = PendingIntent.getActivity(ctx, id, openPostIntent(ctx, occ.id), flags)
        val platform = PendingIntent.getActivity(ctx, id + 1, platformIntent(ctx, occ.format.platform), flags)
        val snooze = PendingIntent.getBroadcast(ctx, id + 2, ActionReceiver.intent(ctx, ActionReceiver.ACTION_SNOOZE, occ.id), flags)
        val posted = PendingIntent.getBroadcast(ctx, id + 3, ActionReceiver.intent(ctx, ActionReceiver.ACTION_POSTED, occ.id), flags)
        val n = NotificationCompat.Builder(ctx, if (spec.kind == AlarmKind.PREP || spec.kind == AlarmKind.UPLOAD) CH_PREP else CH_PUBLISH)
            .setSmallIcon(R.drawable.ic_stat_postclock)
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(0, "Open ${occ.format.platform.label}", platform)
            .addAction(0, "Snooze 15 min", snooze)
            .addAction(0, "Mark posted", posted)
            .build()
        post(ctx, id, n)
    }

    fun showTest(ctx: Context): Boolean {
        val n = NotificationCompat.Builder(ctx, CH_PUBLISH)
            .setSmallIcon(R.drawable.ic_stat_postclock)
            .setContentTitle("PostClock test notification")
            .setContentText("Reminders will look like this.")
            .setContentIntent(PendingIntent.getActivity(ctx, 7, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
            .setAutoCancel(true)
            .build()
        return post(ctx, 7, n)
    }

    private fun post(ctx: Context, id: Int, n: android.app.Notification): Boolean {
        if (!canNotify(ctx)) return false
        return try { NotificationManagerCompat.from(ctx).notify(id, n); true } catch (e: SecurityException) { false }
    }

    fun cancel(ctx: Context, occId: String) = NotificationManagerCompat.from(ctx).cancel(notificationId(occId))
}
