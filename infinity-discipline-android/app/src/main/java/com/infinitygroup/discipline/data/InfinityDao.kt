package com.infinitygroup.discipline.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface InfinityDao {
    // Profile
    @Query("SELECT * FROM user_profile WHERE id = 1") fun profile(): Flow<UserProfile?>
    @Query("SELECT * FROM user_profile WHERE id = 1") suspend fun profileNow(): UserProfile?
    @Upsert suspend fun saveProfile(profile: UserProfile)

    // Habits
    @Query("SELECT * FROM habits ORDER BY sortOrder, id") fun habits(): Flow<List<Habit>>
    @Query("SELECT * FROM habits ORDER BY sortOrder, id") suspend fun habitsNow(): List<Habit>
    @Query("SELECT * FROM habits WHERE id = :id") suspend fun habit(id: Long): Habit?
    @Insert suspend fun insertHabit(habit: Habit): Long
    @Update suspend fun updateHabit(habit: Habit)
    @Query("DELETE FROM habits WHERE id = :id") suspend fun deleteHabit(id: Long)
    @Query("UPDATE habits SET sortOrder = :order WHERE id = :id") suspend fun setOrder(id: Long, order: Int)
    @Query("SELECT COALESCE(MAX(sortOrder), 0) + 1 FROM habits") suspend fun nextOrder(): Int

    @Query("SELECT * FROM habit_rule_history ORDER BY effectiveFrom") fun rules(): Flow<List<HabitRuleVersion>>
    @Query("SELECT * FROM habit_rule_history ORDER BY effectiveFrom") suspend fun rulesNow(): List<HabitRuleVersion>
    @Upsert suspend fun saveRule(rule: HabitRuleVersion)

    @Query("SELECT * FROM habit_logs WHERE date BETWEEN :from AND :to") fun logs(from: LocalDate, to: LocalDate): Flow<List<HabitLog>>
    @Query("SELECT * FROM habit_logs WHERE date BETWEEN :from AND :to") suspend fun logsNow(from: LocalDate, to: LocalDate): List<HabitLog>
    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND date = :date") suspend fun log(habitId: Long, date: LocalDate): HabitLog?
    @Upsert suspend fun saveLog(log: HabitLog)
    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND date = :date") suspend fun deleteLog(habitId: Long, date: LocalDate)

    // Scores
    @Query("SELECT * FROM daily_scores ORDER BY date") fun scores(): Flow<List<DailyScore>>
    @Query("SELECT * FROM daily_scores ORDER BY date") suspend fun scoresNow(): List<DailyScore>
    @Upsert suspend fun saveScores(scores: List<DailyScore>)

    // Recovery
    @Query("SELECT * FROM recovery_trackers ORDER BY id") fun trackers(): Flow<List<RecoveryTracker>>
    @Query("SELECT * FROM recovery_trackers ORDER BY id") suspend fun trackersNow(): List<RecoveryTracker>
    @Query("SELECT * FROM recovery_trackers WHERE linkedHabitId = :habitId LIMIT 1") suspend fun trackerForHabit(habitId: Long): RecoveryTracker?
    @Insert suspend fun insertTracker(tracker: RecoveryTracker): Long
    @Update suspend fun updateTracker(tracker: RecoveryTracker)
    @Query("DELETE FROM recovery_trackers WHERE id = :id") suspend fun deleteTracker(id: Long)
    @Query("SELECT * FROM recovery_events ORDER BY occurredAt DESC") fun events(): Flow<List<RecoveryEvent>>
    @Query("SELECT * FROM recovery_events ORDER BY occurredAt DESC") suspend fun eventsNow(): List<RecoveryEvent>
    @Insert suspend fun insertEvent(event: RecoveryEvent): Long
    @Query("DELETE FROM recovery_events WHERE id = :id") suspend fun deleteEvent(id: Long)
    @Query("SELECT * FROM recovery_confirmed_days ORDER BY date") fun confirmedDays(): Flow<List<ConfirmedDay>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun confirmDay(day: ConfirmedDay)
    @Query("DELETE FROM recovery_confirmed_days WHERE trackerId = :trackerId AND date = :date") suspend fun unconfirmDay(trackerId: Long, date: LocalDate)

    // Urges
    @Query("SELECT * FROM urge_sessions ORDER BY startedAt DESC") fun urges(): Flow<List<UrgeSession>>
    @Query("SELECT * FROM urge_sessions WHERE id = :id") suspend fun urge(id: Long): UrgeSession?
    @Query("SELECT * FROM urge_sessions WHERE outcome = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1") fun openUrge(): Flow<UrgeSession?>
    @Query("SELECT * FROM urge_sessions WHERE outcome = 'IN_PROGRESS' ORDER BY startedAt DESC LIMIT 1") suspend fun urgeInProgress(): UrgeSession?
    @Insert suspend fun insertUrge(session: UrgeSession): Long
    @Update suspend fun updateUrge(session: UrgeSession)
    @Query("DELETE FROM urge_sessions WHERE id = :id") suspend fun deleteUrge(id: Long)

    // Tasks
    @Query("SELECT * FROM tasks WHERE date = :date ORDER BY position, id") fun tasks(date: LocalDate): Flow<List<Task>>
    @Query("SELECT COUNT(*) FROM tasks WHERE date = :date") suspend fun taskCount(date: LocalDate): Int
    @Insert suspend fun insertTask(task: Task): Long
    @Update suspend fun updateTask(task: Task)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun deleteTask(id: Long)

    // Goals
    @Query("SELECT * FROM goals ORDER BY completedAt IS NOT NULL, id") fun goals(): Flow<List<Goal>>
    @Query("SELECT * FROM goals") suspend fun goalsNow(): List<Goal>
    @Query("SELECT * FROM goals WHERE id = :id") suspend fun goal(id: Long): Goal?
    @Insert suspend fun insertGoal(goal: Goal): Long
    @Update suspend fun updateGoal(goal: Goal)
    @Query("DELETE FROM goals WHERE id = :id") suspend fun deleteGoal(id: Long)
    @Query("UPDATE goals SET completedAt = :at WHERE id = :id AND completedAt IS NULL") suspend fun completeGoal(id: Long, at: Instant)
    @Query("SELECT * FROM milestones ORDER BY value") fun milestones(): Flow<List<Milestone>>
    @Insert suspend fun insertMilestones(items: List<Milestone>)
    @Query("DELETE FROM milestones WHERE goalId = :goalId") suspend fun clearMilestones(goalId: Long)

    // Achievements and notifications
    @Query("SELECT * FROM achievements ORDER BY days") fun achievements(): Flow<List<Achievement>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addAchievements(items: List<Achievement>)
    @Query("SELECT * FROM notification_preferences") fun notificationPreferences(): Flow<List<NotificationPreference>>
    @Query("SELECT * FROM notification_preferences") suspend fun notificationPreferencesNow(): List<NotificationPreference>
    @Upsert suspend fun saveNotificationPreferences(items: List<NotificationPreference>)
}
