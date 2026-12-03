@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.infinitydesigners.finance.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.core.AlertLevel
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.HealthScore
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.Dashboard
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.BudgetRing
import com.infinitydesigners.finance.ui.components.Dot
import com.infinitydesigners.finance.ui.components.MiniStat
import com.infinitydesigners.finance.ui.components.ProgressLine
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.YearMonth

@Composable
fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

@Composable
fun HomeScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()

    // Quick shortcuts: most frequent (merchant, category, amount) expenses.
    val shortcuts = txns.asSequence().filter { it.type == TxnType.EXPENSE && it.occurrenceId == null && it.merchant.isNotBlank() }
        .groupBy { Triple(it.merchant, it.categoryId, it.amount) }.entries
        .sortedByDescending { it.value.size }.take(6).map { it.key }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.fmt(d.date), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            AssistChip(onClick = { nav.go("discipline") }, label = { Text("Health ${d.healthScore} · ${HealthScore.label(d.healthScore)}") })
        }

        if (d.deficitToday > 0 || d.r.monthDeficit > 0) OverspendBanner(d)

        DailyCard(d)

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Spent this month", money(d.r.monthSpent, false), Modifier.weight(1f))
            MiniStat("Budget left to spend", money(d.r.monthRemaining, false), Modifier.weight(1f),
                if (d.r.monthDeficit > 0) Brand.Red else Brand.Emerald)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Money you have (bank + cash)", money(d.liquidFunds - d.moneyMarketTotal, false), Modifier.weight(1f), Brand.Gold)
            MiniStat("Bills still to pay", money(d.outstandingCompulsory, false), Modifier.weight(1f),
                if (d.outstandingCompulsory > d.liquidFunds - d.moneyMarketTotal) Brand.Red else Color.Unspecified)
        }
        Text("Budget = your spending limit. Money you have = your real balance. Spend only up to the lower one.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard(title = "This month · ${d.date.format(Dates.MONTH)}") {
            ProgressLine(d.r.monthPct.toFloat() / (100 * Money.RATE_SCALE), Brand.level(d.monthLevel))
            Spacer(Modifier.height(10.dp))
            StatRow("Monthly budget", money(d.budget.limitAmount, false))
            StatRow("Actual total spending", money(d.r.monthSpent))
            StatRow("Normal spending (excl. emergencies)", money(d.normalSpentMonth))
            StatRow("Compulsory payments", money(d.plannedCompulsory), sub = "${money(d.paidCompulsory, false)} paid")
            StatRow("Outstanding payments", money(d.outstandingCompulsory), valueColor = if (d.overdueCount > 0) Brand.Red else Color.Unspecified)
            StatRow("Emergency expenditure", money(d.r.emergencyMonth), valueColor = Brand.Orange,
                sub = if (d.budget.emergencyReserve > 0) "Reserve left ${money(d.r.reserveRemaining, false)}" else null)
            StatRow("Projected month-end", money(d.r.projectedMonthEnd, false),
                valueColor = if (d.r.projectedMonthEnd > d.budget.limitAmount) Brand.Orange else Color.Unspecified)
        }

        SectionCard(title = "Cash & wealth") {
            StatRow("Total income this month", money(d.incomeMonth))
            StatRow("Monthly cash flow", money(d.cashFlowMonth), valueColor = if (d.cashFlowMonth >= 0) Brand.Emerald else Brand.Red)
            StatRow("Available liquid funds", money(d.liquidFunds))
            StatRow("Total investments", money(d.totalInvestments), valueColor = Brand.Blue)
            StatRow("Estimated investment returns", money(d.estimatedReturns), valueColor = Brand.Savings, sub = "Estimates only — not available cash")
            StatRow("Net worth", money(d.netWorth), bold = true, valueColor = Brand.Gold)
            TextButton(onClick = { nav.go("wealth") }) { Text("Wealth & goals") }
        }

        SpendingCalendar(d)

        SectionCard(title = "Upcoming payments", action = { TextButton(onClick = { nav.go("budget") }) { Text("Manage") } }) {
            val list = d.upcoming.sortedBy { it.occurrence.dueEpochDay }.take(5)
            if (list.isEmpty()) Text("No unpaid commitments.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            list.forEach { u ->
                StatRow(u.commitment?.name ?: "Payment", money(u.occurrence.expectedAmount),
                    sub = (if (u.overdue) "Overdue · " else "Due ") + Dates.fmtDay(u.occurrence.dueEpochDay),
                    valueColor = if (u.overdue) Brand.Red else Color.Unspecified)
            }
        }

        if (d.insights.isNotEmpty()) SectionCard(title = "Insights") {
            d.insights.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 4.dp)) }
        }

        if (shortcuts.isNotEmpty()) SectionCard(title = "Quick add") {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcuts.forEach { (merchant, _, amount) ->
                    AssistChip(onClick = {
                        nav.go("add?type=EXPENSE&amount=${Money.plain(amount)}&desc=${Uri.encode(merchant)}")
                    }, label = { Text("$merchant · ${Money.format(amount, "", false)}") })
                }
            }
        }

        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AssistChip(onClick = { nav.go("afford") }, label = { Text("Can I afford it?") })
            AssistChip(onClick = { nav.go("runway") }, label = { Text("Runway") })
            AssistChip(onClick = { nav.go("emergency") }, label = { Text("Emergencies") })
            AssistChip(onClick = { nav.go("lending") }, label = { Text("Lent") })
        }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun OverspendBanner(d: Dashboard) {
    Row(
        Modifier.fillMaxWidth().background(Brand.CriticalBg, RoundedCornerShape(16.dp)).border(1.dp, Brand.Critical.copy(alpha = 0.5f), RoundedCornerShape(16.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Warning, null, tint = Brand.Red)
        Spacer(Modifier.width(12.dp))
        Column {
            if (d.deficitToday > 0) Text("Over today's budget by ${money(d.deficitToday)}", color = Brand.Red, fontWeight = FontWeight.SemiBold)
            if (d.r.monthDeficit > 0) Text("Monthly budget exceeded by ${money(d.r.monthDeficit)}", color = Brand.Red, fontWeight = FontWeight.SemiBold)
            Text("Remaining monthly allowance: ${money(d.r.monthRemaining)}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DailyCard(d: Dashboard) {
    val color = Brand.level(d.level)
    val onHero = Brand.TextPrimary
    val muted = Brand.TextSecondary
    Column(
        Modifier.fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Brand.HeroTop, Brand.HeroBottom)), RoundedCornerShape(24.dp))
            .border(1.dp, Brand.Gold.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (d.adaptiveMode) "ADAPTIVE DAILY ALLOWANCE" else "TODAY'S SPENDING ALLOWANCE",
            style = MaterialTheme.typography.labelMedium, color = muted)
        Spacer(Modifier.height(12.dp))
        val frac = if (d.allowance <= 0) (if (d.r.todayCounted > 0) 1f else 0f) else d.r.todayCounted.toFloat() / d.allowance
        BudgetRing(frac, color, trackColor = Brand.Border) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (d.deficitToday > 0) "Over by" else "Left to spend today", style = MaterialTheme.typography.labelMedium, color = muted)
                Text(money(if (d.deficitToday > 0) d.deficitToday else d.remainingToday, false),
                    style = MaterialTheme.typography.displaySmall, color = if (d.deficitToday > 0) color else onHero, textAlign = TextAlign.Center)
                Text("of ${money(d.allowance, false)}", style = MaterialTheme.typography.bodyMedium, color = muted)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            HeroStat("Spent today", money(d.r.todayCounted, false))
            HeroStat(if (d.adaptiveMode) "Strict limit" else "Adaptive", money(if (d.adaptiveMode) d.r.strictDaily else d.r.adaptiveDaily, false))
            HeroStat("Days left", "${d.r.daysRemainingInclToday}")
        }
    }
}

@Composable
private fun HeroStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Brand.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, color = Brand.Gold)
    }
}

@Composable
private fun SpendingCalendar(d: Dashboard) {
    val ym = YearMonth.from(d.date)
    val offset = ym.atDay(1).dayOfWeek.value - 1 // Monday first
    val cells = offset + ym.lengthOfMonth()
    val dueDays = d.upcoming.map { it.occurrence.dueEpochDay }.toSet()
    SectionCard(title = "Spending calendar") {
        Row(Modifier.fillMaxWidth()) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach {
                Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(6.dp))
        for (week in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (dow in 0 until 7) {
                    val idx = week * 7 + dow
                    val day = idx - offset + 1
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
                        if (day in 1..ym.lengthOfMonth()) {
                            val lvl = d.calendar[day]
                            val bg = when {
                                lvl == null -> MaterialTheme.colorScheme.surfaceContainerHigh
                                lvl == AlertLevel.GREEN -> Brand.Emerald.copy(alpha = 0.25f)
                                else -> Brand.level(lvl).copy(alpha = 0.4f)
                            }
                            Box(Modifier.fillMaxSize().background(bg, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                Text("$day", style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (day == d.date.dayOfMonth) FontWeight.Bold else FontWeight.Normal)
                            }
                            if (ym.atDay(day).toEpochDay() in dueDays) Box(Modifier.align(Alignment.TopEnd)) { Dot(Brand.Amber, 6.dp) }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(Brand.Emerald); Text("Within", style = MaterialTheme.typography.labelSmall)
            Dot(Brand.Orange); Text("Close", style = MaterialTheme.typography.labelSmall)
            Dot(Brand.Red); Text("Over", style = MaterialTheme.typography.labelSmall)
            Dot(Brand.Amber, 6.dp); Text("Payment due", style = MaterialTheme.typography.labelSmall)
        }
    }
}

