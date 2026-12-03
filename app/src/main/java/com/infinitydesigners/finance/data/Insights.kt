package com.infinitydesigners.finance.data

import com.infinitydesigners.finance.core.Ledger
import com.infinitydesigners.finance.core.LedgerEntry
import com.infinitydesigners.finance.core.Money
import java.time.LocalDate
import java.time.YearMonth

/** Offline, rule-based insights. Each rule only fires when recorded data supports it. */
object Insights {
    fun generate(d: Dashboard, entries: List<LedgerEntry>, cats: Map<Long, CategoryEntity>, today: LocalDate): List<String> {
        val out = mutableListOf<String>()
        val ym = YearMonth.from(today)
        val dom = today.dayOfMonth
        val thisFrom = ym.atDay(1).toEpochDay(); val thisTo = today.toEpochDay()
        val prev = ym.minusMonths(1)
        val prevFrom = prev.atDay(1).toEpochDay(); val prevTo = prev.atDay(minOf(dom, prev.lengthOfMonth())).toEpochDay()
        val thisMonth = entries.filter { it.epochDay in thisFrom..thisTo }
        val prevPeriod = entries.filter { it.epochDay in prevFrom..prevTo }

        // Category changes vs the same period last month.
        val byCatNow = thisMonth.groupBy { it.categoryId }.mapValues { Ledger.spending(it.value) }
        val byCatPrev = prevPeriod.groupBy { it.categoryId }.mapValues { Ledger.spending(it.value) }
        byCatNow.entries.filter { it.key != null && it.value > 0 }
            .mapNotNull { (key, now) ->
                val cid = key ?: return@mapNotNull null
                val before = byCatPrev[key] ?: 0L
                if (before >= Money.major(1_000) && now > before) Triple(cid, now, before) else null
            }
            .sortedByDescending { (it.second - it.third) }
            .take(2)
            .forEach { (cid, now, before) ->
                val pct = Money.ratioPct(now - before, before) / Money.RATE_SCALE
                if (pct >= 10) out += "Your ${cats[cid]?.name?.lowercase() ?: "category"} expenses increased by $pct% compared with the same period last month."
            }

        val committedPct = Money.ratioPct(d.r.monthSpent, d.budget.limitAmount) / Money.RATE_SCALE
        if (d.r.monthSpent > 0 && committedPct >= 50)
            out += "You have spent $committedPct% of your monthly budget with ${d.r.daysRemainingInclToday} days remaining."

        val subsCat = cats.values.firstOrNull { it.name == "Software subscriptions" }?.id
        if (subsCat != null) {
            val subs = d.upcoming.filter { it.commitment?.categoryId == subsCat }.sumOf { it.occurrence.expectedAmount } +
                Ledger.spending(thisMonth) { it.categoryId == subsCat }
            if (subs > 0) {
                val pct = Money.pctString(Money.ratioPct(subs, d.budget.limitAmount))
                out += "Your software subscriptions represent $pct of your monthly spending limit."
            }
        }

        if (d.adaptiveMode || d.r.adaptiveDaily < d.r.strictDaily) {
            if (d.r.adaptiveDaily < d.r.strictDaily && dom > 1)
                out += "Your adaptive daily allowance has decreased to ${Money.format(d.r.adaptiveDaily)} due to previous overspending."
            else if (d.r.adaptiveDaily > d.r.strictDaily && dom > 1)
                out += "Unused allowance from earlier days raised your adaptive allowance to ${Money.format(d.r.adaptiveDaily)}."
        }

        if (dom >= 5 && d.r.projectedMonthEnd > d.budget.limitAmount)
            out += "At your current spending rate, you are projected to exceed your monthly budget by ${Money.format(d.r.projectedMonthEnd - d.budget.limitAmount, decimals = false)}."

        d.investments.filter { it.isFd && it.isActive && it.daysLeft != null && it.daysLeft <= 30 }.forEach {
            out += if (it.daysLeft == 0L) "${it.inv.name} matures today." else "${it.inv.name} matures in ${it.daysLeft} days."
        }
        d.investments.filter { !it.isFd && it.isActive && it.belowMinimum }.forEach {
            out += "${it.inv.name} is below its minimum interest-earning balance of ${Money.format(it.inv.minimumBalance, decimals = false)}."
        }
        if (d.overdueCount > 0) out += "You have ${d.overdueCount} overdue compulsory payment${if (d.overdueCount > 1) "s" else ""}."
        if (d.budget.emergencyReserve > 0 && d.r.reserveRemaining == 0L) out += "Your emergency reserve for this month is exhausted."
        return out
    }
}
