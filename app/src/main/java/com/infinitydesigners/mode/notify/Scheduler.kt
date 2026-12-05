package com.infinitydesigners.mode.notify

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.infinitydesigners.mode.ModeApp
import com.infinitydesigners.mode.data.CheckInEntity
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.HabitEntity
import com.infinitydesigners.mode.data.HabitLogEntity
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.data.TaskEntity
import com.infinitydesigners.mode.engine.Category
import com.infinitydesigners.mode.engine.Slot
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class Due(val key: String, val minute: Int, val channel: String, val title: String, val text: String, val tab: String? = null, val type: String)

/** Pure planning of today's reminders, so it can be unit-tested. */
object Reminders {
    private fun pick(day: Long, options: List<String>) = options[(day % options.size).toInt()]

    fun typeAllowed(s: Settings, type: String): Boolean {
        if (!s.notifEnabled) return false
        val styleOk = when (s.notifStyle) {
            "ESSENTIAL" -> type in setOf("checkin", "sleep", "weekly")
            "FULL" -> true
            else -> type != "break"
        }
        val toggle = when (type) {
            "routine" -> s.nRoutine; "focus" -> s.nFocus; "habit" -> s.nHabits; "checkin" -> s.nCheckIns
            "sleep" -> s.nSleep; "break" -> s.nBreaks; "weekly" -> s.nWeekly; else -> true
        }
        return styleOk && toggle
    }

    fun plan(
        s: Settings, day: Long, tasks: List<TaskEntity>, habits: List<HabitEntity>, logsToday: List<HabitLogEntity>,
        checkIns: List<CheckInEntity>, reviewDoneRecently: Boolean,
    ): List<Due> {
        val out = mutableListOf<Due>()
        val name = s.name.takeIf { it.isNotBlank() }?.let { ", $it" } ?: ""
        val dow = LocalDate.ofEpochDay(day).dayOfWeek.value

        if (checkIns.none { it.kind == "MORNING" }) out += Due(
            "checkin_m", s.morningCheckIn, Channels.CHECKIN, "Good morning$name",
            pick(day, listOf("How did you sleep? A 30-second check-in tunes today's routine.", "Start with a quick check-in so today's plan fits how you feel.", "Take a moment to check in with yourself before the day begins.")),
            "today", "checkin",
        )
        if (checkIns.none { it.kind == "EVENING" }) out += Due(
            "checkin_e", s.eveningCheckIn, Channels.CHECKIN, "Evening check-in",
            pick(day, listOf("How was today? A short reflection helps MODE adapt tomorrow.", "Wind down with a quick check-in.", "Notice how today went — energy, mood, focus.")),
            "today", "checkin",
        )

        for (slot in Slot.entries) {
            val pending = tasks.filter { it.slot == slot.name && it.status == "PENDING" }.sortedBy { it.timeMinutes }
            if (pending.isEmpty()) continue
            val first = pending.first()
            val count = if (pending.size == 1) "1 task" else "${pending.size} tasks"
            out += Due(
                "routine_${slot.name}", first.timeMinutes, Channels.ROUTINE, "${slot.label} routine · $count",
                "First: ${first.title} (${first.minutes} min).", "today", "routine",
            )
        }
        for (t in tasks.filter { it.category == Category.FOCUS.name && it.status == "PENDING" }) {
            out += Due("focus_${t.id}", t.timeMinutes, Channels.FOCUS, "Focus session: ${t.title}", "Silence notifications, pick one task and start the timer when ready.", "today", "focus")
        }
        for (h in habits.filter { it.reminderMinutes >= 0 }) {
            val logs = logsToday.filter { it.habitId == h.id }
            val text = if (h.kind == "BUILD") {
                val done = logs.filter { it.type == "DONE" }.sumOf { it.amount }
                if (done >= h.dailyTarget) continue
                "A small step counts. ${done}/${h.dailyTarget} ${h.unit} so far today."
            } else {
                if (h.replacement.isNotBlank()) "If an urge comes up, try: ${h.replacement}." else "Notice any urges today and log them — awareness is progress."
            }
            out += Due("habit_${h.id}", h.reminderMinutes, Channels.HABITS, h.name, text, "progress", "habit")
        }
        val sleepAt = s.sleep
        out += Due(
            "sleep", (sleepAt - s.sleepPrepLead + 1440) % 1440, Channels.WELLBEING, "Time to wind down",
            pick(day, listOf("Dim the lights and put your phone on charge. Rest is part of discipline.", "Your wind-down starts now. Tomorrow's energy begins tonight.", "Screens down, lights low. A calm evening helps you sleep.")),
            "reset", "sleep",
        )
        if (dow in s.workDays && s.breakInterval > 0) {
            var t = s.workStart + s.breakInterval
            while (t < s.workEnd) {
                out += Due("break_$t", t, Channels.FOCUS, "Take a short break", pick(day + t, Guided_ideas), "reset", "break")
                t += s.breakInterval
            }
        }
        if (dow == s.weeklyDay && !reviewDoneRecently) out += Due(
            "weekly", (s.eveningCheckIn - 30).coerceAtLeast(9 * 60), Channels.CHECKIN, "Your weekly review",
            "Five minutes to look back on the week and set your focus for the next one.", "progress", "weekly",
        )
        return out.filter { typeAllowed(s, it.type) }
    }

    private val Guided_ideas = listOf(
        "Stand up, stretch and look at something far away for a minute.", "Refill your water and take a few slow breaths.",
        "Step away from the screen for five minutes.", "Roll your shoulders and walk for a few minutes.",
    )
}

object Scheduler {
    private const val PERIODIC = "mode_reminders"
    private const val NEXT = "mode_next_reminder"

    fun schedule(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<ReminderWorker>(15, TimeUnit.MINUTES).build())
        wm.enqueueUniqueWork(NEXT, ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(5, TimeUnit.SECONDS).build())
    }

    fun scheduleAt(context: Context, delayMs: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            NEXT, ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ReminderWorker>().setInitialDelay(delayMs.coerceAtLeast(30_000), TimeUnit.MILLISECONDS).build(),
        )
    }

    /** One-off notification (e.g. focus timer finished), delivered even if the app is closed. */
    fun timer(context: Context, tag: String, delayMs: Long, title: String, text: String) {
        val data = Data.Builder().putString("title", title).putString("text", text).build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "timer_$tag", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<TimerWorker>().setInitialDelay(delayMs.coerceAtLeast(1000), TimeUnit.MILLISECONDS).setInputData(data).build(),
        )
    }

    fun cancelTimer(context: Context, tag: String) = WorkManager.getInstance(context).cancelUniqueWork("timer_$tag")
}

class ReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as? ModeApp ?: return Result.success()
        return try {
            val repo = app.repo
            val s = repo.settings()
            if (!s.onboarded) return Result.success()
            val day = Clock.todayEpoch()
            val now = Clock.nowMinutes()
            repo.ensureRoutine(day)
            val dao = repo.dao
            val reviewRecent = dao.reviews().firstOrNull()?.let { it.timestamp > Clock.now() - 5L * 24 * 3600 * 1000 } ?: false
            val due = Reminders.plan(
                s, day, dao.tasksForDay(day), dao.habits(), dao.habitLogsSince(day).filter { it.epochDay == day },
                dao.checkInsSince(day).filter { it.epochDay == day }, reviewRecent,
            )
            val quiet = s.quietEnabled && Settings.inQuiet(now, s.quietStart, s.quietEnd)
            for (d in due) {
                if (now < d.minute || now >= d.minute + 60) continue
                val key = "sent_${day}_${d.key}"
                if (s.get(key) != null) continue
                if (!quiet) Notifier.show(applicationContext, d.channel, (d.key.hashCode() and 0x7fffffff), d.title, d.text, d.tab)
                repo.put(key, "1")
            }
            val next = due.map { it.minute }.filter { it > now }.minOrNull()
            if (next != null) Scheduler.scheduleAt(applicationContext, (next - now) * 60_000L + 5_000L)
            else Scheduler.scheduleAt(applicationContext, ((1440 - now) + s.morningCheckIn.coerceAtMost(s.wake + 60)) * 60_000L)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}

class TimerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Notifier.show(
            applicationContext, Channels.FOCUS, 9001,
            inputData.getString("title") ?: "Timer finished", inputData.getString("text") ?: "", "today",
        )
        return Result.success()
    }
}
