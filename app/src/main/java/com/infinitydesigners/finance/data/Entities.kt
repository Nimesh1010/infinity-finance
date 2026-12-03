package com.infinitydesigners.finance.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object AccountType {
    const val BANK = "BANK"
    const val CASH = "CASH"
    const val CREDIT_CARD = "CREDIT_CARD"
    const val LOAN = "LOAN"
    const val BUSINESS = "BUSINESS"
    const val OTHER = "OTHER"
    /** Money lent to a person: owed back to you (asset, not spending, not liquid). */
    const val LENT = "LENT"
    val ALL = listOf(BANK, CASH, CREDIT_CARD, LOAN, BUSINESS, LENT, OTHER)
    fun isLiability(t: String) = t == CREDIT_CARD || t == LOAN
    fun label(t: String) = when (t) {
        BANK -> "Bank account"; CASH -> "Cash wallet"; CREDIT_CARD -> "Credit card"; LOAN -> "Loan"
        BUSINESS -> "Business account"; LENT -> "Money lent"; else -> "Other"
    }
}

/** Money market and fixed deposits are investments, not accounts, so they are never double counted. */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val currency: String = "LKR",
    /** Opening balance. Liabilities are negative (e.g. loan outstanding −1,000,000). */
    val openingBalance: Long = 0,
    val archived: Boolean = false,
    val reconciledBalance: Long? = null,
    val reconciledAt: Long? = null,
    val sortOrder: Int = 0,
)

object CategoryKind { const val EXPENSE = "EXPENSE"; const val INCOME = "INCOME"; const val EMERGENCY = "EMERGENCY" }

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    val archived: Boolean = false,
    val sortOrder: Int = 0,
    val essentialDefault: Boolean = false,
)

@Entity(
    tableName = "transactions",
    indices = [Index("epochDay"), Index("accountId"), Index("toAccountId"), Index("occurrenceId"), Index("linkedTxnId")]
)
data class TxnEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    /** Final LKR amount in minor units, frozen at recording time. */
    val amount: Long,
    val currency: String = "LKR",
    val originalAmount: Long = amount,
    /** Exchange rate used (scaled ×10000). 10000 for LKR. Never recalculated. */
    val fxRate: Long = 10_000,
    val feeAmount: Long = 0,
    /** Income: gross amount before platform / withdrawal fees (LKR minor). */
    val grossAmount: Long? = null,
    val dateTime: Long,
    val epochDay: Long,
    val accountId: Long? = null,
    val toAccountId: Long? = null,
    val principalPart: Long? = null,
    val investmentId: Long? = null,
    val categoryId: Long? = null,
    val merchant: String = "",
    val notes: String = "",
    val receiptUri: String? = null,
    val isBusiness: Boolean = false,
    val isEssential: Boolean = false,
    val isEmergency: Boolean = false,
    val emergencyType: String? = null,
    val linkedTxnId: Long? = null,
    val occurrenceId: Long? = null,
    val importRef: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

object Frequency {
    const val MONTHLY = "MONTHLY"; const val WEEKLY = "WEEKLY"; const val QUARTERLY = "QUARTERLY"
    const val ANNUALLY = "ANNUALLY"; const val CUSTOM = "CUSTOM"
    val ALL = listOf(MONTHLY, WEEKLY, QUARTERLY, ANNUALLY, CUSTOM)
}

@Entity(tableName = "commitments")
data class CommitmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val currency: String = "LKR",
    /** Amount in the original currency, minor units. */
    val amount: Long,
    val dueDay: Int = 1,
    val frequency: String = Frequency.MONTHLY,
    val customDays: Int = 30,
    /** First due date (epoch day); anchors weekly / quarterly / annual / custom schedules. */
    val startEpochDay: Long,
    val categoryId: Long? = null,
    val accountId: Long? = null,
    val loanAccountId: Long? = null,
    val active: Boolean = true,
    val automatic: Boolean = false,
    val reminderEnabled: Boolean = true,
    val reminderDays: String = "7,3,1",
)

object OccStatus { const val UNPAID = "UNPAID"; const val PAID = "PAID"; const val SKIPPED = "SKIPPED" }

@Entity(
    tableName = "commitment_occurrences",
    indices = [Index(value = ["commitmentId", "dueEpochDay"], unique = true), Index("dueEpochDay")]
)
data class OccurrenceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val commitmentId: Long,
    val dueEpochDay: Long,
    val currency: String,
    val expectedOriginal: Long,
    val fxRate: Long,
    /** Expected LKR amount (estimate). */
    val expectedAmount: Long,
    val status: String = OccStatus.UNPAID,
    val actualAmount: Long? = null,
    val paidTxnId: Long? = null,
    val paidAt: Long? = null,
)

@Entity(tableName = "month_budgets")
data class MonthBudgetEntity(
    /** "2026-12" */
    @PrimaryKey val yearMonth: String,
    val limitAmount: Long,
    val emergencyReserve: Long = 0,
)

@Entity(tableName = "exchange_rates", indices = [Index("currency")])
data class ExchangeRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val currency: String,
    /** LKR per 1 unit, scaled ×10000. */
    val rate: Long,
    val effectiveEpochDay: Long,
    val source: String = "Manual",
    val recordedAt: Long = System.currentTimeMillis(),
)

object InvType { const val FIXED_DEPOSIT = "FIXED_DEPOSIT"; const val MONEY_MARKET = "MONEY_MARKET"; const val SAVINGS = "SAVINGS"; const val OTHER = "OTHER" }
object InvStatus { const val ACTIVE = "ACTIVE"; const val MATURED = "MATURED"; const val RENEWED = "RENEWED"; const val CLOSED = "CLOSED" }
object Payout { const val AT_MATURITY = "AT_MATURITY"; const val MONTHLY = "MONTHLY" }

@Entity(tableName = "investments")
data class InvestmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bank: String,
    val type: String,
    /** FD principal. For money market accounts the balance is derived from flows. */
    val principal: Long = 0,
    val startEpochDay: Long,
    val durationDays: Long = 0,
    /** Contracted nominal annual rate (scaled). */
    val rate: Long = 0,
    val aer: Long? = null,
    val payout: String = Payout.AT_MATURITY,
    val compounding: String = "NONE",
    val dayBasis: Int = 365,
    val whtPct: Long = 0,
    val actualMaturityAmount: Long? = null,
    val actualInterestReceived: Long? = null,
    val renewalInstruction: String = "",
    val status: String = InvStatus.ACTIVE,
    val minimumBalance: Long = 0,
    val zeroBelowMinimum: Boolean = true,
    val documentUri: String? = null,
    val notes: String = "",
)

object FlowType {
    const val DEPOSIT = "DEPOSIT"; const val WITHDRAWAL = "WITHDRAWAL"; const val INTEREST = "INTEREST"
    const val TAX = "TAX"; const val PENALTY = "PENALTY"
}

@Entity(tableName = "investment_flows", indices = [Index("investmentId")])
data class InvestmentFlowEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val investmentId: Long,
    val type: String,
    /** Always positive; sign is derived from type. */
    val amount: Long,
    val epochDay: Long,
    val note: String = "",
)

@Entity(tableName = "interest_rates", indices = [Index("investmentId")])
data class InterestRateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val investmentId: Long,
    val effectiveEpochDay: Long,
    val rate: Long,
)

@Entity(tableName = "fd_presets")
data class FdPresetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val days: Long,
    val rate: Long,
    val aer: Long? = null,
    val verifiedEpochDay: Long,
    val minDeposit: Long = 0,
    val special: Boolean = true,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val target: Long,
    val monthlySavingAssumption: Long = 0,
    val targetEpochDay: Long? = null,
    val archived: Boolean = false,
)

@Entity(tableName = "alert_log")
data class AlertLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long = System.currentTimeMillis(),
    val channel: String,
    val level: String,
    val title: String,
    val message: String,
)

@Entity(tableName = "settings")
data class SettingEntity(@PrimaryKey val key: String, val value: String)

@Entity(tableName = "waitlist")
data class WaitItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val amount: Long,
    val addedAt: Long = System.currentTimeMillis(),
    val status: String = "WAITING",
)

@Entity(tableName = "net_worth_snapshots")
data class NetWorthSnapshotEntity(
    @PrimaryKey val epochDay: Long,
    val assets: Long,
    val liabilities: Long,
)
