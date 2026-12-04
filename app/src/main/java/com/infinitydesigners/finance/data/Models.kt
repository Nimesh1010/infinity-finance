package com.infinitydesigners.finance.data

import com.infinitydesigners.finance.core.AlertLevel
import com.infinitydesigners.finance.core.BudgetResult
import com.infinitydesigners.finance.core.LedgerEntry
import com.infinitydesigners.finance.core.ScoreComponent
import java.time.LocalDate

fun TxnEntity.toEntry() = LedgerEntry(
    id = id, type = type, amount = amount, accountId = accountId, toAccountId = toAccountId,
    principalPart = principalPart, epochDay = epochDay, isEmergency = isEmergency, isEssential = isEssential,
    isBusiness = isBusiness, isCompulsory = occurrenceId != null, categoryId = categoryId,
)

data class AccountView(val account: AccountEntity, val balance: Long)

data class InvestmentView(
    val inv: InvestmentEntity,
    /** Current principal / balance. Estimated future interest is never included. */
    val currentValue: Long,
    val currentRate: Long,
    val maturityDate: LocalDate?,
    val daysLeft: Long?,
    val progressPct: Float,
    val expectedGross: Long,
    val expectedNet: Long,
    val expectedMaturity: Long,
    val accruedToDate: Long,
    val mmDailyEstimate: Long,
    val mmMonthEstimate: Long,
    val mmAnnualEstimate: Long,
    val interestCredited: Long,
    val belowMinimum: Boolean,
    val flows: List<InvestmentFlowEntity>,
    val rates: List<InterestRateEntity>,
) {
    val isFd get() = inv.type == InvType.FIXED_DEPOSIT
    val isActive get() = inv.status == InvStatus.ACTIVE
}

data class UpcomingPayment(
    val occurrence: OccurrenceEntity,
    val commitment: CommitmentEntity?,
    val overdue: Boolean,
)

data class Dashboard(
    val date: LocalDate,
    val budget: MonthBudgetEntity,
    val r: BudgetResult,
    val adaptiveMode: Boolean,
    val level: AlertLevel,
    val monthLevel: AlertLevel,
    val plannedCompulsory: Long,
    val outstandingCompulsory: Long,
    val paidCompulsory: Long,
    val incomeMonth: Long,
    val expenseMonth: Long,
    val cashFlowMonth: Long,
    val liquidFunds: Long,
    val moneyMarketTotal: Long,
    val lockedInvestments: Long,
    val totalInvestments: Long,
    val estimatedReturns: Long,
    val totalAssets: Long,
    val totalLiabilities: Long,
    val accounts: List<AccountView>,
    val investments: List<InvestmentView>,
    val upcoming: List<UpcomingPayment>,
    val overdueCount: Int,
    /** day-of-month -> level for the colour-coded calendar (only past days and today). */
    val calendar: Map<Int, AlertLevel>,
    val daysWithinBudget: Int,
    val daysCounted: Int,
    val health: List<ScoreComponent>,
    val healthScore: Int,
    val insights: List<String>,
    val avgMonthlyExpense: Long,
    val normalSpentMonth: Long,
    val installments: List<InstallmentView> = emptyList(),
) {
    val netWorth get() = totalAssets - totalLiabilities
    val allowance get() = if (adaptiveMode) r.adaptiveDaily else r.strictDaily
    val remainingToday get() = if (adaptiveMode) r.adaptiveRemainingToday else r.strictRemainingToday
    val deficitToday get() = if (adaptiveMode) r.adaptiveDeficitToday else r.strictDeficitToday
}

/** A card purchase split into equal monthly installments. Stored as a commitment plus plan details. */
data class InstallmentPlan(val total: Long, val months: Int)

data class InstallmentView(
    val commitment: CommitmentEntity,
    val total: Long,
    val months: Int,
    val paidCount: Int,
    val paidAmount: Long,
    val nextDue: OccurrenceEntity?,
) {
    val remaining get() = maxOf(0L, total - paidAmount)
    val finished get() = paidCount >= months
}

data class SetupInput(
    val budget: Long,
    val usdRate: Long,
    val bankOpening: Long,
    val cashOpening: Long,
    val loanOutstanding: Long,
    val fdBank: String,
    val fdPrincipal: Long,
    val fdRate: Long,
    val fdStart: LocalDate,
    val fdDays: Long,
    val fdWht: Long,
    val mmOpening: Long,
    val mmRate: Long,
    val mmMinimum: Long,
    val emergencyReserve: Long,
)
