package com.infinitygroup.discipline.data

import com.infinitygroup.discipline.R
import android.content.Context
import com.infinitygroup.discipline.core.HabitCategory
import com.infinitygroup.discipline.core.MeasurementType
import com.infinitygroup.discipline.core.Money
import com.infinitygroup.discipline.core.TrackerType
import com.infinitygroup.discipline.core.Weekdays
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate

/** The ten default scoring habits. Weights add up to 100 when all are active. */
data class DefaultHabit(
    val key: String,
    val name: String,
    val description: String,
    val icon: String,
    val colour: Int,
    val category: HabitCategory,
    val weight: Int,
    val type: MeasurementType = MeasurementType.YES_NO,
    val target: Double? = null,
    val unit: String = "",
    val scheduledDays: Int = Weekdays.ALL,
    val recoveryDays: Int = 0,
    val isPrivate: Boolean = false,
)

object Seed {
    fun habits(ctx: Context, profile: UserProfile): List<DefaultHabit> {
        // Gym days become training days and the rest planned recovery. Without a gym schedule,
        // Thursday and Sunday are the default recovery days.
        val recovery = if (profile.gymDays != 0) Weekdays.ALL and profile.gymDays.inv() else Weekdays.bit(4) or Weekdays.bit(7)
        return listOf(
            DefaultHabit("wake", ctx.getString(R.string.wake_up_on_time), "", "sun", 0, HabitCategory.HEALTH, 5),
            DefaultHabit(
                "sleep", ctx.getString(R.string.sleep_target_achieved), "", "moon", 1, HabitCategory.HEALTH, 10,
                MeasurementType.MINIMUM, profile.sleepTargetHours, ctx.getString(R.string.hours),
            ),
            DefaultHabit("smoking", ctx.getString(R.string.smoke_free), "", "smoke_free", 2, HabitCategory.RECOVERY, 15, MeasurementType.AVOIDANCE),
            DefaultHabit(
                "pornography", ctx.getString(R.string.porn_free), "", "shield", 3, HabitCategory.RECOVERY, 15,
                MeasurementType.AVOIDANCE, isPrivate = true,
            ),
            DefaultHabit(
                "exercise", ctx.getString(R.string.exercise_or_planned_recovery), "", "fitness", 4, HabitCategory.FITNESS, 10,
                MeasurementType.SCHEDULED, scheduledDays = Weekdays.ALL and recovery.inv(), recoveryDays = recovery,
            ),
            DefaultHabit("eating", ctx.getString(R.string.healthy_eating), "", "food", 2, HabitCategory.HEALTH, 10),
            DefaultHabit(
                "focus", ctx.getString(R.string.focused_work_completed), "", "focus", 0, HabitCategory.PRODUCTIVITY, 15,
                MeasurementType.DURATION, 240.0, ctx.getString(R.string.minutes),
            ),
            DefaultHabit(
                "screen", ctx.getString(R.string.screen_time_controlled), "", "phone", 5, HabitCategory.PRODUCTIVITY, 5,
                MeasurementType.MAXIMUM, 120.0, ctx.getString(R.string.minutes),
            ),
            DefaultHabit("finance", ctx.getString(R.string.financial_discipline), "", "wallet", 6, HabitCategory.FINANCE, 10),
            DefaultHabit("planning", ctx.getString(R.string.evening_planning), "", "plan", 7, HabitCategory.PRODUCTIVITY, 5),
        )
    }

    fun trackerName(ctx: Context, type: TrackerType): String = when (type) {
        TrackerType.SMOKING -> ctx.getString(R.string.smoking)
        TrackerType.PORNOGRAPHY -> ctx.getString(R.string.pornography)
        TrackerType.ALCOHOL -> ctx.getString(R.string.alcohol)
        TrackerType.SOCIAL_MEDIA -> ctx.getString(R.string.excessive_social_media)
        TrackerType.SPENDING -> ctx.getString(R.string.unnecessary_spending)
        TrackerType.CUSTOM -> ctx.getString(R.string.custom_habit)
    }

    /** Tracker types whose daily confirmation is also a default scoring habit. */
    fun habitKey(type: TrackerType): String? = when (type) {
        TrackerType.SMOKING -> "smoking"
        TrackerType.PORNOGRAPHY -> "pornography"
        else -> null
    }
}

suspend fun InfinityRepository.addDefaultHabit(default: DefaultHabit, today: LocalDate): Long = createHabit(
    Habit(
        name = default.name, description = default.description, icon = default.icon, colour = default.colour,
        category = default.category, startDate = today, unit = default.unit, isPrivate = default.isPrivate, systemKey = default.key,
    ),
    HabitRuleVersion(0, today, default.type, default.target, default.weight, default.scheduledDays, default.recoveryDays),
)

/** Activates a tracker, creating or reviving its scoring habit where there is one. */
suspend fun InfinityRepository.activateTracker(ctx: Context, type: TrackerType, name: String = Seed.trackerName(ctx, type)): Long {
    val existing = dao.trackersNow().firstOrNull { it.type == type && type != TrackerType.CUSTOM }
    if (existing != null) {
        dao.updateTracker(existing.copy(active = true))
        existing.linkedHabitId?.let { restoreHabit(it) }
        return existing.id
    }
    val profile = dao.profileNow() ?: UserProfile()
    val habitId = Seed.habitKey(type)?.let { key ->
        dao.habitsNow().firstOrNull { it.systemKey == key }?.id
            ?: addDefaultHabit(Seed.habits(ctx, profile).first { it.key == key }, LocalDate.now())
    }
    return dao.insertTracker(RecoveryTracker(type = type, name = name, startedAt = Instant.now(), linkedHabitId = habitId))
}

/** Pausing keeps all history. The linked habit is archived, so it stops counting towards the score. */
suspend fun InfinityRepository.pauseTracker(tracker: RecoveryTracker) {
    dao.updateTracker(tracker.copy(active = false))
    tracker.linkedHabitId?.let { archiveHabit(it) }
}

/** Personal setup values read from a JSON file the user picks. Unknown or invalid entries are ignored. */
data class SetupPreset(val profile: UserProfile, val trackers: Set<TrackerType>, val cigarettesPerDay: String?)

object PresetImporter {
    fun parse(text: String, base: UserProfile): SetupPreset {
        val json = JSONObject(text)
        fun str(key: String) = if (json.isNull(key)) null else json.optString(key).trim().takeIf { it.isNotEmpty() }
        fun num(key: String) = str(key)?.toDoubleOrNull()?.takeIf { it > 0 }
        fun money(key: String) = str(key)?.let(Money::parse)
        fun time(key: String): Int? = str(key)?.let {
            val m = Regex("""(\d{1,2}):(\d{2})""").matchEntire(it) ?: return@let null
            val (h, min) = m.destructured
            if (h.toInt() < 24 && min.toInt() < 60) h.toInt() * 60 + min.toInt() else null
        }
        fun list(key: String) = json.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.optString(it).uppercase() } }.orEmpty()
        val days = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")
        val gymDays = list("gymDays").map { days.indexOf(it.take(3)) }.filter { it >= 0 }.fold(0) { mask, i -> mask or (1 shl i) }
        return SetupPreset(
            profile = base.copy(
                name = str("name") ?: base.name,
                age = num("age")?.toInt() ?: base.age,
                heightCm = num("heightCm") ?: base.heightCm,
                weightKg = num("weightKg") ?: base.weightKg,
                targetWeightKg = num("targetWeightKg") ?: base.targetWeightKg,
                currency = str("currency")?.uppercase()?.take(4) ?: base.currency,
                wakeMinute = time("wakeTime") ?: base.wakeMinute,
                bedMinute = time("bedtime") ?: base.bedMinute,
                sleepTargetHours = num("sleepTargetHours")?.takeIf { it <= 14 } ?: base.sleepTargetHours,
                workingHours = num("workingHours") ?: base.workingHours,
                gymMinute = time("gymTime") ?: base.gymMinute,
                gymDays = if (gymDays != 0) gymDays else base.gymDays,
                personalGoals = str("goals") ?: base.personalGoals,
                monthlyIncomeMinor = money("monthlyIncome") ?: base.monthlyIncomeMinor,
                monthlySavingsMinor = money("monthlySavingsTarget") ?: base.monthlySavingsMinor,
                monthlyLimitMinor = money("monthlySpendingLimit") ?: base.monthlyLimitMinor,
                longTermSavingsMinor = money("longTermSavingsTarget") ?: base.longTermSavingsMinor,
            ),
            trackers = list("recoveryTrackers").mapNotNull { n -> TrackerType.entries.firstOrNull { it.name == n } }.toSet(),
            cigarettesPerDay = num("cigarettesPerDay")?.let { str("cigarettesPerDay") },
        )
    }
}
