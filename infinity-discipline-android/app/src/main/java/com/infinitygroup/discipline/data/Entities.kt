package com.infinitygroup.discipline.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter
import com.infinitygroup.discipline.core.GoalSource
import com.infinitygroup.discipline.core.HabitCategory
import com.infinitygroup.discipline.core.MeasurementType
import com.infinitygroup.discipline.core.TrackerType
import com.infinitygroup.discipline.core.Trigger
import com.infinitygroup.discipline.core.UrgeActivity
import com.infinitygroup.discipline.core.UrgeOutcome
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate

/** Dates are stored as ISO local dates, instants as epoch milliseconds, decimals as plain text. */
class Converters {
    @TypeConverter fun dateToText(value: LocalDate?): String? = value?.toString()
    @TypeConverter fun textToDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
    @TypeConverter fun instantToLong(value: Instant?): Long? = value?.toEpochMilli()
    @TypeConverter fun longToInstant(value: Long?): Instant? = value?.let(Instant::ofEpochMilli)
    @TypeConverter fun decimalToText(value: BigDecimal?): String? = value?.toPlainString()
    @TypeConverter fun textToDecimal(value: String?): BigDecimal? = value?.toBigDecimalOrNull()
}

@Entity(tableName = "user_profile")
data class UserProfile(
    @PrimaryKey val id: Int = 1,
    val name: String = "",
    val age: Int? = null,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val targetWeightKg: Double? = null,
    val currency: String = "LKR",
    val wakeMinute: Int = 6 * 60 + 30,
    val bedMinute: Int = 22 * 60 + 30,
    val sleepTargetHours: Double = 8.0,
    val workingHours: Double? = null,
    val gymMinute: Int? = null,
    val gymDays: Int = 0,
    val personalGoals: String = "",
    val monthlyIncomeMinor: Long? = null,
    val monthlySavingsMinor: Long? = null,
    val monthlyLimitMinor: Long? = null,
    val longTermSavingsMinor: Long? = null,
    val trustedName: String = "",
    val trustedPhone: String = "",
    val createdOn: LocalDate = LocalDate.now(),
)

@Entity(tableName = "habits", indices = [Index("sortOrder")])
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String = "",
    val icon: String = "check",
    val colour: Int = 0,
    val category: HabitCategory = HabitCategory.PERSONAL,
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val reminderMinute: Int? = null,
    val unit: String = "",
    /** Completed days aimed for each week. Informational; it does not change the daily score. */
    val weeklyTarget: Int? = null,
    val sortOrder: Int = 0,
    val archivedAt: Instant? = null,
    val isPrivate: Boolean = false,
    /** Stable key for habits created from the default scoring set. */
    val systemKey: String? = null,
)

/**
 * The scoring rules of a habit from [effectiveFrom] onwards: schedule, target and weight.
 * Edits add a new version, so earlier days keep the rules they were scored with.
 */
@Entity(
    tableName = "habit_rule_history",
    primaryKeys = ["habitId", "effectiveFrom"],
    foreignKeys = [ForeignKey(Habit::class, ["id"], ["habitId"], onDelete = ForeignKey.CASCADE)],
)
data class HabitRuleVersion(
    val habitId: Long,
    val effectiveFrom: LocalDate,
    val type: MeasurementType,
    val target: Double?,
    val weight: Int,
    val scheduledDays: Int,
    val recoveryDays: Int = 0,
    /** True while the habit is archived: nothing is scheduled, but the schedule is remembered. */
    val suspended: Boolean = false,
)

@Entity(
    tableName = "habit_logs",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [ForeignKey(Habit::class, ["id"], ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date")],
)
data class HabitLog(
    val habitId: Long,
    val date: LocalDate,
    val value: Double? = null,
    val confirmed: Boolean = false,
    val missed: Boolean = false,
    val excused: Boolean = false,
    val excuseReason: String = "",
    val updatedAt: Instant = Instant.now(),
)

/** Finalised scores for days that have ended. Today's provisional score is always calculated live. */
@Entity(tableName = "daily_scores")
data class DailyScore(
    @PrimaryKey val date: LocalDate,
    val score: Double?,
    val completedWeight: Double,
    val applicableWeight: Double,
    val finalisedAt: Instant,
)

@Entity(
    tableName = "recovery_trackers",
    foreignKeys = [ForeignKey(Habit::class, ["id"], ["linkedHabitId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("linkedHabitId")],
)
data class RecoveryTracker(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TrackerType,
    val name: String,
    val active: Boolean = true,
    /** Start of tracking, which for smoking is the quit date and time. */
    val startedAt: Instant,
    val baselinePerDay: BigDecimal? = null,
    val unitCostMinor: Long? = null,
    val reasons: String = "",
    val linkedHabitId: Long? = null,
)

@Entity(
    tableName = "recovery_events",
    foreignKeys = [ForeignKey(RecoveryTracker::class, ["id"], ["trackerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("trackerId", "occurredAt")],
)
data class RecoveryEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackerId: Long,
    val occurredAt: Instant,
    val localDate: LocalDate,
    val quantity: Int = 1,
    val trigger: Trigger,
    val activityBefore: String = "",
    val emotion: String = "",
    val notes: String = "",
    val nextTime: String = "",
)

/** A day the user confirmed as successful. Kept when a later setback resets the streak. */
@Entity(
    tableName = "recovery_confirmed_days",
    primaryKeys = ["trackerId", "date"],
    foreignKeys = [ForeignKey(RecoveryTracker::class, ["id"], ["trackerId"], onDelete = ForeignKey.CASCADE)],
)
data class ConfirmedDay(val trackerId: Long, val date: LocalDate)

@Entity(
    tableName = "urge_sessions",
    foreignKeys = [ForeignKey(RecoveryTracker::class, ["id"], ["trackerId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("trackerId"), Index("startedAt")],
)
data class UrgeSession(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackerId: Long?,
    val label: String,
    val startedAt: Instant,
    val initialIntensity: Int,
    val finalIntensity: Int? = null,
    val trigger: Trigger? = null,
    val activity: UrgeActivity? = null,
    /** Wall-clock end of the countdown, so it survives backgrounding and restarts. */
    val timerEndsAt: Instant? = null,
    val outcome: UrgeOutcome = UrgeOutcome.IN_PROGRESS,
)

@Entity(tableName = "tasks", indices = [Index("date")])
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val date: LocalDate,
    val position: Int,
    val completedAt: Instant? = null,
)

@Entity(tableName = "goals", indices = [Index("sourceId")])
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val category: HabitCategory,
    val source: GoalSource = GoalSource.MANUAL,
    /** Tracker or habit id when progress is calculated automatically. */
    val sourceId: Long? = null,
    /** Values are fixed-point hundredths, so money never touches floating point. */
    val startValue: Long = 0,
    val currentValue: Long = 0,
    val targetValue: Long,
    val unit: String = "",
    val deadline: LocalDate? = null,
    val motivation: String = "",
    val isPrivate: Boolean = false,
    val createdOn: LocalDate,
    val completedAt: Instant? = null,
)

@Entity(
    tableName = "milestones",
    foreignKeys = [ForeignKey(Goal::class, ["id"], ["goalId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("goalId")],
)
data class Milestone(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val value: Long,
)

/** Earned badges. Rows are only ever added, so a missed day never removes one. */
@Entity(
    tableName = "achievements",
    foreignKeys = [ForeignKey(RecoveryTracker::class, ["id"], ["trackerId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("trackerId")],
)
data class Achievement(
    /** "consistency-7" or "tracker-3-30". */
    @PrimaryKey val key: String,
    val trackerId: Long? = null,
    val days: Int,
    val earnedAt: Instant,
)

@Entity(tableName = "notification_preferences")
data class NotificationPreference(
    @PrimaryKey val key: String,
    val enabled: Boolean,
    val minuteOfDay: Int,
    val weekdays: Int,
)
