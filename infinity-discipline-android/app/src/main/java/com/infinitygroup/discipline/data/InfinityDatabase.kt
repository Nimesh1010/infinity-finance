package com.infinitygroup.discipline.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.infinitygroup.discipline.security.KeyVault
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        UserProfile::class, Habit::class, HabitRuleVersion::class, HabitLog::class, DailyScore::class,
        RecoveryTracker::class, RecoveryEvent::class, ConfirmedDay::class, UrgeSession::class, Task::class,
        Goal::class, Milestone::class, Achievement::class, NotificationPreference::class,
    ],
    version = InfinityDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class InfinityDatabase : RoomDatabase() {
    abstract fun dao(): InfinityDao

    companion object {
        const val VERSION = 1
        const val FILE = "infinity.db"

        /** Add one entry per schema change. There is deliberately no destructive fallback. */
        val MIGRATIONS: Array<Migration> = arrayOf()

        /** Parents come before children, so rows can be restored in this order. */
        val TABLES = listOf(
            "user_profile", "habits", "habit_rule_history", "habit_logs", "daily_scores",
            "recovery_trackers", "recovery_events", "recovery_confirmed_days", "urge_sessions",
            "tasks", "goals", "milestones", "achievements", "notification_preferences",
        )

        fun open(context: Context): InfinityDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(KeyVault(context).databaseKey())
            return Room.databaseBuilder(context, InfinityDatabase::class.java, FILE)
                .openHelperFactory(factory)
                .addMigrations(*MIGRATIONS)
                .build()
        }
    }
}
