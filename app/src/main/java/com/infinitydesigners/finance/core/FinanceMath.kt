package com.infinitydesigners.finance.core

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

enum class AlertLevel { GREEN, YELLOW, ORANGE, RED, CRITICAL }

/** Thresholds as scaled percentages (50% -> 500000). */
data class Thresholds(
    val yellow: Long = 50 * Money.RATE_SCALE,
    val orange: Long = 75 * Money.RATE_SCALE,
    val red: Long = 90 * Money.RATE_SCALE,
    val critical: Long = 100 * Money.RATE_SCALE,
) {
    fun level(pctScaled: Long): AlertLevel = when {
        pctScaled >= critical -> AlertLevel.CRITICAL
        pctScaled >= red -> AlertLevel.RED
        pctScaled >= orange -> AlertLevel.ORANGE
        pctScaled >= yellow -> AlertLevel.YELLOW
        else -> AlertLevel.GREEN
    }
}

/** Inputs for one day's budget computation. All amounts LKR minor units. */
data class BudgetInput(
    val date: LocalDate,
    val monthlyBudget: Long,
    /** Sum of all compulsory obligations in the month (paid = actual, unpaid = expected). */
    val plannedCompulsory: Long,
    /** Unpaid compulsory obligations remaining right now. */
    val unpaidCompulsoryNow: Long,
    /** Compulsory payments confirmed today (actual amounts). */
    val compulsoryPaidToday: Long,
    /** Compulsory payments confirmed this month (actual amounts). */
    val compulsoryPaidMonth: Long,
    val emergencyReserve: Long,
    /** All genuine expenditure in the month before today (net of refunds, incl. compulsory + emergency). */
    val spentBeforeToday: Long,
    /** All genuine expenditure today (incl. compulsory + emergency). */
    val spentToday: Long,
    val emergencyBeforeToday: Long,
    val emergencyToday: Long,
)

data class BudgetResult(
    val daysInMonth: Int,
    val daysRemainingInclToday: Int,
    val variableBudget: Long,
    val strictDaily: Long,
    val adaptiveDaily: Long,
    /** Variable spending today that counts against the daily allowance. */
    val todayCounted: Long,
    val strictRemainingToday: Long,
    val strictDeficitToday: Long,
    val adaptiveRemainingToday: Long,
    val adaptiveDeficitToday: Long,
    val monthSpent: Long,
    val monthRemaining: Long,
    val monthDeficit: Long,
    val reserveRemaining: Long,
    val emergencyMonth: Long,
    val todayPct: Long,
    val monthPct: Long,
    val projectedMonthEnd: Long,
)

object BudgetMath {

    fun daysInMonth(ym: YearMonth): Int = ym.lengthOfMonth()

    /** Mode A: (budget − compulsory − reserve) ÷ days in month. Never negative. */
    fun strictDailyLimit(monthlyBudget: Long, compulsory: Long, days: Int, reserve: Long = 0): Long {
        val variable = monthlyBudget - compulsory - reserve
        return if (variable <= 0) 0 else Money.divide(variable, days.toLong())
    }

    fun compute(i: BudgetInput): BudgetResult {
        val ym = YearMonth.from(i.date)
        val days = ym.lengthOfMonth()
        val remainingDays = days - i.date.dayOfMonth + 1
        val variable = i.monthlyBudget - i.plannedCompulsory - i.emergencyReserve
        val strict = strictDailyLimit(i.monthlyBudget, i.plannedCompulsory, days, i.emergencyReserve)

        // Emergency reserve: emergencies draw from the reserve first.
        val reserveLeftAtStart = maxOf(0L, i.emergencyReserve - i.emergencyBeforeToday)
        val coveredToday = minOf(i.emergencyToday, reserveLeftAtStart)

        // Variable spending today = everything today except confirmed compulsory payments
        // (those are reserved separately) and emergencies covered by the reserve.
        val todayCounted = i.spentToday - i.compulsoryPaidToday - coveredToday

        // Mode B: allowance fixed at the start of today (spending before today only) so today's
        // spending is subtracted once.
        val unpaidAtStart = i.unpaidCompulsoryNow + i.compulsoryPaidToday
        val spendableAtStart = i.monthlyBudget - i.spentBeforeToday - unpaidAtStart - reserveLeftAtStart
        val adaptive = if (spendableAtStart <= 0) 0 else Money.divide(spendableAtStart, remainingDays.toLong())

        val monthSpent = i.spentBeforeToday + i.spentToday
        val emergencyMonth = i.emergencyBeforeToday + i.emergencyToday
        val reserveRemaining = maxOf(0L, i.emergencyReserve - emergencyMonth)
        val monthLeft = i.monthlyBudget - monthSpent - i.unpaidCompulsoryNow - reserveRemaining

        val strictLeft = strict - todayCounted
        val adaptiveLeft = adaptive - todayCounted

        val elapsed = i.date.dayOfMonth.toLong()
        val variableSoFar = monthSpent - i.compulsoryPaidMonth
        val projected = i.compulsoryPaidMonth + i.unpaidCompulsoryNow +
            Money.divide(variableSoFar * days, elapsed)

        return BudgetResult(
            daysInMonth = days,
            daysRemainingInclToday = remainingDays,
            variableBudget = variable,
            strictDaily = strict,
            adaptiveDaily = adaptive,
            todayCounted = todayCounted,
            strictRemainingToday = maxOf(0, strictLeft),
            strictDeficitToday = maxOf(0, -strictLeft),
            adaptiveRemainingToday = maxOf(0, adaptiveLeft),
            adaptiveDeficitToday = maxOf(0, -adaptiveLeft),
            monthSpent = monthSpent,
            monthRemaining = maxOf(0, monthLeft),
            monthDeficit = maxOf(0, -monthLeft),
            reserveRemaining = reserveRemaining,
            emergencyMonth = emergencyMonth,
            todayPct = Money.ratioPct(todayCounted, strict),
            monthPct = Money.ratioPct(monthSpent + i.unpaidCompulsoryNow, i.monthlyBudget),
            projectedMonthEnd = projected,
        )
    }
}

enum class Compounding(val perYear: Int) { NONE(0), MONTHLY(12), QUARTERLY(4), ANNUALLY(1) }

data class DepositResult(
    val maturityDate: LocalDate,
    val days: Long,
    val grossInterest: Long,
    val tax: Long,
    val netInterest: Long,
    val maturityValue: Long,
    val avgMonthly: Long,
    val annualisedPct: Long,
)

object InterestMath {

    fun maturityDate(start: LocalDate, days: Long): LocalDate = start.plusDays(days)

    fun daysForMonths(start: LocalDate, months: Long): Long =
        ChronoUnit.DAYS.between(start, start.plusMonths(months))

    /** Gross = P × rate ÷ 100 × days ÷ basis. Uses the contracted nominal rate, never AER. */
    fun simpleInterest(principal: Long, rateScaled: Long, days: Long, basis: Int = 365): Long =
        BigDecimal(principal).multiply(BigDecimal(rateScaled)).multiply(BigDecimal(days))
            .divide(BigDecimal(100L * Money.RATE_SCALE * basis), 0, RoundingMode.HALF_UP).toLong()

    fun compoundInterest(principal: Long, rateScaled: Long, days: Long, c: Compounding, basis: Int = 365): Long {
        if (c == Compounding.NONE) return simpleInterest(principal, rateScaled, days, basis)
        val mc = MathContext(20)
        val r = BigDecimal(rateScaled).divide(BigDecimal(100L * Money.RATE_SCALE), mc)
        val perPeriod = r.divide(BigDecimal(c.perYear), mc)
        val periodDays = BigDecimal(basis).divide(BigDecimal(c.perYear), mc)
        val fullPeriods = BigDecimal(days).divide(periodDays, 0, RoundingMode.FLOOR).toInt()
        val afterFull = BigDecimal(principal).multiply(BigDecimal.ONE.add(perPeriod).pow(fullPeriods, mc), mc)
        // Remaining stub days earn simple interest on the compounded balance.
        val stubDays = BigDecimal(days).subtract(periodDays.multiply(BigDecimal(fullPeriods)))
        val stub = afterFull.multiply(r).multiply(stubDays).divide(BigDecimal(basis), mc)
        return afterFull.add(stub).subtract(BigDecimal(principal)).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    fun deposit(
        principal: Long,
        rateScaled: Long,
        start: LocalDate,
        days: Long,
        whtPctScaled: Long = 0,
        compounding: Compounding = Compounding.NONE,
        interestPaidPeriodically: Boolean = false,
        basis: Int = 365,
    ): DepositResult {
        val gross = compoundInterest(principal, rateScaled, days, compounding, basis)
        val tax = Money.percentOf(gross, whtPctScaled)
        val net = gross - tax
        // Interest paid out periodically is not added to the maturity balance again.
        val maturity = if (interestPaidPeriodically) principal else principal + net
        val months = BigDecimal(days).divide(BigDecimal("30.4375"), MathContext(20))
        val avgMonthly = if (days == 0L) 0 else BigDecimal(net).divide(months, 0, RoundingMode.HALF_UP).toLong()
        val annualised = if (principal == 0L || days == 0L) 0 else
            BigDecimal(net).multiply(BigDecimal(365L * 100L * Money.RATE_SCALE))
                .divide(BigDecimal(principal).multiply(BigDecimal(days)), 0, RoundingMode.HALF_UP).toLong()
        return DepositResult(maturityDate(start, days), days, gross, tax, net, maturity, avgMonthly, annualised)
    }

    /**
     * Money market daily interest. Balance changes and rate changes apply from their effective dates.
     * Estimated interest is never compounded before it is actually credited (credited interest
     * arrives as a balance change and is included from that date).
     * @return map of date -> unrounded daily interest in minor units (BigDecimal)
     */
    fun moneyMarketDaily(
        balanceChanges: List<Pair<LocalDate, Long>>,
        rateChanges: List<Pair<LocalDate, Long>>,
        minimumBalance: Long,
        zeroBelowMinimum: Boolean,
        from: LocalDate,
        to: LocalDate,
        basis: Int = 365,
    ): Map<LocalDate, BigDecimal> {
        val out = LinkedHashMap<LocalDate, BigDecimal>()
        if (to.isBefore(from)) return out
        val changes = balanceChanges.sortedBy { it.first }
        val rates = rateChanges.sortedBy { it.first }
        var balance = changes.filter { it.first.isBefore(from) }.sumOf { it.second }
        var ci = changes.indexOfFirst { !it.first.isBefore(from) }.let { if (it < 0) changes.size else it }
        var d = from
        val denom = BigDecimal(100L * Money.RATE_SCALE * basis)
        while (!d.isAfter(to)) {
            while (ci < changes.size && changes[ci].first == d) { balance += changes[ci].second; ci++ }
            val rate = rates.lastOrNull { !it.first.isAfter(d) }?.second ?: 0L
            val eligible = if (balance < minimumBalance && zeroBelowMinimum) 0L else maxOf(0L, balance)
            out[d] = BigDecimal(eligible).multiply(BigDecimal(rate)).divide(denom, MathContext(20))
            d = d.plusDays(1)
        }
        return out
    }

    fun sumRounded(values: Collection<BigDecimal>): Long =
        values.fold(BigDecimal.ZERO) { a, b -> a.add(b) }.setScale(0, RoundingMode.HALF_UP).toLong()
}

object PlanningMath {
    /** Runway months ×10 (one decimal), e.g. 37 = 3.7 months. */
    fun runwayTenths(liquid: Long, monthlyExpense: Long): Long =
        if (monthlyExpense <= 0) 0 else BigDecimal(liquid).multiply(BigDecimal.TEN)
            .divide(BigDecimal(monthlyExpense), 0, RoundingMode.DOWN).toLong()

    fun monthsToGoal(current: Long, target: Long, monthlySaving: Long): Long? {
        if (current >= target) return 0
        if (monthlySaving <= 0) return null
        return BigDecimal(target - current).divide(BigDecimal(monthlySaving), 0, RoundingMode.CEILING).toLong()
    }

    fun requiredMonthly(current: Long, target: Long, months: Long): Long =
        if (months <= 0) maxOf(0, target - current) else maxOf(0, Money.divide(target - current, months))
}

data class ScoreComponent(val name: String, val points: Int, val max: Int, val explanation: String)

data class HealthInput(
    val monthlyBudget: Long,
    val projectedMonthEnd: Long,
    val daysWithinBudget: Int,
    val daysCounted: Int,
    val overdueCommitments: Int,
    val income3m: Long,
    val expense3m: Long,
    val liquidFunds: Long,
    val avgMonthlyExpense: Long,
)

/** Transparent, rule-based score 0–100. Every component explains itself. */
object HealthScore {
    fun compute(h: HealthInput): List<ScoreComponent> {
        val list = mutableListOf<ScoreComponent>()

        val budgetPts = when {
            h.monthlyBudget <= 0 -> 0
            h.projectedMonthEnd <= h.monthlyBudget -> 30
            else -> (30L * h.monthlyBudget / h.projectedMonthEnd).toInt()
        }
        list += ScoreComponent("Monthly budget compliance", budgetPts, 30,
            "30 points if projected month-end spending stays within the monthly budget; reduced in proportion to any projected overspend.")

        val consPts = if (h.daysCounted == 0) 15 else (15L * h.daysWithinBudget / h.daysCounted).toInt()
        list += ScoreComponent("Daily spending consistency", consPts, 15,
            "Share of days this month within the daily allowance (${h.daysWithinBudget}/${h.daysCounted}). Days with only emergency overspending are not penalised.")

        val comPts = maxOf(0, 15 - 5 * h.overdueCommitments)
        list += ScoreComponent("Compulsory commitments", comPts, 15,
            "15 points with no overdue payments; minus 5 per overdue payment (${h.overdueCommitments} overdue).")

        val savingsPts = if (h.income3m <= 0) 0 else {
            val rate = BigDecimal(h.income3m - h.expense3m).divide(BigDecimal(h.income3m), MathContext(10))
            val ratio = rate.divide(BigDecimal("0.20"), MathContext(10)).max(BigDecimal.ZERO).min(BigDecimal.ONE)
            ratio.multiply(BigDecimal(15)).setScale(0, RoundingMode.DOWN).toInt()
        }
        list += ScoreComponent("Savings progress", savingsPts, 15,
            "Full points when you save at least 20% of income over the last 3 months; 0 if there was no recorded income.")

        val runway = PlanningMath.runwayTenths(h.liquidFunds, h.avgMonthlyExpense)
        val liqPts = if (h.avgMonthlyExpense <= 0) 15 else minOf(15L, runway * 15 / 60).toInt()
        list += ScoreComponent("Emergency liquidity", liqPts, 15,
            "Full points when liquid funds (excluding locked fixed deposits) cover 6 months of average spending.")

        val cfPts = if (h.income3m - h.expense3m >= 0) 10 else 0
        list += ScoreComponent("Cash flow", cfPts, 10,
            "10 points when income exceeded expenses over the last 3 months.")
        return list
    }

    fun total(c: List<ScoreComponent>): Int = c.sumOf { it.points }

    fun label(score: Int): String = when {
        score >= 80 -> "Excellent"
        score >= 65 -> "Good"
        score >= 50 -> "Fair"
        else -> "Needs attention"
    }
}
