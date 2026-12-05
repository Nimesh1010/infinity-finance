package com.infinitydesigners.mode.data

/** Typed view of the key/value settings table. Times are minutes after midnight. */
data class Settings(val raw: Map<String, String>) {
    private fun s(k: String, d: String) = raw[k] ?: d
    private fun i(k: String, d: Int) = raw[k]?.toIntOrNull() ?: d
    private fun b(k: String, d: Boolean) = raw[k]?.let { it == "1" } ?: d

    val onboarded get() = b(K.ONBOARDED, false)
    val name get() = s(K.NAME, "")
    val wake get() = i(K.WAKE, 6 * 60 + 30)
    val sleep get() = i(K.SLEEP, 22 * 60 + 30)
    val workStart get() = i(K.WORK_START, 9 * 60)
    val workEnd get() = i(K.WORK_END, 17 * 60)
    val workDays: Set<Int> get() = s(K.WORK_DAYS, "1,2,3,4,5").split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    val available get() = i(K.AVAILABLE, 45)
    val theme get() = s(K.THEME, "DARK")
    val haptics get() = b(K.HAPTICS, true)
    val lockEnabled get() = b(K.LOCK, false)
    val biometric get() = b(K.BIOMETRIC, false)
    val lockTimeoutSec get() = i(K.LOCK_TIMEOUT, 60)
    val adaptive get() = b(K.ADAPTIVE, true)
    val supportPrompts get() = b(K.SUPPORT, true)
    val tags: Set<String> get() = s(K.TAGS, "").split(",").filter { it.isNotBlank() }.toSet()
    val priorities: Set<String> get() = s(K.PRIORITIES, "").split(",").filter { it.isNotBlank() }.toSet()
    val weakness get() = s(K.WEAKNESS, "")
    val onboardingAnswers get() = raw[K.ONB_ANSWERS]

    // Notifications
    val notifEnabled get() = b(K.N_ENABLED, true)
    val notifStyle get() = s(K.N_STYLE, "BALANCED") // ESSENTIAL, BALANCED, FULL
    val nRoutine get() = b(K.N_ROUTINE, true)
    val nHabits get() = b(K.N_HABITS, true)
    val nCheckIns get() = b(K.N_CHECKINS, true)
    val nFocus get() = b(K.N_FOCUS, true)
    val nBreaks get() = b(K.N_BREAKS, false)
    val nSleep get() = b(K.N_SLEEP, true)
    val nWeekly get() = b(K.N_WEEKLY, true)
    val morningCheckIn get() = i(K.MORNING_CHECKIN, wake + 20)
    val eveningCheckIn get() = i(K.EVENING_CHECKIN, (sleep - 90).coerceAtLeast(18 * 60))
    val quietStart get() = i(K.QUIET_START, (sleep + 15) % 1440)
    val quietEnd get() = i(K.QUIET_END, wake)
    val quietEnabled get() = b(K.QUIET_ENABLED, true)
    val breakInterval get() = i(K.BREAK_INTERVAL, 90)
    val weeklyDay get() = i(K.WEEKLY_DAY, 7) // ISO day of week, 7 = Sunday
    val sleepPrepLead get() = i(K.SLEEP_LEAD, 45)

    fun get(k: String) = raw[k]

    object K {
        const val ONBOARDED = "onboarded"
        const val NAME = "name"
        const val WAKE = "wake"
        const val SLEEP = "sleep"
        const val WORK_START = "work_start"
        const val WORK_END = "work_end"
        const val WORK_DAYS = "work_days"
        const val AVAILABLE = "available"
        const val THEME = "theme"
        const val HAPTICS = "haptics"
        const val LOCK = "lock"
        const val BIOMETRIC = "biometric"
        const val LOCK_TIMEOUT = "lock_timeout"
        const val ADAPTIVE = "adaptive"
        const val SUPPORT = "support"
        const val TAGS = "tags"
        const val PRIORITIES = "priorities"
        const val WEAKNESS = "weakness"
        const val ONB_ANSWERS = "onb_answers"
        const val ONB_STEP = "onb_step"
        const val N_ENABLED = "n_enabled"
        const val N_STYLE = "n_style"
        const val N_ROUTINE = "n_routine"
        const val N_HABITS = "n_habits"
        const val N_CHECKINS = "n_checkins"
        const val N_FOCUS = "n_focus"
        const val N_BREAKS = "n_breaks"
        const val N_SLEEP = "n_sleep"
        const val N_WEEKLY = "n_weekly"
        const val MORNING_CHECKIN = "morning_checkin"
        const val EVENING_CHECKIN = "evening_checkin"
        const val QUIET_START = "quiet_start"
        const val QUIET_END = "quiet_end"
        const val QUIET_ENABLED = "quiet_enabled"
        const val BREAK_INTERVAL = "break_interval"
        const val WEEKLY_DAY = "weekly_day"
        const val SLEEP_LEAD = "sleep_lead"
        const val AVOID = "avoid_templates"
    }

    companion object {
        fun fmtTime(min: Int): String {
            val m = ((min % 1440) + 1440) % 1440
            val h = m / 60
            val mm = m % 60
            val ampm = if (h < 12) "AM" else "PM"
            val h12 = if (h % 12 == 0) 12 else h % 12
            return "%d:%02d %s".format(h12, mm, ampm)
        }

        fun inQuiet(now: Int, start: Int, end: Int): Boolean =
            if (start == end) false else if (start < end) now in start until end else now >= start || now < end
    }
}
