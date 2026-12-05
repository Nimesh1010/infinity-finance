package com.infinitydesigners.mode.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "settings")
data class SettingEntity(@PrimaryKey val key: String, val value: String)

/** One completed questionnaire. kind = INITIAL or REASSESS. Scores are trait-name:0..100 pairs. */
@Entity(tableName = "assessments")
data class AssessmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val createdAt: Long,
    val kind: String,
    val answersJson: String,
    val scores: String,
    val tags: String,
)

/** A development programme. Modes = "MONK:1.0,FLOW:0.5". status = ACTIVE, PAUSED, ENDED. */
@Entity(tableName = "programs")
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val modes: String,
    val intensity: Int,
    val durationDays: Int,
    val createdAt: Long,
    val status: String,
    val accumulatedDays: Int = 0,
    val resumedEpochDay: Long,
    val customName: String = "",
)

/** A routine task for a day. status = PENDING, DONE, SKIPPED. slot = MORNING, AFTERNOON, EVENING, NIGHT. */
@Entity(tableName = "tasks", indices = [Index("epochDay")])
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val slot: String,
    val timeMinutes: Int,
    val templateId: String,
    val title: String,
    val what: String,
    val why: String,
    val how: String,
    val minutes: Int,
    val trait: String,
    val category: String,
    val tool: String,
    val status: String = "PENDING",
    val custom: Boolean = false,
    val programId: Long = 0,
    val completedAt: Long = 0,
)

/** kind = BUILD (do more) or REDUCE (do less / replace). For REDUCE, dailyTarget is the daily limit. */
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    val dailyTarget: Int,
    val weeklyTarget: Int,
    val unit: String,
    val reminderMinutes: Int = -1,
    val replacement: String = "",
    val trait: String,
    val createdAt: Long,
    val createdEpochDay: Long,
    val archived: Boolean = false,
)

/** type = DONE, SLIP, URGE, RESISTED */
@Entity(tableName = "habit_logs", indices = [Index("habitId"), Index("epochDay")])
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val epochDay: Long,
    val timestamp: Long,
    val type: String,
    val amount: Int = 1,
    val trigger: String = "",
    val note: String = "",
)

/** Ratings are 1..5. stress: 5 = very stressed. sleep = 0 when not asked. */
@Entity(tableName = "checkins", indices = [Index("epochDay")])
data class CheckInEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val epochDay: Long,
    val timestamp: Long,
    val kind: String,
    val mood: Int,
    val energy: Int,
    val sleep: Int,
    val stress: Int,
    val focus: Int,
    val motivation: Int,
    val sleepHours: Float = 0f,
    val note: String = "",
)

/** emotions = "Anxious:7;Overwhelmed:5" */
@Entity(tableName = "emotion_entries")
data class EmotionEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val epochDay: Long,
    val emotions: String,
    val primaryEmotion: String,
    val happened: String,
    val thoughts: String,
    val contributors: String,
    val needs: String,
    val action: String,
)

@Entity(tableName = "thought_records")
data class ThoughtRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val pattern: String,
    val situation: String,
    val automaticThought: String,
    val emotion: String,
    val intensityBefore: Int,
    val evidenceFor: String,
    val evidenceAgainst: String,
    val alternative: String,
    val response: String,
    val intensityAfter: Int,
)

/** kind = BRAIN_DUMP, JOURNAL */
@Entity(tableName = "journal")
data class JournalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val epochDay: Long,
    val kind: String,
    val prompt: String,
    val body: String,
)

/** Completed reset/focus sessions. tool = BREATHING, GROUNDING, PMR, MINDFUL, ATTENTION, SLEEP, SCREEN_FREE, RESTORE, FOCUS */
@Entity(tableName = "sessions", indices = [Index("epochDay")])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val epochDay: Long,
    val tool: String,
    val variant: String,
    val seconds: Int,
)

/** ratings = trait-name:1..5 pairs (self-rated during the review). */
@Entity(tableName = "weekly_reviews")
data class WeeklyReviewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val weekStartEpochDay: Long,
    val ratings: String,
    val wins: String,
    val challenges: String,
    val lessons: String,
    val nextFocus: String,
    val overall: Int,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val trait: String,
    val createdAt: Long,
    val done: Boolean = false,
    val doneAt: Long = 0,
)
