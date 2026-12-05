package com.infinitydesigners.mode.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ModeDao {
    // Settings
    @Query("SELECT * FROM settings") fun settingsFlow(): Flow<List<SettingEntity>>
    @Query("SELECT * FROM settings") suspend fun settings(): List<SettingEntity>
    @Upsert suspend fun putSetting(s: SettingEntity)
    @Upsert suspend fun putSettings(s: List<SettingEntity>)
    @Query("DELETE FROM settings WHERE `key` = :key") suspend fun deleteSetting(key: String)

    // Assessments
    @Insert suspend fun insertAssessment(a: AssessmentEntity): Long
    @Query("SELECT * FROM assessments ORDER BY createdAt ASC") fun assessmentsFlow(): Flow<List<AssessmentEntity>>
    @Query("SELECT * FROM assessments ORDER BY createdAt ASC") suspend fun assessments(): List<AssessmentEntity>

    // Programmes
    @Insert suspend fun insertProgram(p: ProgramEntity): Long
    @Update suspend fun updateProgram(p: ProgramEntity)
    @Query("SELECT * FROM programs WHERE status = 'ACTIVE' ORDER BY id DESC LIMIT 1") fun activeProgramFlow(): Flow<ProgramEntity?>
    @Query("SELECT * FROM programs WHERE status = 'ACTIVE' ORDER BY id DESC LIMIT 1") suspend fun activeProgram(): ProgramEntity?
    @Query("SELECT * FROM programs ORDER BY id DESC") fun programsFlow(): Flow<List<ProgramEntity>>
    @Query("SELECT * FROM programs ORDER BY id DESC") suspend fun programs(): List<ProgramEntity>

    // Tasks
    @Insert suspend fun insertTask(t: TaskEntity): Long
    @Insert suspend fun insertTasks(t: List<TaskEntity>)
    @Update suspend fun updateTask(t: TaskEntity)
    @Delete suspend fun deleteTask(t: TaskEntity)
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun task(id: Long): TaskEntity?
    @Query("SELECT * FROM tasks WHERE id = :id") fun taskFlow(id: Long): Flow<TaskEntity?>
    @Query("SELECT * FROM tasks WHERE epochDay = :day ORDER BY timeMinutes, id") fun tasksForDayFlow(day: Long): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks WHERE epochDay = :day ORDER BY timeMinutes, id") suspend fun tasksForDay(day: Long): List<TaskEntity>
    @Query("SELECT * FROM tasks WHERE epochDay BETWEEN :from AND :to") fun tasksBetweenFlow(from: Long, to: Long): Flow<List<TaskEntity>>
    @Query("SELECT * FROM tasks WHERE epochDay BETWEEN :from AND :to") suspend fun tasksBetween(from: Long, to: Long): List<TaskEntity>
    @Query("DELETE FROM tasks WHERE epochDay = :day AND status = 'PENDING' AND custom = 0") suspend fun deletePendingGenerated(day: Long)
    @Query("SELECT COUNT(*) FROM tasks WHERE status = 'DONE'") fun doneCountFlow(): Flow<Int>

    // Habits
    @Insert suspend fun insertHabit(h: HabitEntity): Long
    @Update suspend fun updateHabit(h: HabitEntity)
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY id") fun habitsFlow(): Flow<List<HabitEntity>>
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY id") suspend fun habits(): List<HabitEntity>
    @Query("SELECT * FROM habits WHERE id = :id") fun habitFlow(id: Long): Flow<HabitEntity?>
    @Query("SELECT * FROM habits WHERE id = :id") suspend fun habit(id: Long): HabitEntity?
    @Query("DELETE FROM habits WHERE id = :id") suspend fun deleteHabit(id: Long)
    @Insert suspend fun insertHabitLog(l: HabitLogEntity): Long
    @Delete suspend fun deleteHabitLog(l: HabitLogEntity)
    @Query("DELETE FROM habit_logs WHERE habitId = :id") suspend fun deleteHabitLogs(id: Long)
    @Query("SELECT * FROM habit_logs WHERE epochDay >= :from ORDER BY timestamp DESC") fun habitLogsSinceFlow(from: Long): Flow<List<HabitLogEntity>>
    @Query("SELECT * FROM habit_logs WHERE epochDay >= :from ORDER BY timestamp DESC") suspend fun habitLogsSince(from: Long): List<HabitLogEntity>
    @Query("SELECT * FROM habit_logs WHERE habitId = :id ORDER BY timestamp DESC") fun logsForHabitFlow(id: Long): Flow<List<HabitLogEntity>>

    // Check-ins
    @Insert suspend fun insertCheckIn(c: CheckInEntity): Long
    @Query("SELECT * FROM checkins WHERE epochDay >= :from ORDER BY timestamp ASC") fun checkInsSinceFlow(from: Long): Flow<List<CheckInEntity>>
    @Query("SELECT * FROM checkins WHERE epochDay >= :from ORDER BY timestamp ASC") suspend fun checkInsSince(from: Long): List<CheckInEntity>
    @Query("SELECT COUNT(*) FROM checkins") fun checkInCountFlow(): Flow<Int>

    // Emotions, thoughts, journal
    @Insert suspend fun insertEmotion(e: EmotionEntryEntity): Long
    @Query("SELECT * FROM emotion_entries ORDER BY timestamp DESC") fun emotionsFlow(): Flow<List<EmotionEntryEntity>>
    @Query("SELECT * FROM emotion_entries WHERE epochDay >= :from ORDER BY timestamp DESC") suspend fun emotionsSince(from: Long): List<EmotionEntryEntity>
    @Query("DELETE FROM emotion_entries WHERE id = :id") suspend fun deleteEmotion(id: Long)
    @Insert suspend fun insertThought(t: ThoughtRecordEntity): Long
    @Query("SELECT * FROM thought_records ORDER BY timestamp DESC") fun thoughtsFlow(): Flow<List<ThoughtRecordEntity>>
    @Query("DELETE FROM thought_records WHERE id = :id") suspend fun deleteThought(id: Long)
    @Insert suspend fun insertJournal(j: JournalEntity): Long
    @Query("SELECT * FROM journal ORDER BY timestamp DESC") fun journalFlow(): Flow<List<JournalEntity>>
    @Query("DELETE FROM journal WHERE id = :id") suspend fun deleteJournal(id: Long)

    // Sessions
    @Insert suspend fun insertSession(s: SessionEntity): Long
    @Query("SELECT * FROM sessions WHERE epochDay >= :from ORDER BY timestamp ASC") fun sessionsSinceFlow(from: Long): Flow<List<SessionEntity>>
    @Query("SELECT COUNT(*) FROM sessions") fun sessionCountFlow(): Flow<Int>

    // Weekly reviews & goals
    @Insert suspend fun insertReview(r: WeeklyReviewEntity): Long
    @Query("SELECT * FROM weekly_reviews ORDER BY timestamp DESC") fun reviewsFlow(): Flow<List<WeeklyReviewEntity>>
    @Query("SELECT * FROM weekly_reviews ORDER BY timestamp DESC") suspend fun reviews(): List<WeeklyReviewEntity>
    @Query("DELETE FROM weekly_reviews WHERE id = :id") suspend fun deleteReview(id: Long)
    @Insert suspend fun insertGoal(g: GoalEntity): Long
    @Update suspend fun updateGoal(g: GoalEntity)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: Long)
    @Query("SELECT * FROM goals ORDER BY done ASC, createdAt DESC") fun goalsFlow(): Flow<List<GoalEntity>>

    // Bulk (backup / restore / delete)
    @Query("SELECT * FROM programs") suspend fun allPrograms(): List<ProgramEntity>
    @Query("SELECT * FROM tasks") suspend fun allTasks(): List<TaskEntity>
    @Query("SELECT * FROM habits") suspend fun allHabits(): List<HabitEntity>
    @Query("SELECT * FROM habit_logs") suspend fun allHabitLogs(): List<HabitLogEntity>
    @Query("SELECT * FROM checkins") suspend fun allCheckIns(): List<CheckInEntity>
    @Query("SELECT * FROM emotion_entries") suspend fun allEmotions(): List<EmotionEntryEntity>
    @Query("SELECT * FROM thought_records") suspend fun allThoughts(): List<ThoughtRecordEntity>
    @Query("SELECT * FROM journal") suspend fun allJournal(): List<JournalEntity>
    @Query("SELECT * FROM sessions") suspend fun allSessions(): List<SessionEntity>
    @Query("SELECT * FROM weekly_reviews") suspend fun allReviews(): List<WeeklyReviewEntity>
    @Query("SELECT * FROM goals") suspend fun allGoals(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreAssessments(l: List<AssessmentEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restorePrograms(l: List<ProgramEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreTasks(l: List<TaskEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreHabits(l: List<HabitEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreHabitLogs(l: List<HabitLogEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreCheckIns(l: List<CheckInEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreEmotions(l: List<EmotionEntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreThoughts(l: List<ThoughtRecordEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreJournal(l: List<JournalEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreSessions(l: List<SessionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreReviews(l: List<WeeklyReviewEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun restoreGoals(l: List<GoalEntity>)
}
