@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.infinitydesigners.finance.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.backup.BackupManager
import com.infinitydesigners.finance.core.BudgetMath
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.HealthScore
import com.infinitydesigners.finance.core.Ledger
import com.infinitydesigners.finance.core.LedgerEntry
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.SpendFilter
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.data.OccStatus
import com.infinitydesigners.finance.data.OccurrenceEntity
import com.infinitydesigners.finance.data.MonthBudgetEntity
import com.infinitydesigners.finance.data.TxnEntity
import com.infinitydesigners.finance.data.toEntry
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.BarChart
import com.infinitydesigners.finance.ui.components.ChartPalette
import com.infinitydesigners.finance.ui.components.ChipRow
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.DonutChart
import com.infinitydesigners.finance.ui.components.Legend
import com.infinitydesigners.finance.ui.components.LineChart
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.ProgressLine
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private val ranges = listOf("This month", "Last month", "3 months", "This year", "Custom")

/** Strict daily limit for any month, from that month's budget and its compulsory occurrences. */
fun strictLimitFor(ym: YearMonth, budgets: List<MonthBudgetEntity>, occs: List<OccurrenceEntity>, fallback: Long): Long {
    val b = budgets.firstOrNull { it.yearMonth == ym.toString() }
    val from = ym.atDay(1).toEpochDay(); val to = ym.atEndOfMonth().toEpochDay()
    val comp = occs.filter { it.dueEpochDay in from..to && it.status != OccStatus.SKIPPED }.sumOf { if (it.status == OccStatus.PAID) it.actualAmount ?: it.expectedAmount else it.expectedAmount }
    return BudgetMath.strictDailyLimit(b?.limitAmount ?: fallback, comp, ym.lengthOfMonth(), b?.emergencyReserve ?: 0L)
}

@Composable
fun ReportsScreen(vm: MainViewModel, nav: NavHostController) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val budgets by vm.monthBudgets.collectAsStateWithLifecycle()
    val occs by vm.occurrences.collectAsStateWithLifecycle()
    val snaps by vm.snapshots.collectAsStateWithLifecycle()
    val flows by vm.flows.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var range by remember { mutableStateOf("This month") }
    var filter by remember { mutableStateOf(SpendFilter.ALL) }
    var excludeOneOff by remember { mutableStateOf(false) }
    var oneOffMin by remember { mutableStateOf("15000") }
    val today = Dates.today()
    var customFrom by remember { mutableStateOf(today.withDayOfMonth(1)) }
    var customTo by remember { mutableStateOf(today) }
    val d = dash ?: return Loading()
    val defaultBudget = settings?.defaultBudget ?: Money.major(100_000)

    val (from, to) = when (range) {
        "Last month" -> YearMonth.from(today).minusMonths(1).let { it.atDay(1) to it.atEndOfMonth() }
        "3 months" -> today.minusMonths(3).plusDays(1) to today
        "This year" -> today.withDayOfYear(1) to today
        "Custom" -> customFrom to customTo
        else -> today.withDayOfMonth(1) to today
    }
    val days = ChronoUnit.DAYS.between(from, to) + 1
    val prevFrom = from.minusDays(days); val prevTo = from.minusDays(1)
    val oneOff = Money.parse(oneOffMin) ?: Long.MAX_VALUE
    val catMap = cats.associateBy { it.id }

    fun inRange(t: TxnEntity, a: LocalDate, b: LocalDate) = t.epochDay in a.toEpochDay()..b.toEpochDay()
    fun keep(e: LedgerEntry) = filter.accept(e) && !(excludeOneOff && e.type == TxnType.EXPENSE && e.amount >= oneOff)
    val rangeTxns = txns.filter { inRange(it, from, to) }
    val entries = rangeTxns.map { it.toEntry() }
    val shown = entries.filter(::keep)
    val total = Ledger.spending(shown)
    val official = Ledger.spending(entries)
    val prevTotal = Ledger.spending(txns.filter { inRange(it, prevFrom, prevTo) }.map { it.toEntry() }.filter(::keep))

    val daily = (0 until days).map { i -> val dd = from.plusDays(i).toEpochDay(); Ledger.spending(shown.filter { it.epochDay == dd }) }
    val weekly = daily.chunked(7).map { it.sum() }
    val months6 = (5 downTo 0).map { YearMonth.from(today).minusMonths(it.toLong()) }
    fun monthEntries(m: YearMonth) = txns.filter { inRange(it, m.atDay(1), m.atEndOfMonth()) }.map { it.toEntry() }
    val monthSpend = months6.map { Ledger.spending(monthEntries(it).filter(::keep)) }
    val monthIncome = months6.map { Ledger.income(monthEntries(it)) }
    val monthBudget = months6.map { m -> budgets.firstOrNull { it.yearMonth == m.toString() }?.limitAmount ?: defaultBudget }

    // Daily compliance (per-day limit of the matching month; compulsory payments excluded; emergencies not penalised).
    var within = 0; var exceeding = 0; var noSpend = 0; var overspend = 0L
    var highest = 0L; var highestDay: LocalDate? = null
    for (i in 0 until days) {
        val day = from.plusDays(i)
        if (day.isAfter(today)) break
        val de = entries.filter { it.epochDay == day.toEpochDay() && !it.isCompulsory }
        val all = Ledger.spending(de); val normal = Ledger.spending(de) { !it.isEmergency }
        val limit = strictLimitFor(YearMonth.from(day), budgets, occs, defaultBudget)
        if (all <= 0) noSpend++
        if (normal <= limit) within++ else { exceeding++; overspend += normal - limit }
        if (all > highest) { highest = all; highestDay = day }
    }
    val elapsed = (ChronoUnit.DAYS.between(from, minOf(to, today)) + 1).coerceAtLeast(1)

    val byCat = shown.filter { it.type == TxnType.EXPENSE || it.type == TxnType.REFUND }.groupBy { it.categoryId }
        .mapValues { Ledger.spending(it.value) }.entries.filter { it.value > 0 }.sortedByDescending { it.value }
    val topCats = byCat.take(8)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipRow(ranges, range, { it }) { range = it }
        if (range == "Custom") Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField("From", customFrom, { customFrom = it }, Modifier.weight(1f)); DateField("To", customTo, { customTo = it }, Modifier.weight(1f))
        }
        ChipRow(SpendFilter.values().toList(), filter, { it.label }) { filter = it }
        SwitchRow("Exclude one-off purchases", excludeOneOff, { excludeOneOff = it }, sub = "Single expenses of at least the amount below")
        if (excludeOneOff) MoneyField("One-off threshold (LKR)", oneOffMin, { oneOffMin = it })

        SectionCard(title = "${Dates.fmt(from)} – ${Dates.fmt(to)}") {
            StatRow("Spending (filtered)", money(total), bold = true)
            if (filter != SpendFilter.ALL || excludeOneOff) StatRow("Official total (all genuine spending)", money(official))
            val change = if (prevTotal > 0) Money.pctString(Money.ratioPct(total - prevTotal, prevTotal)) else "—"
            StatRow("Previous ${days} days", money(prevTotal), sub = "Change: $change")
            StatRow("Average daily expenditure", money(total / elapsed))
            StatRow("Highest spending day", highestDay?.let { "${Dates.fmt(it)} · ${money(highest, false)}" } ?: "—")
            StatRow("No-spend days", "$noSpend")
            StatRow("Days within budget", "$within", valueColor = Brand.Emerald)
            StatRow("Days exceeding budget", "$exceeding", valueColor = if (exceeding > 0) Brand.Red else Color.Unspecified)
            StatRow("Total daily overspending", money(overspend))
            StatRow("Estimated month-end expenditure", money(d.r.projectedMonthEnd), sub = "Variable pace + paid and remaining compulsory payments")
        }

        SectionCard(title = "Daily expenditure") {
            LineChart(daily, limit = d.r.strictDaily)
            Text("Amber line: current strict daily limit", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (weekly.size > 1) SectionCard(title = "Weekly expenditure") { BarChart(weekly) }
        SectionCard(title = "Monthly expenditure vs budget (6 months)") {
            BarChart(monthSpend, monthSpend.mapIndexed { i, v -> if (v > monthBudget[i]) Brand.Red else Brand.Emerald })
            Row(Modifier.fillMaxWidth()) { months6.forEach { Text(it.month.name.take(3), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall) } }
            months6.forEachIndexed { i, m ->
                StatRow(m.format(Dates.MONTH), "${money(monthSpend[i], false)} · ${Money.pctString(Money.ratioPct(monthSpend[i], monthBudget[i]))}",
                    sub = "Budget utilisation")
            }
        }
        SectionCard(title = "Income vs expenses (6 months)") {
            months6.forEachIndexed { i, m ->
                StatRow(m.format(Dates.MONTH), money(monthIncome[i] - monthSpend[i], false),
                    sub = "In ${money(monthIncome[i], false)} · Out ${money(monthSpend[i], false)}",
                    valueColor = if (monthIncome[i] >= monthSpend[i]) Brand.Emerald else Brand.Red)
            }
        }
        SectionCard(title = "Spending by category") {
            if (topCats.isEmpty()) Text("No spending in this period.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(verticalAlignment = Alignment.CenterVertically) {
                DonutChart(topCats.map { it.value })
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    topCats.forEachIndexed { i, e ->
                        Legend(e.key?.let { catMap[it]?.name } ?: "Other", Money.pctString(Money.ratioPct(e.value, total)), ChartPalette[i % ChartPalette.size])
                    }
                }
            }
            byCat.forEach { e -> StatRow(e.key?.let { catMap[it]?.name } ?: "Uncategorised", money(e.value)) }
        }
        SectionCard(title = "Splits") {
            Split("Essential", Ledger.spending(shown) { it.isEssential }, "Discretionary", Ledger.spending(shown) { !it.isEssential })
            Split("Normal", Ledger.spending(entries) { !it.isEmergency }, "Emergency", Ledger.spending(entries) { it.isEmergency })
            Split("Personal", Ledger.spending(shown) { !it.isBusiness }, "Business", Ledger.spending(shown) { it.isBusiness })
            Split("Variable", Ledger.spending(shown) { !it.isCompulsory }, "Fixed (compulsory)", Ledger.spending(shown) { it.isCompulsory })
        }
        SectionCard(title = "Largest purchases") {
            rangeTxns.filter { it.type == TxnType.EXPENSE }.sortedByDescending { it.amount }.take(5).forEach {
                StatRow(it.merchant.ifBlank { it.categoryId?.let { c -> catMap[c]?.name } ?: "Expense" }, money(it.amount), sub = Dates.fmtDay(it.epochDay))
            }
        }
        SectionCard(title = "Frequent merchants") {
            rangeTxns.filter { it.type == TxnType.EXPENSE && it.merchant.isNotBlank() }.groupBy { it.merchant.trim() }
                .entries.sortedByDescending { it.value.size }.take(5).forEach { (m, l) ->
                    StatRow(m, money(l.sumOf { it.amount }), sub = "${l.size} purchases")
                }
        }
        SectionCard(title = "Subscriptions") {
            val subCat = cats.firstOrNull { it.name == "Software subscriptions" }?.id
            val subs = rangeTxns.filter { it.type == TxnType.EXPENSE && it.categoryId == subCat }
            StatRow("Subscription expenditure", money(subs.sumOf { it.amount }), bold = true)
            subs.groupBy { it.merchant }.forEach { (m, l) -> StatRow(m.ifBlank { "Subscription" }, money(l.sumOf { it.amount })) }
        }
        SectionCard(title = "Investment earnings") {
            val interestIncome = rangeTxns.filter { it.type == TxnType.INCOME && it.investmentId != null }.sumOf { it.amount }
            val credited = flows.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() && it.type == "INTEREST" }.sumOf { it.amount }
            StatRow("Interest paid to accounts", money(interestIncome)); StatRow("Interest credited inside investments", money(credited))
            StatRow("Total", money(interestIncome + credited), bold = true)
        }
        if (snaps.size >= 2) SectionCard(title = "Net worth growth") {
            val s = snaps.filter { it.epochDay in from.toEpochDay()..to.toEpochDay() }.ifEmpty { snaps.takeLast(90) }
            LineChart(s.map { it.assets - it.liabilities }, color = Brand.Gold)
            if (s.size >= 2) StatRow("Change", money((s.last().assets - s.last().liabilities) - (s.first().assets - s.first().liabilities)))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                val csv = BackupManager.transactionsCsv(rangeTxns, catMap, accounts.associateBy { it.id })
                BackupManager.share(context, BackupManager.writeShareFile(context, "Infinity_Transactions_${from}_$to.csv", csv.toByteArray()), "text/csv")
            }) { Text("Export CSV") }
            OutlinedButton(onClick = {
                val f = BackupManager.pdf(context, "Infinity_Report_${from}_$to.pdf", "Financial report ${Dates.fmt(from)} – ${Dates.fmt(to)}", reportSections(
                    total, official, prevTotal, total / elapsed, within, exceeding, noSpend, overspend, byCat.map { (it.key?.let { k -> catMap[k]?.name } ?: "Other") to it.value },
                    Ledger.income(entries), Ledger.spending(entries) { it.isEmergency }, rangeTxns.filter { it.type == TxnType.INVEST_OUT }.sumOf { it.amount }, d.netWorth,
                    d.health.map { it.name to "${it.points}/${it.max}" } + listOf("Total" to "${d.healthScore}/100 (${HealthScore.label(d.healthScore)})"),
                ))
                BackupManager.share(context, f, "application/pdf")
            }) { Text("PDF report") }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AssistChip(onClick = { range = "Last month" }, label = { Text("Monthly report") })
            AssistChip(onClick = { range = "This year" }, label = { Text("Annual report") })
            AssistChip(onClick = { nav.go("discipline") }, label = { Text("Discipline") })
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun reportSections(
    total: Long, official: Long, prev: Long, avg: Long, within: Int, exceeding: Int, noSpend: Int, over: Long,
    cats: List<Pair<String, Long>>, income: Long, emergency: Long, invested: Long, netWorth: Long, health: List<Pair<String, String>>,
): List<Pair<String, List<Pair<String, String>>>> = listOf(
    "Summary" to listOf(
        "Total income" to Money.format(income), "Total expenditure (official)" to Money.format(official),
        "Filtered expenditure" to Money.format(total), "Previous period" to Money.format(prev),
        "Net cash flow" to Money.format(income - official), "Average daily spending" to Money.format(avg),
        "Emergency expenses" to Money.format(emergency), "Investment contributions" to Money.format(invested),
        "Current net worth" to Money.format(netWorth),
    ),
    "Budget compliance" to listOf("Days within budget" to "$within", "Days exceeding budget" to "$exceeding",
        "No-spend days" to "$noSpend", "Total daily overspending" to Money.format(over)),
    "Spending by category" to cats.map { it.first to Money.format(it.second) },
    "Financial health score" to health,
)

@Composable
private fun Split(a: String, av: Long, b: String, bv: Long) {
    val sum = (av + bv).coerceAtLeast(1)
    Column(Modifier.padding(vertical = 6.dp)) {
        Row { Text("$a ${money(av, false)}", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text("$b ${money(bv, false)}", style = MaterialTheme.typography.bodySmall) }
        ProgressLine(av.toFloat() / sum, Brand.Emerald)
    }
}

// ------------------------------------------------------------------ discipline

@Composable
fun DisciplineScreen(vm: MainViewModel) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val budgets by vm.monthBudgets.collectAsStateWithLifecycle()
    val occs by vm.occurrences.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()
    val s = settings ?: return Loading()
    val today = d.date
    val entries = txns.map { it.toEntry() }.filter { !it.isCompulsory }
    val byDay = entries.groupBy { it.epochDay }
    val firstDay = entries.minOfOrNull { it.epochDay } ?: today.toEpochDay()

    fun normal(day: Long) = Ledger.spending(byDay[day].orEmpty()) { !it.isEmergency }
    fun all(day: Long) = Ledger.spending(byDay[day].orEmpty())

    var budgetStreak = 0; var noSpendStreak = 0; var best = 0; var run = 0
    var day = today.minusDays(1)
    while (day.toEpochDay() >= firstDay) {
        val ok = normal(day.toEpochDay()) <= strictLimitFor(YearMonth.from(day), budgets, occs, s.defaultBudget)
        if (ok) budgetStreak++ else break
        day = day.minusDays(1)
    }
    day = today.minusDays(1)
    while (day.toEpochDay() >= firstDay && all(day.toEpochDay()) <= 0) { noSpendStreak++; day = day.minusDays(1) }
    var dd = LocalDate.ofEpochDay(firstDay)
    while (dd.isBefore(today)) {
        if (normal(dd.toEpochDay()) <= strictLimitFor(YearMonth.from(dd), budgets, occs, s.defaultBudget)) { run++; best = maxOf(best, run) } else run = 0
        dd = dd.plusDays(1)
    }
    val compliance = if (d.daysCounted == 0) 100 else d.daysWithinBudget * 100 / d.daysCounted

    // Weekly challenge: keep this week's discretionary spending below last week's minus the target %.
    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    fun disc(a: LocalDate, b: LocalDate) = Ledger.spending(entries.filter { it.epochDay in a.toEpochDay()..b.toEpochDay() }) { !it.isEssential && !it.isEmergency }
    val thisWeek = disc(weekStart, today)
    val lastWeek = disc(weekStart.minusDays(7), weekStart.minusDays(1))
    val target = lastWeek * (100 - s.discretionaryTargetPct) / 100
    val ym = YearMonth.from(today)
    val discThisMonth = disc(ym.atDay(1), today)
    val prevYm = ym.minusMonths(1)
    val discPrevSame = disc(prevYm.atDay(1), prevYm.atDay(minOf(today.dayOfMonth, prevYm.lengthOfMonth())))
    var targetText by remember { mutableStateOf(s.discretionaryTargetPct.toString()) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Financial health score") {
            Text("${d.healthScore} / 100 · ${HealthScore.label(d.healthScore)}", style = MaterialTheme.typography.headlineSmall,
                color = when { d.healthScore >= 65 -> Brand.Emerald; d.healthScore >= 50 -> Brand.Amber; else -> Brand.Red })
            Spacer(Modifier.height(8.dp))
            d.health.forEach { c ->
                StatRow(c.name, "${c.points}/${c.max}", sub = c.explanation)
                ProgressLine(c.points.toFloat() / c.max, Brand.Emerald, height = 5.dp)
                Spacer(Modifier.height(4.dp))
            }
        }
        SectionCard(title = "Streaks") {
            StatRow("Daily budget success streak", "$budgetStreak days", bold = true, sub = "Emergencies are not counted against you")
            StatRow("Best budget streak", "$best days")
            StatRow("No-spend day streak", "$noSpendStreak days")
            StatRow("Monthly budget compliance", "$compliance%", sub = "${d.daysWithinBudget} of ${d.daysCounted} days this month")
        }
        SectionCard(title = "Weekly challenge") {
            Text("Keep discretionary spending this week under ${money(target, false)} (${s.discretionaryTargetPct}% less than last week).")
            Spacer(Modifier.height(6.dp))
            ProgressLine(if (target <= 0) 0f else thisWeek.toFloat() / target, if (thisWeek <= target) Brand.Emerald else Brand.Red)
            StatRow("This week so far", money(thisWeek)); StatRow("Last week", money(lastWeek))
        }
        SectionCard(title = "Discretionary reduction target") {
            StatRow("This month so far", money(discThisMonth))
            StatRow("Same period last month", money(discPrevSame))
            val goalAmt = discPrevSame * (100 - s.discretionaryTargetPct) / 100
            StatRow("Target", money(goalAmt), valueColor = if (discThisMonth <= goalAmt) Brand.Emerald else Brand.Red)
            Row(verticalAlignment = Alignment.CenterVertically) {
                MoneyField("Reduction target", targetText, { targetText = it }, Modifier.weight(1f), "%")
                OutlinedButton(onClick = { targetText.toIntOrNull()?.let { vm.setSetting(AppSettings.K.DISC_TARGET, it.coerceIn(0, 90).toString()) } }) { Text("Set") }
            }
        }
        SectionCard(title = "Milestones") {
            val reached = goals.filter { d.netWorth >= it.target }
            if (reached.isEmpty() && best < 7) Text("Milestones appear as you build streaks and reach goals.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            reached.forEach { Text("🏆 Reached ${it.name}") }
            listOf(7, 14, 30, 60, 100).filter { best >= it }.forEach { Text("✅ $it-day budget streak") }
            if (d.healthScore >= 80) Text("⭐ Excellent financial health")
        }
    }
}
