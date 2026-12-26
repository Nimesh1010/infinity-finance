package com.infinitygroup.discipline.notify

import com.infinitygroup.discipline.R
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.infinitygroup.discipline.core.HabitStatus
import com.infinitygroup.discipline.core.Reminders
import com.infinitygroup.discipline.core.UrgeOutcome
import com.infinitygroup.discipline.core.Weekdays
import com.infinitygroup.discipline.data.Evaluator
import com.infinitygroup.discipline.data.InfinityRepository
import com.infinitygroup.discipline.data.NotificationPreference
import com.infinitygroup.discipline.data.SettingsStore
import com.infinitygroup.discipline.data.UserProfile
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The configurable daily prompts. */
enum class Prompt(val key: String) {
    MORNING("morning"), FOCUS("focus"), MIDDAY("midday"), WORKOUT("workout"), EVENING("evening");

    fun text(ctx: Context): String = when (this) {
        MORNING -> ctx.getString(R.string.good_morning_your_first_commitment_starts)
        FOCUS -> ctx.getString(R.string.time_for_your_most_important_work)
        MIDDAY -> ctx.getString(R.string.check_your_progress_and_remaining_priorities)
        WORKOUT -> ctx.getString(R.string.prepare_for_your_scheduled_workout)
        EVENING -> ctx.getString(R.string.finish_today_prepare_tomorrow)
    }

    companion object {
        fun defaults(profile: UserProfile, enabled: Boolean) = listOf(
            NotificationPreference(MORNING.key, enabled, profile.wakeMinute, Weekdays.ALL),
            NotificationPreference(FOCUS.key, enabled, 8 * 60 + 30, Weekdays.ALL),
            NotificationPreference(MIDDAY.key, enabled, 12 * 60, Weekdays.ALL),
            NotificationPreference(
                WORKOUT.key, enabled && profile.gymMinute != null,
                ((profile.gymMinute ?: (19 * 60)) - 30).coerceAtLeast(0), profile.gymDays.takeIf { it != 0 } ?: Weekdays.ALL,
            ),
            NotificationPreference(EVENING.key, enabled, (profile.bedMinute - 60).mod(1440), Weekdays.ALL),
        )
    }
}

/**
 * One inexact alarm per reminder, each carrying a stable identity so rescheduling replaces rather than
 * duplicates it. Inexact alarms need no special permission; Android may deliver them a little late.
 */
class ReminderScheduler(
    private val ctx: Context,
    private val repository: InfinityRepository,
    private val settings: SettingsStore,
) {
    private val alarms = ctx.getSystemService(AlarmManager::class.java)

    private fun intent(key: String, slot: String = "") = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE).setData("infinity://reminder/$key".toUri()).putExtra(EXTRA_SLOT, slot),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun set(key: String, at: Instant, slot: String) =
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent(key, slot))

    private fun setNext(key: String, minute: Int, weekdays: Int) {
        val next = Reminders.next(LocalDateTime.now(), minute, weekdays)
        if (next == null) alarms.cancel(intent(key)) else set(key, next.atZone(ZoneId.systemDefault()).toInstant(), next.toString())
    }

    suspend fun scheduleAll() {
        for (pref in repository.dao.notificationPreferencesNow()) {
            if (pref.enabled) setNext(pref.key, pref.minuteOfDay, pref.weekdays) else alarms.cancel(intent(pref.key))
        }
        for (habit in repository.dao.habitsNow()) {
            val minute = habit.reminderMinute
            if (minute != null && habit.archivedAt == null) setNext("habit-${habit.id}", minute, Weekdays.ALL)
            else alarms.cancel(intent("habit-${habit.id}"))
        }
    }

    suspend fun cancelAll() {
        Prompt.entries.forEach { alarms.cancel(intent(it.key)) }
        repository.dao.habitsNow().forEach { alarms.cancel(intent("habit-${it.id}")) }
        alarms.cancel(intent(URGE))
    }

    fun cancelHabit(id: Long) = alarms.cancel(intent("habit-$id"))
    fun scheduleUrgeEnd(at: Instant) = set(URGE, at, at.toString())
    fun cancelUrgeEnd() = alarms.cancel(intent(URGE))
    fun snooze(key: String) = Instant.now().plusSeconds(600).let { set(key, it, "snooze-$it") }

    private fun snoozeIntent(key: String) = PendingIntent.getBroadcast(
        ctx, 0,
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_SNOOZE).setData("infinity://reminder/$key".toUri()),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Decides at delivery time whether the reminder is still wanted, then plans the next one. */
    suspend fun deliver(key: String, slot: String) {
        val appName = ctx.getString(R.string.app_name)
        if (key == URGE) {
            val open = repository.dao.urgeInProgress()
            if (open?.outcome == UrgeOutcome.IN_PROGRESS) {
                Notifier.show(ctx, id(key), Notifier.TIMERS, appName, ctx.getString(R.string.your_countdown_has_finished_open_infinity))
            }
            return
        }
        if (settings.claimDelivery(key, slot) && !quietNow()) {
            val today = LocalDate.now()
            val prompt = Prompt.entries.firstOrNull { it.key == key }
            if (prompt != null) {
                if (repository.dao.notificationPreferencesNow().any { it.key == key && it.enabled }) {
                    Notifier.show(ctx, id(key), Notifier.DAILY, appName, prompt.text(ctx), snoozeIntent(key))
                }
            } else {
                val habit = repository.dao.habit(key.removePrefix("habit-").toLongOrNull() ?: -1)
                if (habit != null && habit.archivedAt == null) {
                    val evaluator = Evaluator(listOf(habit), repository.dao.rulesNow(), repository.dao.logsNow(today, today), today)
                    if (evaluator.status(habit, today) in listOf(HabitStatus.PENDING, HabitStatus.PARTIAL)) {
                        val text = if (habit.isPrivate) ctx.getString(R.string.you_have_a_reminder_waiting) else habit.name
                        Notifier.show(ctx, id(key), Notifier.HABITS, appName, text, snoozeIntent(key))
                    }
                }
            }
        }
        scheduleAll()
    }

    private suspend fun quietNow(): Boolean {
        val profile = repository.dao.profileNow() ?: return false
        return Reminders.isQuiet(LocalTime.now().let { it.hour * 60 + it.minute }, profile.bedMinute, profile.wakeMinute)
    }

    companion object {
        const val ACTION_FIRE = "com.infinitygroup.discipline.REMIND"
        const val ACTION_SNOOZE = "com.infinitygroup.discipline.SNOOZE"
        const val EXTRA_SLOT = "slot"
        const val URGE = "urge"
        fun id(key: String) = key.hashCode()
    }
}
