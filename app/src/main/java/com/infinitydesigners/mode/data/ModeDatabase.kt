package com.infinitydesigners.mode.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.infinitydesigners.mode.security.SecureStore
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        SettingEntity::class, AssessmentEntity::class, ProgramEntity::class, TaskEntity::class,
        HabitEntity::class, HabitLogEntity::class, CheckInEntity::class, EmotionEntryEntity::class,
        ThoughtRecordEntity::class, JournalEntity::class, SessionEntity::class,
        WeeklyReviewEntity::class, GoalEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class ModeDatabase : RoomDatabase() {
    abstract fun dao(): ModeDao

    companion object {
        const val NAME = "mode_secure.db"

        /**
         * The database file is encrypted with SQLCipher (AES-256). Its random passphrase is itself
         * encrypted by a key held in the Android Keystore, so the data cannot be read off the device.
         */
        fun open(context: Context, secure: SecureStore): ModeDatabase {
            System.loadLibrary("sqlcipher")
            val pass = secure.databasePassphrase()
            return Room.databaseBuilder(context, ModeDatabase::class.java, NAME)
                .openHelperFactory(SupportOpenHelperFactory(pass))
                .build()
        }

        fun inMemory(context: Context): ModeDatabase =
            Room.inMemoryDatabaseBuilder(context, ModeDatabase::class.java).build()
    }
}
