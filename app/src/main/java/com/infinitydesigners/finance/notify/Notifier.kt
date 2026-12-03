package com.infinitydesigners.finance.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.infinitydesigners.finance.MainActivity
import com.infinitydesigners.finance.R

object Channels {
    const val DAILY_BUDGET = "daily_budget"
    const val MONTHLY_BUDGET = "monthly_budget"
    const val PAYMENTS = "recurring_payments"
    const val INVESTMENTS = "investments"
    const val REMINDERS = "daily_reminders"

    fun label(id: String) = when (id) {
        DAILY_BUDGET -> "Daily budget"; MONTHLY_BUDGET -> "Monthly budget"; PAYMENTS -> "Recurring payments"
        INVESTMENTS -> "Investments"; REMINDERS -> "Daily reminders"; else -> id
    }
}

object Notifier {

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val list = listOf(
            NotificationChannel(Channels.DAILY_BUDGET, "Daily budget alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warnings when today's spending crosses a threshold"; enableVibration(true)
            },
            NotificationChannel(Channels.MONTHLY_BUDGET, "Monthly budget alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Warnings when monthly spending crosses a threshold"; enableVibration(true)
            },
            NotificationChannel(Channels.PAYMENTS, "Recurring payments", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Reminders before compulsory payments are due"
            },
            NotificationChannel(Channels.INVESTMENTS, "Investments", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Fixed deposit maturity and money market reminders"
            },
            NotificationChannel(Channels.REMINDERS, "Daily summaries", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Morning allowance, evening summary, weekly and monthly reports"
            },
        )
        nm.createNotificationChannels(list)
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun show(context: Context, channel: String, id: Int, title: String, text: String) {
        if (!canNotify(context)) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_infinity)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(
                if (channel == Channels.DAILY_BUDGET || channel == Channels.MONTHLY_BUDGET) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .build()
        try {
            NotificationManagerCompat.from(context).notify(id, n)
        } catch (e: SecurityException) {
            // Permission revoked between the check and the call; the alert remains in in-app history.
        }
    }

    fun vibrate(context: Context) {
        val v: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
            context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        v?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 120, 80, 120), -1))
    }
}
