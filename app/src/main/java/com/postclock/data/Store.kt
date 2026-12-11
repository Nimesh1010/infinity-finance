package com.postclock.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Small key/value rows for settings and profiles (JSON produced by the engine's own codec). */
@Entity(tableName = "kv")
data class KvEntity(@PrimaryKey val name: String, val json: String)

/** One planned post. Status and time are columns so receivers can query cheaply; the rest is JSON. */
@Entity(tableName = "occurrences")
data class OccEntity(
    @PrimaryKey val id: String,
    val profileId: String,
    val publishAtMs: Long,
    val status: String,
    val json: String
)

/** What has been handed to AlarmManager, so reconciliation is idempotent across restarts. */
@Entity(tableName = "alarms")
data class AlarmEntity(
    @PrimaryKey val alarmKey: String,
    val occurrenceId: String,
    val kind: String,
    val atMs: Long,
    val version: Int,
    val minutesBefore: Int
)

@Dao
abstract class PostDao {
    @Query("SELECT * FROM kv WHERE name = :name")
    abstract suspend fun kv(name: String): KvEntity?

    @Query("SELECT * FROM kv WHERE name = :name")
    abstract fun observeKv(name: String): Flow<KvEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putKv(e: KvEntity)

    @Query("SELECT * FROM occurrences ORDER BY publishAtMs")
    abstract suspend fun allOcc(): List<OccEntity>

    @Query("SELECT * FROM occurrences ORDER BY publishAtMs")
    abstract fun observeOcc(): Flow<List<OccEntity>>

    @Query("SELECT * FROM occurrences WHERE id = :id")
    abstract suspend fun occ(id: String): OccEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putOcc(list: List<OccEntity>)

    @Query("DELETE FROM occurrences")
    abstract suspend fun clearOcc()

    @Transaction
    open suspend fun replaceOccurrences(list: List<OccEntity>) {
        clearOcc()
        putOcc(list)
    }

    @Query("SELECT * FROM alarms")
    abstract suspend fun alarms(): List<AlarmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putAlarms(list: List<AlarmEntity>)

    @Query("DELETE FROM alarms")
    abstract suspend fun clearAlarms()

    @Transaction
    open suspend fun replaceAlarms(list: List<AlarmEntity>) {
        clearAlarms()
        putAlarms(list)
    }
}

@Database(entities = [KvEntity::class, OccEntity::class, AlarmEntity::class], version = 1, exportSchema = false)
abstract class PostDb : RoomDatabase() {
    abstract fun dao(): PostDao

    companion object {
        @Volatile private var instance: PostDb? = null
        fun get(ctx: Context): PostDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(ctx.applicationContext, PostDb::class.java, "postclock.db")
                .fallbackToDestructiveMigration()
                .build().also { instance = it }
        }
    }
}
