package com.infinitydesigners.mode.notify

import android.Manifest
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
import com.infinitydesigners.mode.MainActivity
import com.infinitydesigners.mode.R

object Channels {
    const val ROUTINE = "routine"
    const val CHECKIN = "checkins"
    const val HABITS = "habits"
    const val FOCUS = "focus"
    const val WELLBEING = "wellbeing"
}

object Notifier {
    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(Channels.ROUTINE, "Daily routine", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Morning, afternoon and evening routine reminders" },
                NotificationChannel(Channels.CHECKIN, "Check-ins & reviews", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Morning and evening check-ins and the weekly review" },
                NotificationChannel(Channels.HABITS, "Habit reminders", NotificationManager.IMPORTANCE_DEFAULT).apply { description = "Reminders for habits you set" },
                NotificationChannel(Channels.FOCUS, "Focus & breaks", NotificationManager.IMPORTANCE_HIGH).apply { description = "Focus sessions, timers and break reminders" },
                NotificationChannel(Channels.WELLBEING, "Sleep & wellbeing", NotificationManager.IMPORTANCE_LOW).apply { description = "Sleep preparation reminders" },
            )
        )
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun show(context: Context, channel: String, id: Int, title: String, text: String, openTab: String? = null) {
        if (!canNotify(context)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openTab != null) putExtra(MainActivity.EXTRA_TAB, openTab)
        }
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_mode)
            .setColor(0xFFC6A76B.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (e: SecurityException) {
            // Permission was revoked between the check and the call.
        }
    }
}
