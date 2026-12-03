package com.infinitydesigners.finance.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FinanceDao {
    // ---- Accounts
    @Query("SELECT * FROM accounts ORDER BY archived, sortOrder, id") fun accountsFlow(): Flow<List<AccountEntity>>
    @Query("SELECT * FROM accounts ORDER BY archived, sortOrder, id") suspend fun accounts(): List<AccountEntity>
    @Upsert suspend fun upsertAccount(a: AccountEntity): Long

    // ---- Categories
    @Query("SELECT * FROM categories ORDER BY kind, sortOrder, name") fun categoriesFlow(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY kind, sortOrder, name") suspend fun categories(): List<CategoryEntity>
    @Upsert suspend fun upsertCategory(c: CategoryEntity): Long
    @Insert suspend fun insertCategories(c: List<CategoryEntity>)

    // ---- Transactions
    @Query("SELECT * FROM transactions ORDER BY dateTime DESC, id DESC") fun txnsFlow(): Flow<List<TxnEntity>>
    @Query("SELECT * FROM transactions") suspend fun allTxns(): List<TxnEntity>
    @Query("SELECT * FROM transactions WHERE epochDay BETWEEN :from AND :to ORDER BY dateTime DESC, id DESC")
    suspend fun txnsBetween(from: Long, to: Long): List<TxnEntity>
    @Query("SELECT * FROM transactions WHERE id = :id") suspend fun txn(id: Long): TxnEntity?
    @Insert suspend fun insertTxn(t: TxnEntity): Long
    @Update suspend fun updateTxn(t: TxnEntity)
    @Query("DELETE FROM transactions WHERE id = :id") suspend fun deleteTxn(id: Long)
    @Query("SELECT COUNT(*) FROM transactions WHERE epochDay = :day AND amount = :amount AND (accountId = :accountId OR :accountId IS NULL)")
    suspend fun countSimilar(day: Long, amount: Long, accountId: Long?): Int
    @Query("SELECT COUNT(*) FROM transactions WHERE importRef = :ref") suspend fun countImportRef(ref: String): Int

    // ---- Commitments
    @Query("SELECT * FROM commitments ORDER BY active DESC, name") fun commitmentsFlow(): Flow<List<CommitmentEntity>>
    @Query("SELECT * FROM commitments") suspend fun commitments(): List<CommitmentEntity>
    @Query("SELECT * FROM commitments WHERE id = :id") suspend fun commitment(id: Long): CommitmentEntity?
    @Upsert suspend fun upsertCommitment(c: CommitmentEntity): Long
    @Query("DELETE FROM commitments WHERE id = :id") suspend fun deleteCommitment(id: Long)

    @Query("SELECT * FROM commitment_occurrences ORDER BY dueEpochDay") fun occurrencesFlow(): Flow<List<OccurrenceEntity>>
    @Query("SELECT * FROM commitment_occurrences WHERE dueEpochDay BETWEEN :from AND :to ORDER BY dueEpochDay")
    suspend fun occurrencesBetween(from: Long, to: Long): List<OccurrenceEntity>
    @Query("SELECT * FROM commitment_occurrences WHERE id = :id") suspend fun occurrence(id: Long): OccurrenceEntity?
    @Query("SELECT * FROM commitment_occurrences WHERE paidTxnId = :txnId") suspend fun occurrenceByTxn(txnId: Long): OccurrenceEntity?
    @Query("SELECT * FROM commitment_occurrences WHERE commitmentId = :cid ORDER BY dueEpochDay DESC")
    suspend fun occurrencesFor(cid: Long): List<OccurrenceEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertOccurrence(o: OccurrenceEntity): Long
    @Update suspend fun updateOccurrence(o: OccurrenceEntity)
    @Query("DELETE FROM commitment_occurrences WHERE commitmentId = :cid AND status = 'UNPAID' AND dueEpochDay >= :fromDay")
    suspend fun deleteFutureUnpaid(cid: Long, fromDay: Long)

    // ---- Budgets
    @Query("SELECT * FROM month_budgets WHERE yearMonth = :ym") suspend fun monthBudget(ym: String): MonthBudgetEntity?
    @Query("SELECT * FROM month_budgets ORDER BY yearMonth DESC") fun monthBudgetsFlow(): Flow<List<MonthBudgetEntity>>
    @Query("SELECT * FROM month_budgets") suspend fun monthBudgets(): List<MonthBudgetEntity>
    @Upsert suspend fun upsertMonthBudget(b: MonthBudgetEntity)

    // ---- Exchange rates
    @Query("SELECT * FROM exchange_rates ORDER BY effectiveEpochDay DESC, id DESC") fun ratesFlow(): Flow<List<ExchangeRateEntity>>
    @Query("SELECT * FROM exchange_rates WHERE currency = :c ORDER BY effectiveEpochDay DESC, id DESC LIMIT 1")
    suspend fun latestRate(c: String): ExchangeRateEntity?
    @Insert suspend fun insertRate(r: ExchangeRateEntity): Long

    // ---- Investments
    @Query("SELECT * FROM investments ORDER BY status, startEpochDay") fun investmentsFlow(): Flow<List<InvestmentEntity>>
    @Query("SELECT * FROM investments") suspend fun investments(): List<InvestmentEntity>
    @Query("SELECT * FROM investments WHERE id = :id") suspend fun investment(id: Long): InvestmentEntity?
    @Upsert suspend fun upsertInvestment(i: InvestmentEntity): Long
    @Query("DELETE FROM investments WHERE id = :id") suspend fun deleteInvestment(id: Long)

    @Query("SELECT * FROM investment_flows ORDER BY epochDay, id") fun flowsFlow(): Flow<List<InvestmentFlowEntity>>
    @Query("SELECT * FROM investment_flows ORDER BY epochDay, id") suspend fun flows(): List<InvestmentFlowEntity>
    @Insert suspend fun insertFlow(f: InvestmentFlowEntity): Long
    @Query("DELETE FROM investment_flows WHERE id = :id") suspend fun deleteFlow(id: Long)
    @Query("DELETE FROM investment_flows WHERE investmentId = :invId") suspend fun deleteFlowsFor(invId: Long)

    @Query("SELECT * FROM interest_rates ORDER BY effectiveEpochDay") fun interestRatesFlow(): Flow<List<InterestRateEntity>>
    @Query("SELECT * FROM interest_rates ORDER BY effectiveEpochDay") suspend fun interestRates(): List<InterestRateEntity>
    @Insert suspend fun insertInterestRate(r: InterestRateEntity): Long

    @Query("SELECT * FROM fd_presets ORDER BY special DESC, days") fun presetsFlow(): Flow<List<FdPresetEntity>>
    @Upsert suspend fun upsertPreset(p: FdPresetEntity): Long

    // ---- Goals
    @Query("SELECT * FROM goals WHERE archived = 0 ORDER BY target") fun goalsFlow(): Flow<List<GoalEntity>>
    @Upsert suspend fun upsertGoal(g: GoalEntity): Long
    @Delete suspend fun deleteGoal(g: GoalEntity)

    // ---- Alerts
    @Query("SELECT * FROM alert_log ORDER BY time DESC LIMIT 300") fun alertsFlow(): Flow<List<AlertLogEntity>>
    @Insert suspend fun insertAlert(a: AlertLogEntity): Long
    @Query("DELETE FROM alert_log") suspend fun clearAlerts()

    // ---- Settings
    @Query("SELECT * FROM settings") fun settingsFlow(): Flow<List<SettingEntity>>
    @Query("SELECT * FROM settings") suspend fun settings(): List<SettingEntity>
    @Query("SELECT value FROM settings WHERE `key` = :k") suspend fun setting(k: String): String?
    @Upsert suspend fun putSetting(s: SettingEntity)

    // ---- Waitlist
    @Query("SELECT * FROM waitlist ORDER BY addedAt DESC") fun waitlistFlow(): Flow<List<WaitItemEntity>>
    @Upsert suspend fun upsertWait(w: WaitItemEntity): Long
    @Delete suspend fun deleteWait(w: WaitItemEntity)

    // ---- Net worth
    @Query("SELECT * FROM net_worth_snapshots ORDER BY epochDay") fun snapshotsFlow(): Flow<List<NetWorthSnapshotEntity>>
    @Upsert suspend fun upsertSnapshot(s: NetWorthSnapshotEntity)
    @Query("SELECT * FROM net_worth_snapshots WHERE epochDay <= :day ORDER BY epochDay DESC LIMIT 1")
    suspend fun snapshotsFlowOnce(day: Long): NetWorthSnapshotEntity?
}
