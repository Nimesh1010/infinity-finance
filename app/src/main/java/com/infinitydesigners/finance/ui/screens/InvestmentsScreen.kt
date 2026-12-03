@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.infinitydesigners.finance.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.backup.BackupManager
import com.infinitydesigners.finance.core.Compounding
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.InterestMath
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.PlanningMath
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.FdPresetEntity
import com.infinitydesigners.finance.data.GoalEntity
import com.infinitydesigners.finance.data.InterestRateEntity
import com.infinitydesigners.finance.data.InvStatus
import com.infinitydesigners.finance.data.InvType
import com.infinitydesigners.finance.data.InvestmentEntity
import com.infinitydesigners.finance.data.InvestmentView
import com.infinitydesigners.finance.data.Payout
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.ChipRow
import com.infinitydesigners.finance.ui.components.ConfirmDialog
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.LineChart
import com.infinitydesigners.finance.ui.components.MiniStat
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.ProgressLine
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.LocalDate
import java.time.temporal.ChronoUnit

const val COMBANK_RATES_URL = "https://www.combank.lk/rates-tariff"

@Composable
fun InvestmentsScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val d = dash ?: return Loading()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Total invested", money(d.totalInvestments, false), Modifier.weight(1f), Brand.Blue)
            MiniStat("Est. returns", money(d.estimatedReturns, false), Modifier.weight(1f), Brand.Emerald)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Locked (FDs)", money(d.lockedInvestments, false), Modifier.weight(1f), Brand.Gold)
            MiniStat("Money market", money(d.moneyMarketTotal, false), Modifier.weight(1f), Brand.Blue)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            AssistChip(onClick = { nav.go("editInvestment") }, label = { Text("+ Investment") })
            AssistChip(onClick = { nav.go("calculator") }, label = { Text("Compare") })
            AssistChip(onClick = { nav.go("wealth") }, label = { Text("Net worth") })
            AssistChip(onClick = { nav.go("runway") }, label = { Text("Runway") })
        }
        val active = d.investments.filter { it.isActive }
        val closed = d.investments.filter { !it.isActive }
        if (active.isEmpty()) Text("No active investments.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        active.forEach { v -> InvestmentCard(v) { nav.go("investment/${v.inv.id}") } }
        if (closed.isNotEmpty()) SectionCard(title = "Matured / closed") {
            closed.forEach { v ->
                StatRow(v.inv.name, v.inv.status.lowercase().replaceFirstChar { it.uppercase() }, sub = "${v.inv.bank} · interest received ${money(v.interestCredited, false)}")
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(COMBANK_RATES_URL))) } }) { Text("Commercial Bank rates") }
            OutlinedButton(onClick = {
                val f = BackupManager.writeShareFile(context, "Infinity_Portfolio_${Dates.today()}.csv", BackupManager.investmentsCsv(d.investments).toByteArray())
                BackupManager.share(context, f, "text/csv")
            }) { Text("Export portfolio") }
        }
        Text("All returns are estimates until confirmed by the bank. Estimated interest is never counted as available cash.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun InvestmentCard(v: InvestmentView, onClick: () -> Unit) {
    SectionCard(Modifier.clickable(onClick = onClick), title = if (v.isFd) "Fixed deposit · ${v.inv.bank}" else "Money market · ${v.inv.bank}") {
        Text(v.inv.name, style = MaterialTheme.typography.titleMedium)
        Text(money(v.currentValue), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = if (v.isFd) Brand.Gold else Brand.Blue)
        Spacer(Modifier.height(6.dp))
        if (v.isFd) {
            ProgressLine(v.progressPct, Brand.Gold)
            Spacer(Modifier.height(6.dp))
            StatRow("Matures", v.maturityDate?.let { Dates.fmt(it) } ?: "—", sub = "${v.daysLeft} days left")
            StatRow("Rate", "${Money.rateToString(v.inv.rate)}% p.a.")
            StatRow("Expected net interest", money(v.expectedNet), valueColor = Brand.Emerald)
            StatRow("Expected maturity value", money(v.expectedMaturity), sub = if (v.inv.actualMaturityAmount != null) "Bank-quoted" else "Estimated")
        } else {
            StatRow("Rate", if (v.currentRate == 0L) "Not set" else "${Money.rateToString(v.currentRate)}% p.a.")
            StatRow("Est. interest today", money(v.mmDailyEstimate))
            StatRow("Est. interest this month", money(v.mmMonthEstimate), valueColor = Brand.Emerald)
            if (v.belowMinimum) Text("Below minimum interest-earning balance (${money(v.inv.minimumBalance, false)})", color = Brand.Orange, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun InvestmentDetailScreen(vm: MainViewModel, nav: NavHostController, id: Long) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<String?>(null) }
    val d = dash ?: return Loading()
    val v = d.investments.firstOrNull { it.inv.id == id } ?: return Loading()
    val inv = v.inv
    val assetAccounts = accounts.filter { !it.archived && !AccountType.isLiability(it.type) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        InvestmentCard(v) {}
        SectionCard(title = "Details", action = { TextButton(onClick = { nav.go("editInvestment?id=$id") }) { Text("Edit") } }) {
            StatRow("Bank", inv.bank)
            StatRow("Start date", Dates.fmtDay(inv.startEpochDay))
            if (v.isFd) {
                StatRow("Principal", money(inv.principal))
                StatRow("Duration", "${inv.durationDays} days")
                StatRow("Contracted annual rate", "${Money.rateToString(inv.rate)}%")
                inv.aer?.let { StatRow("Annual effective rate (info only)", "${Money.rateToString(it)}%") }
                StatRow("Interest payout", if (inv.payout == Payout.MONTHLY) "Monthly" else "At maturity")
                StatRow("Day count", "Actual/${inv.dayBasis}")
                StatRow("Withholding tax", "${Money.rateToString(inv.whtPct)}%")
                StatRow("Expected gross interest", money(v.expectedGross))
                StatRow("Expected net interest", money(v.expectedNet))
                StatRow("Accrued to date (estimate)", money(v.accruedToDate))
                StatRow("Actual interest received", money(inv.actualInterestReceived ?: 0L))
                if (inv.renewalInstruction.isNotBlank()) StatRow("Renewal instruction", inv.renewalInstruction)
            } else {
                StatRow("Current balance", money(v.currentValue))
                StatRow("Minimum interest-earning balance", money(inv.minimumBalance))
                StatRow("Estimated annual interest", money(v.mmAnnualEstimate))
                StatRow("Interest credited to date", money(v.interestCredited))
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (!v.isFd) {
                AssistChip(onClick = { dialog = "deposit" }, label = { Text("Deposit") })
                AssistChip(onClick = { dialog = "withdraw" }, label = { Text("Withdraw") })
                AssistChip(onClick = { dialog = "rate" }, label = { Text("Change rate") })
            }
            AssistChip(onClick = { dialog = "interest" }, label = { Text("Record interest") })
        }
        if (v.isFd && v.isActive) SectionCard(title = "Maturity actions (tracking only)") {
            Text("These update your records only. No real money is moved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf("RENEW_PRINCIPAL" to "Renew principal only", "RENEW_ALL" to "Renew principal + interest",
                "WITHDRAW" to "Withdraw at maturity", "CLOSE_EARLY" to "Close early (with penalty)").forEach { (k, l) ->
                TextButton(onClick = { dialog = k }) { Text(l) }
            }
        }
        if (v.rates.isNotEmpty()) SectionCard(title = "Interest-rate history") {
            v.rates.sortedByDescending { it.effectiveEpochDay }.forEach { StatRow("From ${Dates.fmtDay(it.effectiveEpochDay)}", "${Money.rateToString(it.rate)}%") }
        }
        SectionCard(title = "Cash flows") {
            if (v.flows.isEmpty()) Text("None recorded.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            v.flows.sortedByDescending { it.epochDay }.forEach { f ->
                StatRow(f.type.lowercase().replaceFirstChar { it.uppercase() }, money(f.amount), sub = Dates.fmtDay(f.epochDay) + if (f.note.isNotBlank()) " · ${f.note}" else "")
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    when (val k = dialog) {
        null -> {}
        "deposit", "withdraw" -> AmountAccountDialog(if (k == "deposit") "Deposit into ${inv.name}" else "Withdraw from ${inv.name}", assetAccounts,
            note = "This is an asset transfer, not an expense or income.", onDismiss = { dialog = null }) { amt, acc, date ->
            vm.act("Recorded") { if (k == "deposit") fundInvestment(id, acc.id, amt, date) else withdrawInvestment(id, acc.id, amt, date) }
        }
        "rate" -> RateDialog(onDismiss = { dialog = null }) { rate, date ->
            vm.act("Rate updated from ${Dates.fmt(date)}") { dao.insertInterestRate(InterestRateEntity(investmentId = id, effectiveEpochDay = date.toEpochDay(), rate = rate)) }
        }
        "interest" -> InterestDialog(inv, assetAccounts, onDismiss = { dialog = null }) { gross, tax, date, acc ->
            vm.act("Interest recorded") { creditInterest(id, gross, tax, date, acc?.id) }
        }
        else -> MaturityDialog(k ?: "", v, assetAccounts, onDismiss = { dialog = null }) { acc, interest, penalty, date ->
            vm.act("Updated") { matureFd(inv, k ?: "", acc?.id, interest, penalty, date) }
            nav.popBackStack()
        }
    }
}

@Composable
private fun AmountAccountDialog(title: String, accounts: List<AccountEntity>, note: String, onDismiss: () -> Unit, onSave: (Long, AccountEntity, LocalDate) -> Unit) {
    var amount by remember { mutableStateOf("") }
    var acc by remember { mutableStateOf(accounts.firstOrNull()) }
    var date by remember { mutableStateOf(Dates.today()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Amount (LKR)", amount, { amount = it })
                Picker("Account", accounts, acc, AccountEntity::name, { acc = it })
                DateField("Date", date, { date = it })
                Text(note, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { val a = Money.parse(amount); val ac = acc; if (a != null && ac != null) { onSave(a, ac, date); onDismiss() } }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun RateDialog(onDismiss: () -> Unit, onSave: (Long, LocalDate) -> Unit) {
    var rate by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Dates.today()) }
    val context = LocalContext.current
    AlertDialog(onDismissRequest = onDismiss, title = { Text("New interest rate") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Annual rate", rate, { rate = it }, suffix = "%")
                DateField("Effective from", date, { date = it })
                Text("Earlier days keep their old rate.", style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(COMBANK_RATES_URL))) } }) { Text("Check combank.lk/rates-tariff") }
            }
        },
        confirmButton = { TextButton(onClick = { Money.parseRate(rate)?.let { onSave(it, date); onDismiss() } }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun InterestDialog(inv: InvestmentEntity, accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (Long, Long, LocalDate, AccountEntity?) -> Unit) {
    var gross by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("0") }
    var date by remember { mutableStateOf(Dates.today()) }
    var acc by remember { mutableStateOf<AccountEntity?>(null) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Interest actually credited") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Gross interest (LKR)", gross, { gross = it })
                MoneyField("Tax deducted (LKR)", tax, { tax = it })
                DateField("Credit date", date, { date = it })
                if (inv.type != InvType.MONEY_MARKET)
                    Picker("Paid into account (blank = stays in investment)", listOf<AccountEntity?>(null) + accounts, acc, { it?.name ?: "Stays in investment" }, { acc = it })
            }
        },
        confirmButton = { TextButton(onClick = { Money.parse(gross)?.let { g -> onSave(g, Money.parse(tax) ?: 0L, date, acc); onDismiss() } }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
private fun MaturityDialog(action: String, v: InvestmentView, accounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (AccountEntity?, Long, Long, LocalDate) -> Unit) {
    val early = action == "CLOSE_EARLY"
    var interest by remember { mutableStateOf(Money.plain(if (early) v.accruedToDate else v.expectedNet)) }
    var penalty by remember { mutableStateOf("0") }
    var date by remember { mutableStateOf(if (early) Dates.today() else (v.maturityDate ?: Dates.today())) }
    var acc by remember { mutableStateOf(accounts.firstOrNull()) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(when (action) {
        "RENEW_PRINCIPAL" -> "Renew principal only"; "RENEW_ALL" -> "Renew principal and interest"
        "WITHDRAW" -> "Withdraw at maturity"; else -> "Close deposit early" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Net interest actually received (LKR)", interest, { interest = it })
                if (early) MoneyField("Early withdrawal penalty (LKR)", penalty, { penalty = it })
                DateField("Date", date, { date = it })
                if (action != "RENEW_ALL") Picker("Account receiving funds", accounts, acc, AccountEntity::name, { acc = it })
            }
        },
        confirmButton = { TextButton(onClick = { onSave(acc, Money.parse(interest) ?: 0L, Money.parse(penalty) ?: 0L, date); onDismiss() }) { Text("Confirm") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun EditInvestmentScreen(vm: MainViewModel, nav: NavHostController, id: Long) {
    val invs by vm.investments.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val existing = invs.firstOrNull { it.id == id }
    if (id != 0L && existing == null) return Loading()
    val base = existing ?: InvestmentEntity(name = "", bank = "Commercial Bank of Ceylon", type = InvType.FIXED_DEPOSIT, startEpochDay = Dates.today().toEpochDay())
    var name by remember { mutableStateOf(base.name) }
    var bank by remember { mutableStateOf(base.bank) }
    var type by remember { mutableStateOf(base.type) }
    var principal by remember { mutableStateOf(if (base.principal == 0L) "" else Money.plain(base.principal)) }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(base.startEpochDay)) }
    var days by remember { mutableStateOf(if (base.durationDays == 0L) "" else base.durationDays.toString()) }
    var months by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf(if (base.rate == 0L) "" else Money.rateToString(base.rate)) }
    var aer by remember { mutableStateOf(base.aer?.let { Money.rateToString(it) } ?: "") }
    var payout by remember { mutableStateOf(base.payout) }
    var comp by remember { mutableStateOf(base.compounding) }
    var basis by remember { mutableStateOf(base.dayBasis.toString()) }
    var wht by remember { mutableStateOf(Money.rateToString(base.whtPct)) }
    var actualMaturity by remember { mutableStateOf(base.actualMaturityAmount?.let { Money.plain(it) } ?: "") }
    var renewal by remember { mutableStateOf(base.renewalInstruction) }
    var minBal by remember { mutableStateOf(Money.plain(base.minimumBalance)) }
    var zeroBelow by remember { mutableStateOf(base.zeroBelowMinimum) }
    var notes by remember { mutableStateOf(base.notes) }
    var confirmDelete by remember { mutableStateOf(false) }

    val dayCount = if (months.isNotBlank()) months.toLongOrNull()?.let { InterestMath.daysForMonths(start, it) } else days.toLongOrNull()
    val preview = run {
        val p = Money.parse(principal); val r = Money.parseRate(rate)
        if (type == InvType.FIXED_DEPOSIT && p != null && r != null && dayCount != null)
            InterestMath.deposit(p, r, start, dayCount, Money.parseRate(wht) ?: 0L, runCatching { Compounding.valueOf(comp) }.getOrDefault(Compounding.NONE),
                payout == Payout.MONTHLY, basis.toIntOrNull() ?: 365) else null
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (existing == null) ChipRow(listOf(InvType.FIXED_DEPOSIT, InvType.MONEY_MARKET, InvType.SAVINGS, InvType.OTHER), type,
            { when (it) { InvType.FIXED_DEPOSIT -> "Fixed deposit"; InvType.MONEY_MARKET -> "Money market"; InvType.SAVINGS -> "Savings"; else -> "Other" } }) { type = it }
        TextInput("Investment name", name, { name = it })
        TextInput("Bank", bank, { bank = it })
        if (type == InvType.FIXED_DEPOSIT) {
            Picker("Reference preset (editable, not guaranteed)", presets, null, { p: FdPresetEntity ->
                p.label + if (p.rate > 0) " · ${Money.rateToString(p.rate)}%" + (p.aer?.let { a -> " (AER ${Money.rateToString(a)}%)" } ?: "") else ""
            }, { p ->
                if (p.special) { days = p.days.toString(); months = "" } else { months = (p.days / 30).toString(); days = "" }
                if (p.rate > 0) rate = Money.rateToString(p.rate)
                aer = p.aer?.let { Money.rateToString(it) } ?: ""
            })
            presets.firstOrNull()?.let {
                Text("Special-rate presets verified ${Dates.fmtDay(it.verifiedEpochDay)}; reference minimum ${Money.format(it.minDeposit, decimals = false)}.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            MoneyField("Principal (LKR)", principal, { principal = it })
            DateField("Start date", start, { start = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput("Duration (days)", days, { days = it.filter(Char::isDigit); months = "" }, Modifier.weight(1f), number = true)
                TextInput("or months", months, { months = it.filter(Char::isDigit); days = "" }, Modifier.weight(1f), number = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Contracted rate", rate, { rate = it }, Modifier.weight(1f), "%")
                MoneyField("AER (info)", aer, { aer = it }, Modifier.weight(1f), "%")
            }
            Text("Interest uses the contracted nominal rate, never the AER.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Picker("Interest payout", listOf(Payout.AT_MATURITY, Payout.MONTHLY), payout, { if (it == Payout.MONTHLY) "Monthly" else "At maturity" }, { payout = it })
            Picker("Compounding", Compounding.values().map { it.name }, comp, { it.lowercase().replaceFirstChar { c -> c.uppercase() } }, { comp = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Picker("Day count", listOf("365", "360", "366"), basis, { "Actual/$it" }, { basis = it }, Modifier.weight(1f))
                MoneyField("Withholding tax", wht, { wht = it }, Modifier.weight(1f), "%")
            }
            MoneyField("Actual bank-quoted maturity amount (optional)", actualMaturity, { actualMaturity = it })
            TextInput("Renewal instructions", renewal, { renewal = it })
            if (preview != null) SectionCard(title = "Estimate") {
                StatRow("Maturity date", Dates.fmt(preview.maturityDate))
                StatRow("Gross interest", Money.format(preview.grossInterest))
                StatRow("Tax", Money.format(preview.tax))
                StatRow("Net interest", Money.format(preview.netInterest), bold = true)
                StatRow("Maturity value", Money.format(preview.maturityValue))
            }
        } else {
            if (existing == null) MoneyField("Opening balance (LKR)", principal, { principal = it })
            DateField("Opened on", start, { start = it })
            MoneyField("Annual interest rate", rate, { rate = it }, suffix = "%")
            MoneyField("Minimum interest-earning balance (LKR)", minBal, { minBal = it })
            SwitchRow("No interest below minimum", zeroBelow, { zeroBelow = it }, sub = "Bank eligibility rule")
            Picker("Day count", listOf("365", "360", "366"), basis, { "Actual/$it" }, { basis = it })
        }
        TextInput("Notes", notes, { notes = it }, singleLine = false)
        Button(modifier = Modifier.fillMaxWidth(), enabled = name.isNotBlank(), onClick = {
            val inv = base.copy(
                name = name.trim(), bank = bank.trim(), type = type,
                principal = if (type == InvType.FIXED_DEPOSIT) Money.parse(principal) ?: 0L else 0L,
                startEpochDay = start.toEpochDay(), durationDays = dayCount ?: 0L, rate = Money.parseRate(rate) ?: 0L,
                aer = Money.parseRate(aer), payout = payout, compounding = comp, dayBasis = basis.toIntOrNull() ?: 365,
                whtPct = Money.parseRate(wht) ?: 0L, actualMaturityAmount = Money.parse(actualMaturity),
                renewalInstruction = renewal, minimumBalance = Money.parse(minBal) ?: 0L, zeroBelowMinimum = zeroBelow, notes = notes,
            )
            val opening = Money.parse(principal) ?: 0L
            vm.act("Saved") {
                val newId = if (inv.id == 0L) dao.upsertInvestment(inv) else { dao.upsertInvestment(inv); inv.id }
                if (inv.id == 0L) {
                    dao.insertInterestRate(InterestRateEntity(investmentId = newId, effectiveEpochDay = inv.startEpochDay, rate = inv.rate))
                    if (type != InvType.FIXED_DEPOSIT && opening > 0) dao.insertFlow(
                        com.infinitydesigners.finance.data.InvestmentFlowEntity(investmentId = newId, type = "DEPOSIT", amount = opening, epochDay = inv.startEpochDay, note = "Opening balance"))
                } else if (existing != null && existing.rate != inv.rate && type == InvType.FIXED_DEPOSIT) {
                    dao.insertInterestRate(InterestRateEntity(investmentId = inv.id, effectiveEpochDay = inv.startEpochDay, rate = inv.rate))
                }
            }
            nav.popBackStack()
        }) { Text("Save") }
        if (existing == null && type == InvType.FIXED_DEPOSIT) Text("Opening a new FD from your bank? After saving, record the transfer with Investments › Deposit, or add it as an existing deposit.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (existing != null) OutlinedButton(onClick = { confirmDelete = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete record") }
        Spacer(Modifier.height(24.dp))
    }
    if (confirmDelete) ConfirmDialog("Delete investment record?", "Its cash-flow history is removed. Linked account transfers stay in Transactions.", "Delete",
        onConfirm = { vm.act("Deleted") { dao.deleteFlowsFor(id); dao.deleteInvestment(id) }; nav.popBackStack(); nav.popBackStack() },
        onDismiss = { confirmDelete = false })
}

// ------------------------------------------------------------------ comparison calculator

private data class Option(val label: String, val days: Long, val rate: Long, val liquidity: String)

@Composable
fun CalculatorScreen(vm: MainViewModel) {
    val presets by vm.presets.collectAsStateWithLifecycle()
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    var amount by remember { mutableStateOf("1000000") }
    var wht by remember { mutableStateOf("5") }
    var mmLow by remember { mutableStateOf("7") }
    var mmHigh by remember { mutableStateOf("9") }
    var savings by remember { mutableStateOf("3") }
    var customRate by remember { mutableStateOf("") }
    var customDays by remember { mutableStateOf("365") }
    var startDate by remember { mutableStateOf(Dates.today()) }
    val p = Money.parse(amount) ?: 0L
    val tax = Money.parseRate(wht) ?: 0L
    val mmRate = dash?.investments?.firstOrNull { !it.isFd && it.isActive }?.currentRate

    val options = buildList {
        presets.filter { it.rate > 0 }.forEach { add(Option(it.label, it.days, it.rate, "Locked until maturity")) }
        Money.parseRate(mmLow)?.let { add(Option("Money market (low scenario)", 365, it, "Withdraw anytime")) }
        Money.parseRate(mmHigh)?.let { add(Option("Money market (high scenario)", 365, it, "Withdraw anytime")) }
        if (mmRate != null && mmRate > 0) add(Option("Money market (current rate)", 365, mmRate, "Withdraw anytime"))
        Money.parseRate(savings)?.let { add(Option("Savings account", 365, it, "Instant access")) }
        val cr = Money.parseRate(customRate); val cd = customDays.toLongOrNull()
        if (cr != null && cd != null) add(Option("Custom", cd, cr, "Depends on product"))
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Hypothetical only — nothing here changes your portfolio.", color = Brand.Amber, style = MaterialTheme.typography.bodySmall)
        MoneyField("Investment amount (LKR)", amount, { amount = it })
        DateField("Start date", startDate, { startDate = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField("Tax", wht, { wht = it }, Modifier.weight(1f), "%")
            MoneyField("Savings rate", savings, { savings = it }, Modifier.weight(1f), "%")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField("MM low", mmLow, { mmLow = it }, Modifier.weight(1f), "%")
            MoneyField("MM high", mmHigh, { mmHigh = it }, Modifier.weight(1f), "%")
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MoneyField("Custom rate", customRate, { customRate = it }, Modifier.weight(1f), "%")
            TextInput("Custom days", customDays, { customDays = it.filter(Char::isDigit) }, Modifier.weight(1f), number = true)
        }
        Text("Standard FD durations: enter their current rate in the preset list under Settings › Exchange rates & presets, or use Custom.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val results = options.map { it to InterestMath.deposit(p, it.rate, startDate, it.days, tax) }
        val best = results.maxByOrNull { it.second.annualisedPct }?.first
        results.forEach { (o, r) ->
            SectionCard(title = o.label + if (o == best) " · best annualised" else "") {
                StatRow("Rate (nominal)", "${Money.rateToString(o.rate)}%")
                StatRow("Duration", "${o.days} days", sub = "Matures ${Dates.fmt(r.maturityDate)}")
                StatRow("Gross interest", Money.format(r.grossInterest))
                StatRow("Net interest", Money.format(r.netInterest), bold = true, valueColor = Brand.Emerald)
                StatRow("Average monthly return", Money.format(r.avgMonthly))
                StatRow("Maturity amount", Money.format(r.maturityValue))
                StatRow("Annualised net return", Money.pctString(r.annualisedPct))
                StatRow("Liquidity", o.liquidity)
            }
        }
        Text("Estimates use simple Actual/365 interest. Confirm actual returns with the bank.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ runway

@Composable
fun RunwayScreen(vm: MainViewModel) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()
    var custom by remember { mutableStateOf("120000") }
    var includeFd by remember { mutableStateOf(false) }
    val fdAfter = d.investments.filter { it.isFd && it.isActive }.sumOf { it.expectedMaturity }
    val funds = d.liquidFunds + if (includeFd) fdAfter else 0L
    val scenarios = listOf(
        "LKR 75,000 / month" to Money.major(75_000), "LKR 100,000 / month" to Money.major(100_000),
        "LKR 150,000 / month" to Money.major(150_000), "LKR 200,000 / month" to Money.major(200_000),
        "Your average spending" to d.avgMonthlyExpense, "Custom" to (Money.parse(custom) ?: 0L),
    )
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Accessible funds") {
            StatRow("Bank, cash & business accounts", money(d.liquidFunds - d.moneyMarketTotal))
            StatRow("Money market", money(d.moneyMarketTotal))
            StatRow("Fixed deposits after maturity", money(fdAfter), sub = if (includeFd) "Included (future scenario)" else "Excluded (locked)")
            SwitchRow("Include fixed deposits after maturity", includeFd, { includeFd = it })
            StatRow("Funds used", money(funds), bold = true)
        }
        MoneyField("Custom monthly expenses (LKR)", custom, { custom = it })
        SectionCard(title = "Months you could last with no new income") {
            scenarios.forEach { (l, m) ->
                val t = PlanningMath.runwayTenths(funds, m)
                StatRow(l, if (m <= 0) "—" else "${t / 10}.${t % 10} months", sub = if (m > 0) money(m, false) + " per month" else null,
                    valueColor = when { t >= 60 -> Brand.Emerald; t >= 30 -> Brand.Amber; else -> Brand.Red })
            }
        }
        SectionCard(title = "Upcoming commitments") {
            val due = d.upcoming.sumOf { it.occurrence.expectedAmount }
            StatRow("Unpaid commitments (next 45 days)", money(due))
            StatRow("Covered by bank & cash?", if (d.liquidFunds - d.moneyMarketTotal >= due) "Yes" else "No — top up needed",
                valueColor = if (d.liquidFunds - d.moneyMarketTotal >= due) Brand.Emerald else Brand.Red)
        }
        Text("Runway = accessible funds ÷ monthly expenditure. Locked fixed deposits are excluded by default.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ wealth, goals and loans

@Composable
fun WealthScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val snaps by vm.snapshots.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    var editGoal by remember { mutableStateOf<GoalEntity?>(null) }
    val d = dash ?: return Loading()
    val byType = d.accounts.groupBy { it.account.type }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Net worth") {
            Text(money(d.netWorth), style = MaterialTheme.typography.headlineMedium, color = if (d.netWorth >= 0) Brand.Gold else Brand.Red)
            Spacer(Modifier.height(8.dp))
            StatRow("Bank accounts", money(byType[AccountType.BANK].orEmpty().sumOf { it.balance } + byType[AccountType.BUSINESS].orEmpty().sumOf { it.balance }))
            StatRow("Cash", money(byType[AccountType.CASH].orEmpty().sumOf { it.balance }))
            StatRow("Fixed deposit principal", money(d.lockedInvestments))
            StatRow("Money market balances", money(d.moneyMarketTotal))
            StatRow("Other assets", money(byType[AccountType.OTHER].orEmpty().sumOf { maxOf(0L, it.balance) }))
            StatRow("Credit card liabilities", money(byType[AccountType.CREDIT_CARD].orEmpty().sumOf { maxOf(0L, -it.balance) }))
            StatRow("Outstanding loans", money(byType[AccountType.LOAN].orEmpty().sumOf { maxOf(0L, -it.balance) }))
            HorizontalDivider(Modifier.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.outlineVariant)
            StatRow("Total assets", money(d.totalAssets), bold = true)
            StatRow("Total liabilities", money(d.totalLiabilities), bold = true)
            StatRow("Liquid assets", money(d.liquidFunds)); StatRow("Locked investments", money(d.lockedInvestments))
            Text("Estimated future interest is not included.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (snaps.size >= 2) SectionCard(title = "Net worth history") {
            LineChart(snaps.takeLast(180).map { it.assets - it.liabilities })
            Text("${Dates.fmtDay(snaps.takeLast(180).first().epochDay)} – ${Dates.fmtDay(snaps.last().epochDay)}", style = MaterialTheme.typography.bodySmall)
        }
        SectionCard(title = "Financial goals", action = { TextButton(onClick = { editGoal = GoalEntity(name = "", target = 0) }) { Text("+ Goal") } }) {
            goals.forEach { g ->
                val frac = if (g.target == 0L) 0f else (d.netWorth.toFloat() / g.target).coerceIn(0f, 1f)
                val months = PlanningMath.monthsToGoal(d.netWorth, g.target, g.monthlySavingAssumption)
                Column(Modifier.fillMaxWidth().clickable { editGoal = g }.padding(vertical = 8.dp)) {
                    Row { Text(g.name, Modifier.weight(1f)); Text("${(frac * 100).toInt()}%") }
                    ProgressLine(frac, Brand.Gold)
                    Text(
                        when (months) {
                            0L -> "Reached"
                            null -> "Set a monthly saving assumption to estimate completion"
                            else -> "≈ ${Dates.fmt(Dates.today().plusMonths(months ?: 0L))} saving ${money(g.monthlySavingAssumption, false)}/month"
                        } + (g.targetEpochDay?.let { t ->
                            val m = ChronoUnit.MONTHS.between(Dates.today(), LocalDate.ofEpochDay(t))
                            " · need ${money(PlanningMath.requiredMonthly(d.netWorth, g.target, m), false)}/month for ${Dates.fmtDay(t)}"
                        } ?: ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        editGoal?.let { g -> GoalEditor(g, onSave = { vm.act("Saved") { dao.upsertGoal(it) }; editGoal = null },
            onDelete = { vm.act("Deleted") { dao.deleteGoal(g) }; editGoal = null }, onDismiss = { editGoal = null }) }

        val loans = d.accounts.filter { it.account.type == AccountType.LOAN }
        if (loans.isNotEmpty()) SectionCard(title = "Loan tracker") {
            loans.forEach { l ->
                StatRow(l.account.name, money(maxOf(0L, -l.balance)), bold = true, sub = "Outstanding · started at ${money(-l.account.openingBalance, false)}")
                val repayments = txns.filter { it.toAccountId == l.account.id && (it.type == "EXPENSE" || it.type == "TRANSFER") }
                repayments.take(12).forEach { t ->
                    StatRow(Dates.fmtDay(t.epochDay), money(t.amount), sub = t.principalPart?.let { p -> "Principal ${money(p, false)} · interest ${money(t.amount - p, false)}" })
                }
                if (repayments.isEmpty()) Text("Repayments recorded through the Loan repayment commitment reduce this balance.", style = MaterialTheme.typography.bodySmall)
            }
        }
        OutlinedButton(onClick = { nav.go("accounts") }) { Text("Manage accounts") }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun GoalEditor(g: GoalEntity, onSave: (GoalEntity) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    var name by remember(g) { mutableStateOf(g.name) }
    var target by remember(g) { mutableStateOf(if (g.target == 0L) "" else Money.plain(g.target)) }
    var monthly by remember(g) { mutableStateOf(Money.plain(g.monthlySavingAssumption)) }
    var hasDate by remember(g) { mutableStateOf(g.targetEpochDay != null) }
    var date by remember(g) { mutableStateOf(g.targetEpochDay?.let { LocalDate.ofEpochDay(it) } ?: Dates.today().plusYears(2)) }
    SectionCard(title = if (g.id == 0L) "New goal" else "Edit goal") {
        TextInput("Name", name, { name = it })
        MoneyField("Target (LKR)", target, { target = it })
        MoneyField("Assumed monthly saving (LKR)", monthly, { monthly = it })
        SwitchRow("Target date", hasDate, { hasDate = it })
        if (hasDate) DateField("Target date", date, { date = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = name.isNotBlank() && Money.parse(target) != null, onClick = {
                onSave(g.copy(name = name.trim(), target = Money.parse(target) ?: 0L, monthlySavingAssumption = Money.parse(monthly) ?: 0L,
                    targetEpochDay = if (hasDate) date.toEpochDay() else null))
            }) { Text("Save") }
            if (g.id != 0L) OutlinedButton(onClick = onDelete) { Text("Delete") }
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    }
}

@Suppress("unused") private val keepStatus = InvStatus.ACTIVE
@Suppress("unused") private val keepAlign = Alignment.Center
@Suppress("unused") private val keepColor = Color.Unspecified
