package com.infinitydesigners.finance.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class FinanceMathTest {

    private val usd = Money.parseRate("337")!!
    private val compulsory = Money.major(7_500) + Money.convert(Money.major(20), usd) +
        Money.convert(Money.major(20), usd) + Money.major(250) + Money.major(22_000)
    private val budget = Money.major(100_000)

    @Test fun usdConversion() {
        assertEquals(Money.major(6_740), Money.convert(Money.major(20), usd))
    }

    @Test fun t01_budgetMinusCompulsory() {
        assertEquals(Money.major(43_230), compulsory)
        assertEquals(Money.major(56_770), budget - compulsory)
    }

    @Test fun t02_t03_dailyLimits() {
        assertEquals(183_129L, BudgetMath.strictDailyLimit(budget, compulsory, 31))
        assertEquals(189_233L, BudgetMath.strictDailyLimit(budget, compulsory, 30))
        assertEquals(195_759L, BudgetMath.strictDailyLimit(budget, compulsory, 29))
        assertEquals(202_750L, BudgetMath.strictDailyLimit(budget, compulsory, 28))
        assertEquals(31, BudgetMath.daysInMonth(YearMonth.of(2026, 12)))
        assertEquals(28, BudgetMath.daysInMonth(YearMonth.of(2027, 2)))
        assertEquals(29, BudgetMath.daysInMonth(YearMonth.of(2028, 2)))
    }

    private fun input(
        date: LocalDate = LocalDate.of(2026, 12, 10),
        unpaid: Long = compulsory, paidToday: Long = 0, paidMonth: Long = 0,
        before: Long = 0, today: Long = 0, emBefore: Long = 0, emToday: Long = 0, reserve: Long = 0,
    ) = BudgetInput(date, budget, compulsory, unpaid, paidToday, paidMonth, reserve, before, today, emBefore, emToday)

    @Test fun t04_emergencyReducesOverallBudget() {
        val base = BudgetMath.compute(input())
        val withEmergency = BudgetMath.compute(input(today = Money.major(5_000), emToday = Money.major(5_000)))
        assertEquals(base.monthRemaining - Money.major(5_000), withEmergency.monthRemaining)
        assertEquals(Money.major(5_000), withEmergency.monthSpent)
    }

    @Test fun t04b_emergencyReserveAbsorbsFirst() {
        val reserve = Money.major(10_000)
        val r = BudgetMath.compute(input(reserve = reserve, today = Money.major(4_000), emToday = Money.major(4_000)))
        assertEquals(0L, r.todayCounted)                      // covered by reserve, not daily allowance
        assertEquals(Money.major(6_000), r.reserveRemaining)
        // Reserve reduces the normal allowance and never increases the overall budget.
        assertEquals(Money.divide(budget - compulsory - reserve, 31), r.strictDaily)
    }

    @Test fun t05_excludingEmergencyDoesNotChangeBalances() {
        val entries = listOf(
            LedgerEntry(1, TxnType.EXPENSE, 50_000, 1, isEmergency = true),
            LedgerEntry(2, TxnType.EXPENSE, 20_000, 1),
        )
        val bal = Ledger.balances(mapOf(1L to 1_000_000L), entries)
        assertEquals(930_000L, bal[1])
        assertEquals(20_000L, Ledger.spending(entries) { SpendFilter.NORMAL.accept(it) })
        assertEquals(70_000L, Ledger.spending(entries))
        assertEquals(930_000L, Ledger.balances(mapOf(1L to 1_000_000L), entries)[1])
    }

    @Test fun t06_atmWithdrawalNotExpenseUntilSpent() {
        val atm = LedgerEntry(1, TxnType.TRANSFER, 500_000, accountId = 1, toAccountId = 2)
        assertEquals(0L, Ledger.spending(listOf(atm)))
        val spend = LedgerEntry(2, TxnType.EXPENSE, 120_000, accountId = 2)
        assertEquals(120_000L, Ledger.spending(listOf(atm, spend)))
        val bal = Ledger.balances(mapOf(1L to 1_000_000L, 2L to 0L), listOf(atm, spend))
        assertEquals(500_000L, bal[1]); assertEquals(380_000L, bal[2])
    }

    @Test fun t07_internalTransferNotExpense() {
        val t = LedgerEntry(1, TxnType.TRANSFER, 300_000, 1, 3)
        assertEquals(0L, Ledger.spending(listOf(t)))
        val bal = Ledger.balances(mapOf(1L to 300_000L, 3L to 0L), listOf(t))
        assertEquals(0L, bal[1]); assertEquals(300_000L, bal[3])
    }

    @Test fun t08_fixedDepositContributionNotExpense() {
        val fd = LedgerEntry(1, TxnType.INVEST_OUT, 50_000_000, 1)
        assertEquals(0L, Ledger.spending(listOf(fd)))
        assertEquals(0L, Ledger.balances(mapOf(1L to 50_000_000L), listOf(fd))[1])
    }

    @Test fun t09_creditCardRepaymentNoDuplicate() {
        val purchase = LedgerEntry(1, TxnType.EXPENSE, 800_000, accountId = 5)        // card
        val payment = LedgerEntry(2, TxnType.TRANSFER, 800_000, accountId = 1, toAccountId = 5)
        assertEquals(800_000L, Ledger.spending(listOf(purchase, payment)))
        val bal = Ledger.balances(mapOf(1L to 1_000_000L, 5L to 0L), listOf(purchase, payment))
        assertEquals(0L, bal[5]); assertEquals(200_000L, bal[1])
    }

    @Test fun t10_payingCommitmentNotCountedTwice() {
        val before = BudgetMath.compute(input(date = LocalDate.of(2026, 12, 5)))
        val internet = Money.major(7_500)
        val after = BudgetMath.compute(
            input(date = LocalDate.of(2026, 12, 5), unpaid = compulsory - internet,
                paidToday = internet, paidMonth = internet, today = internet)
        )
        assertEquals(before.monthRemaining, after.monthRemaining)
        assertEquals(before.strictRemainingToday, after.strictRemainingToday)
        assertEquals(before.adaptiveDaily, after.adaptiveDaily)
    }

    @Test fun t11_historicalUsdUnchangedWhenRateChanges() {
        val storedLkr = Money.convert(Money.major(20), usd)  // stored on the transaction at recording time
        val newRate = Money.parseRate("300")!!
        val recomputedWithNew = Money.convert(Money.major(20), newRate)
        assertEquals(Money.major(6_740), storedLkr)
        assertTrue(recomputedWithNew != storedLkr)          // new rate only applies to new entries
    }

    @Test fun t12_fixedDepositInterest() {
        val r = InterestMath.deposit(Money.major(2_300_000), Money.parseRate("11.25")!!, LocalDate.of(2026, 11, 26), 100)
        assertEquals(7_089_041L, r.grossInterest)
        assertEquals(237_089_041L, r.maturityValue)
    }

    @Test fun t13_maturityDate() {
        assertEquals(LocalDate.of(2027, 3, 6), InterestMath.maturityDate(LocalDate.of(2026, 11, 26), 100))
        assertEquals(LocalDate.of(2028, 3, 5), InterestMath.maturityDate(LocalDate.of(2027, 11, 26), 100)) // leap year
    }

    @Test fun t14_thresholds() {
        val t = Thresholds()
        assertEquals(AlertLevel.GREEN, t.level(Money.parseRate("49.99")!!))
        assertEquals(AlertLevel.YELLOW, t.level(Money.parseRate("50")!!))
        assertEquals(AlertLevel.YELLOW, t.level(Money.parseRate("74.99")!!))
        assertEquals(AlertLevel.ORANGE, t.level(Money.parseRate("75")!!))
        assertEquals(AlertLevel.RED, t.level(Money.parseRate("90")!!))
        assertEquals(AlertLevel.CRITICAL, t.level(Money.parseRate("100")!!))
        assertEquals(AlertLevel.CRITICAL, t.level(Money.parseRate("130")!!))
    }

    @Test fun t15_editDeleteUpdatesBalances() {
        val e1 = LedgerEntry(1, TxnType.EXPENSE, 10_000, 1)
        val edited = e1.copy(amount = 25_000)
        assertEquals(75_000L, Ledger.balances(mapOf(1L to 100_000L), listOf(edited))[1])
        assertEquals(100_000L, Ledger.balances(mapOf(1L to 100_000L), emptyList())[1])
    }

    @Test fun neverNegativeAllowance() {
        val r = BudgetMath.compute(input(today = Money.major(5_000)))
        assertEquals(0L, r.strictRemainingToday)
        assertEquals(Money.major(5_000) - 183_129L, r.strictDeficitToday)
    }

    @Test fun adaptiveNoDoubleCountToday() {
        val r = BudgetMath.compute(input(date = LocalDate.of(2026, 12, 1), today = 100_000))
        assertEquals(183_129L, r.adaptiveDaily)              // fixed at start of day
        assertEquals(83_129L, r.adaptiveRemainingToday)
    }

    @Test fun refundReducesSpending() {
        val e = LedgerEntry(1, TxnType.EXPENSE, 10_000, 1)
        val r = LedgerEntry(2, TxnType.REFUND, 4_000, 1)
        assertEquals(6_000L, Ledger.spending(listOf(e, r)))
    }

    @Test fun moneyMarketDailyInterest() {
        val start = LocalDate.of(2026, 12, 1)
        val daily = InterestMath.moneyMarketDaily(
            listOf(start to Money.major(100_000)), listOf(start to Money.parseRate("7.3")!!),
            Money.major(100_000), true, start, LocalDate.of(2026, 12, 31))
        assertEquals(2000L, daily.getValue(start).toLong())   // 100,000 × 7.3% ÷ 365 = Rs. 20.00
        assertEquals(62_000L, InterestMath.sumRounded(daily.values))
    }

    @Test fun moneyMarketBelowMinimumEarnsNothing() {
        val start = LocalDate.of(2026, 12, 1)
        val daily = InterestMath.moneyMarketDaily(
            listOf(start to Money.major(90_000)), listOf(start to Money.parseRate("7.3")!!),
            Money.major(100_000), true, start, start)
        assertEquals(0L, InterestMath.sumRounded(daily.values))
    }
}
