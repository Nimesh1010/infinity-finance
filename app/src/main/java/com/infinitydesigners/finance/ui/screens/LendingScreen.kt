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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.AccountView
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.MiniStat
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.LocalDate

/** Money lent to people, with the date they promised to repay. Lending is never counted as spending. */
@Composable
fun LendingScreen(vm: MainViewModel) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var lendTo by remember { mutableStateOf<AccountView?>(null) }
    var newLoan by remember { mutableStateOf(false) }
    var repay by remember { mutableStateOf<AccountView?>(null) }
    var changeDate by remember { mutableStateOf<AccountView?>(null) }
    var writeOff by remember { mutableStateOf<AccountView?>(null) }
    val d = dash ?: return Loading()
    val s = settings ?: return Loading()
    val today = d.date.toEpochDay()
    val people = d.accounts.filter { it.account.type == AccountType.LENT }
    val open = people.filter { it.balance > 0 }.sortedBy { s.raw(vm.repo.dueKey(it.account.id))?.toLongOrNull() ?: Long.MAX_VALUE }
    val settled = people.filter { it.balance <= 0 }
    val payAccounts = d.accounts.map { it.account }.filter { !it.archived && it.type != AccountType.LENT && !AccountType.isLiability(it.type) }
    fun dueOf(a: AccountView) = s.raw(vm.repo.dueKey(a.account.id))?.toLongOrNull()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Owed to you", money(open.sumOf { it.balance }, false), Modifier.weight(1f), Brand.Gold)
            MiniStat("Overdue", money(open.filter { (dueOf(it) ?: Long.MAX_VALUE) < today }.sumOf { it.balance }, false), Modifier.weight(1f),
                if (open.any { (dueOf(it) ?: Long.MAX_VALUE) < today }) Brand.Red else Color.Unspecified)
        }
        Button(onClick = { newLoan = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("+ Lend money") }
        Text("Lending isn't counted as spending. The money leaves your wallet or bank but stays in your net worth until it's repaid.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (open.isEmpty()) Text("Nobody owes you money right now.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        open.forEach { p ->
            val due = dueOf(p)
            val late = due != null && due < today
            SectionCard(title = p.account.name) {
                Text(money(p.balance), style = MaterialTheme.typography.headlineSmall, color = Brand.Gold)
                Text(
                    when {
                        due == null -> "No repayment date set"
                        late -> "Overdue · promised ${Dates.fmtDay(due)} (${today - due} days late)"
                        due == today -> "Promised to repay today"
                        else -> "Promised to repay ${Dates.fmtDay(due)} · in ${due - today} days"
                    },
                    color = when { late -> Brand.Red; due == today -> Brand.Amber; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    AssistChip(onClick = { repay = p }, label = { Text("Got money back") })
                    AssistChip(onClick = { lendTo = p }, label = { Text("Lend more") })
                    AssistChip(onClick = { changeDate = p }, label = { Text("Date") })
                }
                TextButton(onClick = { writeOff = p }) { Text("Won't be repaid…", color = Brand.Critical) }
                History(txns.filter { it.accountId == p.account.id || it.toAccountId == p.account.id }.take(10).map {
                    Triple(Dates.fmtDay(it.epochDay), it.merchant, (if (it.toAccountId == p.account.id) "+" else "−") + Money.format(it.amount))
                })
            }
        }
        if (settled.isNotEmpty()) SectionCard(title = "Fully repaid") {
            settled.forEach { StatRow(it.account.name, "Settled", valueColor = Brand.Emerald) }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (newLoan || lendTo != null) LendDialog(
        person = lendTo, payAccounts = payAccounts, existingNames = people.map { it.account },
        onDismiss = { newLoan = false; lendTo = null },
    ) { name, existing, amount, from, date, due, note ->
        vm.act("Recorded: lent ${Money.format(amount, decimals = false)} to $name") { lend(name, existing, amount, from, date, due, note) }
    }
    repay?.let { p ->
        RepayDialog(p, payAccounts, onDismiss = { repay = null }) { amount, to, date ->
            vm.act("Repayment recorded") { receiveRepayment(p.account.id, p.account.name, amount, to, date, "") }
        }
    }
    changeDate?.let { p ->
        var hasDate by remember(p) { mutableStateOf(dueOf(p) != null) }
        var date by remember(p) { mutableStateOf(dueOf(p)?.let { LocalDate.ofEpochDay(it) } ?: Dates.today().plusDays(14)) }
        AlertDialog(onDismissRequest = { changeDate = null }, title = { Text("Promised repayment date") },
            text = {
                Column {
                    SwitchRow("Set a date", hasDate, { hasDate = it })
                    if (hasDate) DateField("They promised to repay on", date, { date = it })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val chosen = if (hasDate) date else null
                    vm.act("Date saved") { setLendDue(p.account.id, chosen) }; changeDate = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { changeDate = null }) { Text("Cancel") } })
    }
    writeOff?.let { p ->
        AlertDialog(onDismissRequest = { writeOff = null }, title = { Text("Write off ${money(p.balance)}?") },
            text = { Text("Use this only if ${p.account.name} won't pay you back. The amount becomes a real loss and is added to this month's spending.") },
            confirmButton = {
                TextButton(onClick = {
                    val amt = p.balance
                    vm.act("Written off") { writeOffLoan(p.account.id, p.account.name, amt, Dates.today()) }; writeOff = null
                }) { Text("Write off", color = Brand.Critical) }
            },
            dismissButton = { TextButton(onClick = { writeOff = null }) { Text("Cancel") } })
    }
}

@Composable
private fun History(rows: List<Triple<String, String, String>>) {
    if (rows.isEmpty()) return
    Spacer(Modifier.height(6.dp))
    rows.forEach { (date, what, amt) -> StatRow(what, amt, sub = date) }
}

@Composable
private fun LendDialog(
    person: AccountView?,
    payAccounts: List<AccountEntity>,
    existingNames: List<AccountEntity>,
    onDismiss: () -> Unit,
    onSave: (String, Long?, Long, Long, LocalDate, LocalDate?, String) -> Unit,
) {
    var name by remember { mutableStateOf(person?.account?.name ?: "") }
    var amount by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(payAccounts.firstOrNull { it.type == AccountType.CASH } ?: payAccounts.firstOrNull()) }
    var date by remember { mutableStateOf(Dates.today()) }
    var hasDue by remember { mutableStateOf(true) }
    var due by remember { mutableStateOf(Dates.today().plusDays(14)) }
    var note by remember { mutableStateOf("") }
    val match = person?.account ?: existingNames.firstOrNull { it.name.equals(name.trim(), ignoreCase = true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (person != null) "Lend more to ${person.account.name}" else "Lend money") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (person == null) TextInput("Who did you lend to?", name, { name = it })
                MoneyField("Amount (LKR)", amount, { amount = it })
                Picker("Given from", payAccounts, from, AccountEntity::name, { from = it })
                DateField("Date given", date, { date = it })
                SwitchRow("They promised a repayment date", hasDue, { hasDue = it })
                if (hasDue) DateField("Promised to repay on", due, { due = it })
                TextInput("Note (optional)", note, { note = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = Money.parse(amount); val f = from
                if (a != null && a > 0 && f != null && name.isNotBlank()) {
                    onSave(name.trim(), match?.id, a, f.id, date, if (hasDue) due else null, note.trim()); onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RepayDialog(p: AccountView, payAccounts: List<AccountEntity>, onDismiss: () -> Unit, onSave: (Long, Long, LocalDate) -> Unit) {
    var amount by remember { mutableStateOf(Money.plain(p.balance)) }
    var to by remember { mutableStateOf(payAccounts.firstOrNull { it.type == AccountType.CASH } ?: payAccounts.firstOrNull()) }
    var date by remember { mutableStateOf(Dates.today()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${p.account.name} paid you back") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField("Amount received (LKR)", amount, { amount = it })
                Text("Still owed: ${Money.format(p.balance)}. Enter less for a part payment.", style = MaterialTheme.typography.bodySmall)
                Picker("Received into", payAccounts, to, AccountEntity::name, { to = it })
                DateField("Date", date, { date = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val a = Money.parse(amount); val t = to
                if (a != null && a > 0 && t != null) { onSave(a, t.id, date); onDismiss() }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

