@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.infinitydesigners.finance.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.core.AlertLevel
import com.infinitydesigners.finance.core.BudgetMath
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.CategoryKind
import com.infinitydesigners.finance.data.CommitmentEntity
import com.infinitydesigners.finance.data.Frequency
import com.infinitydesigners.finance.data.MonthBudgetEntity
import com.infinitydesigners.finance.data.OccStatus
import com.infinitydesigners.finance.data.OccurrenceEntity
import com.infinitydesigners.finance.data.WaitItemEntity
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.ChipRow
import com.infinitydesigners.finance.ui.components.ConfirmDialog
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun BudgetScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val occs by vm.occurrences.collectAsStateWithLifecycle()
    val commitments by vm.commitments.collectAsStateWithLifecycle()
    var paying by remember { mutableStateOf<OccurrenceEntity?>(null) }
    var estimating by remember { mutableStateOf<OccurrenceEntity?>(null) }
    val d = dash ?: return Loading()
    val ym = YearMonth.from(d.date)
    val cMap = commitments.associateBy { it.id }
    val monthOcc = occs.filter { it.dueEpochDay in ym.atDay(1).toEpochDay()..ym.atEndOfMonth().toEpochDay() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Monthly budget · ${ym.format(Dates.MONTH)}", action = { TextButton(onClick = { nav.go("budgetSettings") }) { Text("Edit") } }) {
            StatRow("Maximum monthly expenditure", money(d.budget.limitAmount), bold = true)
            StatRow("Compulsory payments (reserved)", money(d.plannedCompulsory))
            if (d.budget.emergencyReserve > 0) StatRow("Emergency reserve", money(d.budget.emergencyReserve))
            StatRow("Variable spending budget", money(d.r.variableBudget))
            StatRow("Days in month", "${d.r.daysInMonth}")
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            StatRow("Strict daily limit (Mode A)", money(d.r.strictDaily), bold = !d.adaptiveMode,
                sub = "(Budget − compulsory${if (d.budget.emergencyReserve > 0) " − reserve" else ""}) ÷ ${d.r.daysInMonth} days")
            StatRow("Adaptive daily allowance (Mode B)", money(d.r.adaptiveDaily), bold = d.adaptiveMode,
                sub = "Remaining spendable ÷ ${d.r.daysRemainingInclToday} remaining days")
            Spacer(Modifier.height(6.dp))
            ChipRow(listOf(false, true), d.adaptiveMode, { if (it) "Adaptive mode" else "Strict mode" }) {
                vm.setSetting(AppSettings.K.BUDGET_MODE, if (it) "ADAPTIVE" else "STRICT")
            }
        }

        SectionCard(title = "Monthly Commitments", action = { TextButton(onClick = { nav.go("commitment") }) { Text("+ Add") } }) {
            if (monthOcc.isEmpty()) Text("No commitments due this month.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            monthOcc.forEach { o ->
                val c = cMap[o.commitmentId]
                val overdue = o.status == OccStatus.UNPAID && o.dueEpochDay < d.date.toEpochDay()
                Column(Modifier.fillMaxWidth().clickable { if (c != null) nav.go("commitment?id=${c.id}") }.padding(vertical = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(c?.name ?: "Commitment", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                "Due ${Dates.fmtDay(o.dueEpochDay)}" + (if (o.currency != "LKR") " · ${o.currency} ${Money.plain(o.expectedOriginal)} @ ${Money.rateToString(o.fxRate)}" else "") +
                                    (if (c?.automatic == true) " · auto" else ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(money(if (o.status == OccStatus.PAID) o.actualAmount ?: o.expectedAmount else o.expectedAmount), fontWeight = FontWeight.Medium)
                            val (label, col) = when {
                                o.status == OccStatus.PAID -> "Paid" to Brand.Emerald
                                o.status == OccStatus.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.onSurfaceVariant
                                overdue -> "Overdue" to Brand.Red
                                else -> "Unpaid" to Brand.Amber
                            }
                            Text(label, style = MaterialTheme.typography.labelMedium, color = col)
                        }
                    }
                    if (o.status != OccStatus.PAID) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (o.status == OccStatus.UNPAID) AssistChip(onClick = { paying = o }, label = { Text("Mark paid") })
                        if (o.status == OccStatus.UNPAID) AssistChip(onClick = { estimating = o }, label = { Text("Edit estimate") })
                        AssistChip(onClick = { vm.act { skipOccurrence(o) } }, label = { Text(if (o.status == OccStatus.SKIPPED) "Unskip" else "Skip this month") })
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            Spacer(Modifier.height(6.dp))
            StatRow("Total compulsory", money(d.plannedCompulsory), bold = true)
            StatRow("Paid", money(d.paidCompulsory)); StatRow("Outstanding", money(d.outstandingCompulsory))
        }

        SectionCard(title = "Upcoming payment calendar (45 days)") {
            val upcoming = occs.filter { it.status == OccStatus.UNPAID && it.dueEpochDay >= d.date.toEpochDay() && it.dueEpochDay <= d.date.toEpochDay() + 45 }
            if (upcoming.isEmpty()) Text("Nothing due.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            upcoming.groupBy { it.dueEpochDay }.forEach { (day, l) ->
                Text(Dates.fmtDay(day), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
                l.forEach { o -> StatRow(cMap[o.commitmentId]?.name ?: "", money(o.expectedAmount)) }
            }
        }

        SectionCard(title = "All commitments") {
            commitments.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { nav.go("commitment?id=${c.id}") }.padding(vertical = 8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name + if (!c.active) " (inactive)" else "")
                        Text("${c.frequency.lowercase().replaceFirstChar { it.uppercase() }} · day ${c.dueDay}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(Money.formatCurrency(c.amount, c.currency, com.infinitydesigners.finance.ui.components.LocalHideMoney.current))
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OutlinedButton(onClick = { nav.go("installments") }) { Text("Installments") }
            OutlinedButton(onClick = { nav.go("afford") }) { Text("Affordability check") }
            OutlinedButton(onClick = { nav.go("emergency") }) { Text("Emergencies") }
        }
        Spacer(Modifier.height(24.dp))
    }

    paying?.let { o -> PayDialog(vm, o, cMap[o.commitmentId]) { paying = null } }
    estimating?.let { o ->
        var v by remember(o) { mutableStateOf(Money.plain(o.expectedAmount)) }
        AlertDialog(onDismissRequest = { estimating = null }, title = { Text("Estimated LKR amount") },
            text = { MoneyField("Amount", v, { v = it }) },
            confirmButton = { TextButton(onClick = { Money.parse(v)?.let { a -> vm.act("Updated") { updateOccurrenceEstimate(o, a) } }; estimating = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { estimating = null }) { Text("Cancel") } })
    }
}

@Composable
private fun PayDialog(vm: MainViewModel, o: OccurrenceEntity, c: CommitmentEntity?, onDismiss: () -> Unit) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var actual by remember { mutableStateOf(Money.plain(o.expectedAmount)) }
    var account by remember { mutableStateOf(accounts.firstOrNull { it.id == c?.accountId } ?: accounts.firstOrNull()) }
    var date by remember { mutableStateOf(Dates.today()) }
    var note by remember { mutableStateOf("") }
    var before by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm payment: ${c?.name ?: ""}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Actual amount paid (LKR)", actual, { actual = it })
                SwitchRow("Paid before I started using the app", before, { before = it },
                    sub = "Counts in this month's budget but doesn't change your account balance (already deducted)")
                if (!before) Picker("Paid from", accounts.filter { !it.archived }, account, AccountEntity::name, { account = it })
                DateField("Payment date", date, { date = it })
                TextInput("Note", note, { note = it })
                Text("One expense transaction is created and linked to this payment, so it is never counted twice.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                Money.parse(actual)?.let { a ->
                    val accId = if (before) null else account?.id
                    vm.act("Payment recorded") { payOccurrence(o, a, accId, date, note) }
                    onDismiss()
                }
            }) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun CommitmentEditScreen(vm: MainViewModel, nav: NavHostController, id: Long) {
    val commitments by vm.commitments.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val occs by vm.occurrences.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val existing = commitments.firstOrNull { it.id == id }
    if (id != 0L && existing == null) return Loading()
    val base = existing ?: CommitmentEntity(name = "", amount = 0, startEpochDay = YearMonth.now(Money.ZONE).atDay(1).toEpochDay())

    var name by remember { mutableStateOf(base.name) }
    var currency by remember { mutableStateOf(base.currency) }
    var amount by remember { mutableStateOf(if (base.amount == 0L) "" else Money.plain(base.amount)) }
    var dueDay by remember { mutableStateOf(base.dueDay.toString()) }
    var freq by remember { mutableStateOf(base.frequency) }
    var customDays by remember { mutableStateOf(base.customDays.toString()) }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(base.startEpochDay)) }
    var catId by remember { mutableStateOf(base.categoryId) }
    var accId by remember { mutableStateOf(base.accountId) }
    var loanId by remember { mutableStateOf(base.loanAccountId) }
    var active by remember { mutableStateOf(base.active) }
    var auto by remember { mutableStateOf(base.automatic) }
    var remind by remember { mutableStateOf(base.reminderEnabled) }
    var remDays by remember { mutableStateOf(base.reminderDays) }
    var confirmDelete by remember { mutableStateOf(false) }

    val expCats = cats.filter { it.kind == CategoryKind.EXPENSE && !it.archived }
    val rate = rates.firstOrNull { it.currency == currency }?.rate
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        TextInput("Payment name", name, { name = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Picker("Currency", (listOf("LKR") + rates.map { it.currency }).distinct(), currency, { it }, { currency = it }, Modifier.weight(0.6f))
            MoneyField("Amount", amount, { amount = it }, Modifier.weight(1f))
        }
        if (currency != "LKR") Text("≈ ${Money.format(Money.convert(Money.parse(amount) ?: 0L, rate ?: 0L))} at ${rate?.let { Money.rateToString(it) } ?: "—"} LKR/$currency",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Picker("Frequency", Frequency.ALL, freq, { it.lowercase().replaceFirstChar { c -> c.uppercase() } }, { freq = it })
        if (freq == Frequency.CUSTOM) TextInput("Repeat every N days", customDays, { customDays = it.filter(Char::isDigit) }, number = true)
        if (freq == Frequency.MONTHLY || freq == Frequency.QUARTERLY || freq == Frequency.ANNUALLY)
            TextInput("Due day of month (1–31)", dueDay, { dueDay = it.filter(Char::isDigit).take(2) }, number = true)
        DateField(if (freq == Frequency.WEEKLY || freq == Frequency.CUSTOM) "First due date" else "Starts from", start, { start = it })
        Picker("Category", expCats, expCats.firstOrNull { it.id == catId }, CategoryEntity::name, { catId = it.id })
        Picker("Payment account", accounts, accounts.firstOrNull { it.id == accId }, AccountEntity::name, { accId = it.id })
        val loans = accounts.filter { it.type == "LOAN" }
        if (loans.isNotEmpty()) Picker("Reduces loan balance (optional)", listOf<AccountEntity?>(null) + loans, loans.firstOrNull { it.id == loanId }, { it?.name ?: "None" }, { loanId = it?.id })
        SwitchRow("Active", active, { active = it })
        SwitchRow("Automatic payment", auto, { auto = it }, sub = "Still needs your confirmation before it counts as paid")
        SwitchRow("Reminders", remind, { remind = it })
        if (remind) TextInput("Remind days before (comma separated)", remDays, { remDays = it.filter { c -> c.isDigit() || c == ',' } })
        Button(enabled = name.isNotBlank() && Money.parse(amount) != null, modifier = Modifier.fillMaxWidth(), onClick = {
            val c = base.copy(
                name = name.trim(), currency = currency, amount = Money.parse(amount) ?: 0L,
                dueDay = (dueDay.toIntOrNull() ?: 1).coerceIn(1, 31), frequency = freq, customDays = customDays.toIntOrNull() ?: 30,
                startEpochDay = if (freq == Frequency.WEEKLY || freq == Frequency.CUSTOM) start.toEpochDay() else start.withDayOfMonth(1).toEpochDay(),
                categoryId = catId, accountId = accId, loanAccountId = loanId, active = active, automatic = auto,
                reminderEnabled = remind, reminderDays = remDays.ifBlank { "7,3,1" },
            )
            vm.act("Saved — applies to future payments") { saveCommitment(c) }
            nav.popBackStack()
        }) { Text("Save") }
        if (existing != null) OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete") }

        if (existing != null) SectionCard(title = "Payment history") {
            val hist = occs.filter { it.commitmentId == existing.id }.sortedByDescending { it.dueEpochDay }
            if (hist.isEmpty()) Text("No history yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            hist.forEach { o ->
                StatRow(Dates.fmtDay(o.dueEpochDay), money(o.actualAmount ?: o.expectedAmount),
                    sub = o.status.lowercase().replaceFirstChar { it.uppercase() } + (o.paidAt?.let { " · ${Dates.fmtMillis(it)}" } ?: ""),
                    valueColor = if (o.status == OccStatus.PAID) Brand.Emerald else Color.Unspecified)
            }
        }
    }
    if (confirmDelete && existing != null) ConfirmDialog("Delete ${existing.name}?",
        "Future unpaid occurrences are removed. If payments were recorded, the commitment is deactivated to keep history.", "Delete",
        onConfirm = { vm.act("Deleted") { deleteCommitment(existing.id) }; nav.popBackStack() }, onDismiss = { confirmDelete = false })
}

@Composable
fun BudgetSettingsScreen(vm: MainViewModel) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()
    val s = settings ?: return Loading()
    var limit by remember { mutableStateOf(Money.plain(d.budget.limitAmount)) }
    var reserve by remember { mutableStateOf(Money.plain(d.budget.emergencyReserve)) }
    var makeDefault by remember { mutableStateOf(true) }
    val th = s.thresholds
    var y by remember { mutableStateOf(Money.rateToString(th.yellow)) }
    var o by remember { mutableStateOf(Money.rateToString(th.orange)) }
    var r by remember { mutableStateOf(Money.rateToString(th.red)) }
    var c by remember { mutableStateOf(Money.rateToString(th.critical)) }
    var fee by remember { mutableStateOf(Money.rateToString(s.fxFeePct)) }
    var markup by remember { mutableStateOf(Money.rateToString(s.cardMarkupPct)) }

    val preview = BudgetMath.strictDailyLimit(Money.parse(limit) ?: 0L, d.plannedCompulsory, d.r.daysInMonth, Money.parse(reserve) ?: 0L)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Budget for ${YearMonth.from(d.date).format(Dates.MONTH)}") {
            MoneyField("Maximum monthly expenditure (LKR)", limit, { limit = it })
            Spacer(Modifier.height(6.dp))
            MoneyField("Emergency reserve within the budget (LKR)", reserve, { reserve = it })
            SwitchRow("Use for future months too", makeDefault, { makeDefault = it })
            StatRow("New strict daily limit", Money.format(preview), bold = true)
            Button(onClick = {
                val b = MonthBudgetEntity(d.budget.yearMonth, Money.parse(limit) ?: d.budget.limitAmount, Money.parse(reserve) ?: 0L)
                vm.act("Budget updated") { saveMonthBudget(b, makeDefault) }
            }) { Text("Save budget") }
            Text("The reserve reduces your normal daily allowance and never increases the total budget.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(title = "Alert thresholds (% of allowance)") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Yellow", y, { y = it }, Modifier.weight(1f)); MoneyField("Orange", o, { o = it }, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Red", r, { r = it }, Modifier.weight(1f)); MoneyField("Critical", c, { c = it }, Modifier.weight(1f))
            }
            Button(onClick = {
                vm.act("Thresholds saved") {
                    Money.parseRate(y)?.let { putSetting(AppSettings.K.T_YELLOW, it.toString()) }
                    Money.parseRate(o)?.let { putSetting(AppSettings.K.T_ORANGE, it.toString()) }
                    Money.parseRate(r)?.let { putSetting(AppSettings.K.T_RED, it.toString()) }
                    Money.parseRate(c)?.let { putSetting(AppSettings.K.T_CRITICAL, it.toString()) }
                }
            }) { Text("Save thresholds") }
            listOf(AlertLevel.GREEN to "Below ${y}%", AlertLevel.YELLOW to "$y–$o%", AlertLevel.ORANGE to "$o–$r%",
                AlertLevel.RED to "$r–$c%", AlertLevel.CRITICAL to "$c% and above").forEach { (l, t) ->
                Text(t, color = Brand.level(l), style = MaterialTheme.typography.bodySmall)
            }
        }
        SectionCard(title = "Foreign currency charges") {
            MoneyField("Foreign transaction fee", fee, { fee = it }, suffix = "%")
            Spacer(Modifier.height(6.dp))
            MoneyField("Card conversion markup", markup, { markup = it }, suffix = "%")
            Button(onClick = {
                vm.act("Saved") {
                    putSetting(AppSettings.K.FX_FEE, (Money.parseRate(fee) ?: 0L).toString())
                    putSetting(AppSettings.K.CARD_MARKUP, (Money.parseRate(markup) ?: 0L).toString())
                }
            }) { Text("Save") }
        }
    }
}

@Composable
fun AffordabilityScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val wait by vm.waitlist.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()
    var amount by remember { mutableStateOf("") }
    var item by remember { mutableStateOf("") }
    val a = Money.parse(amount) ?: 0L
    val todayAfter = d.allowance - d.r.todayCounted - a
    val monthAfter = d.r.monthRemaining - a
    val daysAfterToday = (d.r.daysRemainingInclToday - 1).coerceAtLeast(1)
    val futureDaily = maxOf(0L, Money.divide(maxOf(0L, monthAfter) - maxOf(0L, d.remainingToday - a), daysAfterToday.toLong()))

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TextInput("What do you want to buy?", item, { item = it })
        MoneyField("Price (LKR)", amount, { amount = it })
        if (a > 0) SectionCard(title = "Impact") {
            StatRow("Today's allowance after purchase", if (todayAfter >= 0) money(todayAfter) else "Over by ${money(-todayAfter)}",
                valueColor = if (todayAfter >= 0) Brand.Emerald else Brand.Red)
            StatRow("Monthly budget remaining after", if (monthAfter >= 0) money(monthAfter) else "Over by ${money(-monthAfter)}",
                valueColor = if (monthAfter >= 0) Color.Unspecified else Brand.Red)
            StatRow("Revised daily allowance for remaining days", money(futureDaily), sub = "vs current ${money(d.r.adaptiveDaily)}")
            StatRow("Compulsory payment reserves", if (monthAfter >= 0) "Protected" else "At risk",
                valueColor = if (monthAfter >= 0) Brand.Emerald else Brand.Red, sub = "${money(d.outstandingCompulsory)} still to pay")
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { nav.go("add?type=EXPENSE&amount=${Money.plain(a)}&desc=${android.net.Uri.encode(item)}") }) { Text("Buy now") }
                OutlinedButton(enabled = item.isNotBlank(), onClick = { vm.act("Added to 24-hour waiting list") { dao.upsertWait(WaitItemEntity(name = item.trim(), amount = a)) } }) {
                    Text("Wait 24 hours")
                }
            }
        }
        SectionCard(title = "24-hour waiting list") {
            if (wait.isEmpty()) Text("Non-essential items you park here can be reconsidered after 24 hours.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            wait.filter { it.status == "WAITING" }.forEach { w ->
                val hoursLeft = 24 - (System.currentTimeMillis() - w.addedAt) / 3_600_000
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(w.name); Text(if (hoursLeft > 0) "$hoursLeft h left to decide" else "Ready to decide",
                            style = MaterialTheme.typography.bodySmall, color = if (hoursLeft > 0) Brand.Amber else Brand.Emerald)
                    }
                    Text(money(w.amount))
                    TextButton(enabled = hoursLeft <= 0, onClick = {
                        vm.act { dao.upsertWait(w.copy(status = "BOUGHT")) }
                        nav.go("add?type=EXPENSE&amount=${Money.plain(w.amount)}&desc=${android.net.Uri.encode(w.name)}")
                    }) { Text("Buy") }
                    TextButton(onClick = { vm.act("Skipped — money kept") { dao.upsertWait(w.copy(status = "SKIPPED")) } }) { Text("Skip") }
                }
            }
            val saved = wait.filter { it.status == "SKIPPED" }.sumOf { it.amount }
            if (saved > 0) StatRow("Saved by skipping", money(saved), valueColor = Brand.Emerald)
        }
    }
}
