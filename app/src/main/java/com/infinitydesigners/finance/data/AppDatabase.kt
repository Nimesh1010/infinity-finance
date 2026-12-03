package com.infinitydesigners.finance.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        AccountEntity::class, CategoryEntity::class, TxnEntity::class, CommitmentEntity::class,
        OccurrenceEntity::class, MonthBudgetEntity::class, ExchangeRateEntity::class, InvestmentEntity::class,
        InvestmentFlowEntity::class, InterestRateEntity::class, FdPresetEntity::class, GoalEntity::class,
        AlertLogEntity::class, SettingEntity::class, WaitItemEntity::class, NetWorthSnapshotEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FinanceDao

    companion object {
        const val NAME = "infinity_finance.db"
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, NAME)
                .build().also { instance = it }
        }

        /** Used by backup restore: closes the open database so the file can be replaced. */
        fun closeInstance() = synchronized(this) {
            instance?.close()
            instance = null
        }
    }
}
