package com.infinitydesigners.finance.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.CategoryKind
import com.infinitydesigners.finance.data.InstallmentView
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.MiniStat
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.ProgressLine
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.LocalDate

/** Card purchases split into monthly installments. Each installment counts in the month it is charged. */
@Composable
fun InstallmentsScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<InstallmentView?>(null) }
    val d = dash ?: return Loading()
    val active = d.installments.filter { !it.finished }
    val done = d.installments.filter { it.finished }
    val today = d.date.toEpochDay()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MiniStat("Still to pay", money(active.sumOf { it.remaining }, false), Modifier.weight(1f), Brand.Expense)
            MiniStat("Per month now", money(active.sumOf { it.nextDue?.expectedAmount ?: 0L }, false), Modifier.weight(1f))
        }
        Button(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().height(50.dp)) { Text("+ New installment plan") }
        Text("Don't add the full purchase as an expense. Each month's installment is added to that month's budget when you tap Mark paid, and the amount still unpaid counts as money you owe.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (active.isEmpty()) Text("No active installment plans.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        active.forEach { p ->
            SectionCard(title = p.commitment.name) {
                Text("${p.paidCount} of ${p.months} paid · ${money(p.remaining, false)} left",
                    style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                ProgressLine(p.paidCount.toFloat() / p.months, Brand.Emerald)
                Spacer(Modifier.height(6.dp))
                StatRow("Total price", money(p.total))
                StatRow("Monthly installment", money(p.commitment.amount))
                p.nextDue?.let { n ->
                    StatRow("Next installment", money(n.expectedAmount), sub = (if (n.dueEpochDay < today) "Overdue · " else "Due ") + Dates.fmtDay(n.dueEpochDay),
                        valueColor = if (n.dueEpochDay < today) Brand.Red else androidx.compose.ui.graphics.Color.Unspecified)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { nav.go("budget") }) { Text("Mark paid in Budget") }
                    TextButton(onClick = { deleting = p }) { Text("Delete", color = Brand.Critical) }
                }
            }
        }
        if (done.isNotEmpty()) SectionCard(title = "Completed") {
            done.forEach { StatRow(it.commitment.name, "Paid off", sub = money(it.total, false), valueColor = Brand.Emerald) }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (adding) NewPlanDialog(
        cards = d.accounts.map { it.account }.filter { !it.archived && it.type != AccountType.LENT }
            .sortedBy { if (it.type == AccountType.CREDIT_CARD) 0 else 1 },
        cats = cats.filter { it.kind == CategoryKind.EXPENSE && !it.archived },
        onDismiss = { adding = false },
    ) { name, total, months, first, card, cat ->
        vm.act("Plan added: $months × ${Money.format(Money.divide(total, months.toLong()), decimals = false)}") {
            createInstallmentPlan(name, total, months, first, card, cat)
        }
    }
    deleting?.let { p ->
        AlertDialog(onDismissRequest = { deleting = null }, title = { Text("Delete ${p.commitment.name}?") },
            text = { Text("Future installments are removed. Installments already paid stay in your history.") },
            confirmButton = { TextButton(onClick = { vm.act("Deleted") { deleteCommitment(p.commitment.id) }; deleting = null }) { Text("Delete", color = Brand.Critical) } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } })
    }
}

@Composable
private fun NewPlanDialog(
    cards: List<AccountEntity>,
    cats: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (String, Long, Int, LocalDate, Long?, Long?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var total by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("6") }
    var first by remember { mutableStateOf(Dates.today().plusMonths(1)) }
    var card by remember { mutableStateOf(cards.firstOrNull()) }
    var cat by remember { mutableStateOf<CategoryEntity?>(null) }
    val t = Money.parse(total); val m = months.toIntOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New installment plan") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput("What did you buy?", name, { name = it })
                MoneyField("Full price (LKR)", total, { total = it })
                TextInput("Number of monthly installments", months, { months = it.filter(Char::isDigit).take(3) }, number = true)
                if (t != null && m != null && m > 0) Text("= ${Money.format(Money.divide(t, m.toLong()))} per month", color = Brand.Gold)
                DateField("First installment date", first, { first = it })
                Picker("Card / account", cards, card, AccountEntity::name, { card = it })
                Picker("Category", cats, cat, CategoryEntity::name, { cat = it })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (name.isNotBlank() && t != null && t > 0 && m != null && m in 1..120) {
                    onSave(name, t, m, first, card?.id, cat?.id); onDismiss()
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
