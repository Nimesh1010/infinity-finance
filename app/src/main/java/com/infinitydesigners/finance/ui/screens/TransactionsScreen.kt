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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Ledger
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.CategoryKind
import com.infinitydesigners.finance.data.TxnEntity
import com.infinitydesigners.finance.data.toEntry
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.ChipRow
import com.infinitydesigners.finance.ui.components.ConfirmDialog
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.components.money
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import java.time.YearMonth

private val txnFilters = listOf("All", "Expenses", "Income", "Transfers", "Emergency", "Business", "Compulsory")

@Composable
fun TransactionsScreen(vm: MainViewModel, nav: NavHostController) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var accountFilter by remember { mutableStateOf<AccountEntity?>(null) }
    val catMap = cats.associateBy { it.id }
    val accMap = accounts.associateBy { it.id }

    val shown = txns.filter { t ->
        val q = query.trim().lowercase()
        (q.isEmpty() || t.merchant.lowercase().contains(q) || t.notes.lowercase().contains(q) ||
            (t.categoryId?.let { catMap[it]?.name?.lowercase()?.contains(q) } == true) || Money.plain(t.amount).contains(q)) &&
            when (filter) {
                "Expenses" -> t.type == TxnType.EXPENSE || t.type == TxnType.REFUND
                "Income" -> t.type == TxnType.INCOME
                "Transfers" -> t.type == TxnType.TRANSFER || t.type == TxnType.INVEST_OUT || t.type == TxnType.INVEST_IN
                "Emergency" -> t.isEmergency
                "Business" -> t.isBusiness
                "Compulsory" -> t.occurrenceId != null
                else -> true
            } && (accountFilter == null || t.accountId == accountFilter?.id || t.toAccountId == accountFilter?.id)
    }
    val grouped = shown.groupBy { it.epochDay }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item {
            OutlinedTextField(query, { query = it }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                placeholder = { Text("Search merchant, category, amount") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            ChipRow(txnFilters, filter, { it }) { filter = it }
            Spacer(Modifier.height(4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AssistChip(onClick = { nav.go("add?type=INCOME") }, label = { Text("+ Income") })
                AssistChip(onClick = { nav.go("add?type=TRANSFER") }, label = { Text("+ Transfer") })
                AssistChip(onClick = { nav.go("accounts") }, label = { Text("Accounts") })
                AssistChip(onClick = { nav.go("import") }, label = { Text("Import") })
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                AssistChip(onClick = { nav.go("income") }, label = { Text("Income summary") })
                AssistChip(onClick = { nav.go("lending") }, label = { Text("Lent") })
                AssistChip(onClick = { nav.go("installments") }, label = { Text("Installments") })
            }
            Picker("Account filter", listOf<AccountEntity?>(null) + accounts, accountFilter, { it?.name ?: "All accounts" }, { accountFilter = it })
        }
        if (shown.isEmpty()) item { Text("No transactions yet. Tap + to record an expense.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp)) }
        grouped.forEach { (day, list) ->
            item(key = "h$day") {
                Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 4.dp)) {
                    Text(Dates.fmtDay(day), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text("Spent ${money(Ledger.spending(list.map { it.toEntry() }), false)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(list, key = { it.id }) { t -> TxnRow(t, catMap, accMap) { nav.go("add?id=${t.id}&type=${t.type}") } }
        }
        item { Spacer(Modifier.height(90.dp)) }
    }
}

@Composable
fun TxnRow(t: TxnEntity, cats: Map<Long, CategoryEntity>, accounts: Map<Long, AccountEntity>, onClick: () -> Unit) {
    val title = t.merchant.ifBlank { t.categoryId?.let { cats[it]?.name } ?: TxnType.label(t.type) }
    val sub = buildList {
        t.categoryId?.let { cats[it]?.name }?.let { add(it) }
        if (t.type == TxnType.TRANSFER) add("${t.accountId?.let { accounts[it]?.name }} → ${t.toAccountId?.let { accounts[it]?.name }}")
        else t.accountId?.let { accounts[it]?.name }?.let { add(it) }
        if (t.isEmergency) add("Emergency")
        if (t.occurrenceId != null) add("Compulsory")
        if (t.currency != "LKR") add("${t.currency} ${Money.plain(t.originalAmount)} @ ${Money.rateToString(t.fxRate)}")
    }.joinToString(" · ")
    val (sign, color) = when (t.type) {
        TxnType.INCOME, TxnType.REFUND -> "+" to Brand.Emerald
        TxnType.EXPENSE -> "−" to (if (t.isEmergency) Brand.Orange else Brand.Expense)
        TxnType.INVEST_OUT, TxnType.INVEST_IN -> "⇄ " to Brand.Blue
        else -> "⇄ " to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(sign + money(t.amount), color = color, fontWeight = FontWeight.Medium)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

// ------------------------------------------------------------------ accounts

@Composable
fun AccountsScreen(vm: MainViewModel) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<AccountEntity?>(null) }
    var reconcile by remember { mutableStateOf<Pair<AccountEntity, Long>?>(null) }
    val d = dash ?: return Loading()

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Accounts") {
            d.accounts.forEach { v ->
                Row(Modifier.fillMaxWidth().clickable { editing = v.account }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(v.account.name + if (v.account.archived) " (archived)" else "", style = MaterialTheme.typography.bodyLarge)
                        Text(AccountType.label(v.account.type) + (v.account.reconciledAt?.let { " · reconciled ${Dates.fmtMillis(it)}" } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(v.balance), color = if (v.balance < 0) Brand.Red else Color.Unspecified, fontWeight = FontWeight.Medium)
                        TextButton(onClick = { reconcile = v.account to v.balance }) { Text("Reconcile") }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            TextButton(onClick = { editing = AccountEntity(name = "", type = AccountType.BANK) }) { Text("+ Add account") }
        }
        Text("Fixed deposits and money market accounts are managed under Investments so they are never double counted. " +
            "Credit card and loan balances show as negative (amounts owed).",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        editing?.let { a -> AccountEditor(a, onSave = { vm.act("Saved") { dao.upsertAccount(it) }; editing = null }, onDismiss = { editing = null }) }
    }
    reconcile?.let { (a, bal) -> ReconcileDialog(vm, a, bal) { reconcile = null } }
}

@Composable
private fun AccountEditor(a: AccountEntity, onSave: (AccountEntity) -> Unit, onDismiss: () -> Unit) {
    var name by remember(a) { mutableStateOf(a.name) }
    var type by remember(a) { mutableStateOf(a.type) }
    var opening by remember(a) { mutableStateOf(Money.plain(kotlin.math.abs(a.openingBalance))) }
    var archived by remember(a) { mutableStateOf(a.archived) }
    SectionCard(title = if (a.id == 0L) "New account" else "Edit account") {
        TextInput("Name", name, { name = it })
        Spacer(Modifier.height(6.dp))
        Picker("Type", AccountType.ALL, type, AccountType::label, { type = it })
        Spacer(Modifier.height(6.dp))
        MoneyField(if (AccountType.isLiability(type)) "Opening amount owed" else "Opening balance", opening, { opening = it })
        SwitchRow("Archived", archived, { archived = it })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = name.isNotBlank(), onClick = {
                val o = Money.parse(opening) ?: 0L
                onSave(a.copy(name = name.trim(), type = type, openingBalance = if (AccountType.isLiability(type)) -o else o, archived = archived))
            }) { Text("Save") }
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    }
}

@Composable
private fun ReconcileDialog(vm: MainViewModel, a: AccountEntity, appBalance: Long, onDismiss: () -> Unit) {
    var actual by remember { mutableStateOf(Money.plain(appBalance)) }
    var adjust by remember { mutableStateOf(false) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reconcile ${a.name}") },
        text = {
            Column {
                Text("App balance: ${Money.format(appBalance)}")
                MoneyField("Actual balance from your bank / wallet", actual, { actual = it })
                val diff = (Money.parse(actual.replace("-", "")) ?: 0L) * (if (actual.trim().startsWith("-")) -1 else 1) - appBalance
                if (diff != 0L) {
                    Text("Difference: ${Money.format(diff)}", color = Brand.Orange)
                    SwitchRow("Adjust opening balance to match", adjust, { adjust = it }, sub = "No expense or income is recorded")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = (Money.parse(actual.replace("-", "")) ?: 0L) * (if (actual.trim().startsWith("-")) -1 else 1)
                val diff = target - appBalance
                vm.act("Reconciled") {
                    dao.upsertAccount(a.copy(
                        openingBalance = if (adjust) a.openingBalance + diff else a.openingBalance,
                        reconciledBalance = target, reconciledAt = System.currentTimeMillis(),
                    ))
                }
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

// ------------------------------------------------------------------ categories

@Composable
fun CategoriesScreen(vm: MainViewModel) {
    val cats by vm.categories.collectAsStateWithLifecycle()
    var kind by remember { mutableStateOf(CategoryKind.EXPENSE) }
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var name by remember(editing) { mutableStateOf(editing?.name ?: "") }
    var essential by remember(editing) { mutableStateOf(editing?.essentialDefault ?: false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ChipRow(listOf(CategoryKind.EXPENSE, CategoryKind.INCOME, CategoryKind.EMERGENCY), kind,
            { when (it) { CategoryKind.INCOME -> "Income"; CategoryKind.EMERGENCY -> "Emergency"; else -> "Expense" } }) { kind = it }
        editing?.let { c ->
            SectionCard(title = if (c.id == 0L) "New category" else "Rename / edit") {
                TextInput("Name", name, { name = it })
                SwitchRow("Essential by default", essential, { essential = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = name.isNotBlank(), onClick = {
                        vm.act("Saved") { dao.upsertCategory(c.copy(name = name.trim(), essentialDefault = essential)) }; editing = null
                    }) { Text("Save") }
                    if (c.id != 0L) OutlinedButton(onClick = {
                        vm.act(if (c.archived) "Restored" else "Archived") { dao.upsertCategory(c.copy(archived = !c.archived)) }; editing = null
                    }) { Text(if (c.archived) "Restore" else "Archive") }
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                }
            }
        }
        SectionCard(title = "Categories", action = { TextButton(onClick = { editing = CategoryEntity(name = "", kind = kind, sortOrder = 999) }) { Text("+ Add") } }) {
            cats.filter { it.kind == kind }.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { editing = c }.padding(vertical = 9.dp)) {
                    Text(c.name, Modifier.weight(1f), color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                    if (c.archived) Text("Archived", style = MaterialTheme.typography.labelSmall)
                    else if (c.essentialDefault) Text("Essential", style = MaterialTheme.typography.labelSmall, color = Brand.Emerald)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ income

@Composable
fun IncomeScreen(vm: MainViewModel, nav: NavHostController) {
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val catMap = cats.associateBy { it.id }; val accMap = accounts.associateBy { it.id }
    val ym = YearMonth.now(Money.ZONE)
    fun monthOf(m: YearMonth) = txns.filter { it.epochDay in m.atDay(1).toEpochDay()..m.atEndOfMonth().toEpochDay() }
    val months = (0L..11L).map { ym.minusMonths(it) }
    val net = months.map { m -> monthOf(m).filter { it.type == TxnType.INCOME }.sumOf { it.amount } }
    val gross = months.map { m -> monthOf(m).filter { it.type == TxnType.INCOME }.sumOf { it.grossAmount ?: it.amount } }
    val exp = months.map { m -> Ledger.spending(monthOf(m).map { it.toEntry() }) }
    fun avg(n: Int) = net.drop(1).take(n).sum() / n

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Income · ${ym.format(Dates.MONTH)}") {
            StatRow("Gross income", money(gross[0]))
            StatRow("Net income", money(net[0]), bold = true)
            StatRow("Total expenses", money(exp[0]))
            StatRow("Net cash flow", money(net[0] - exp[0]), valueColor = if (net[0] >= exp[0]) Brand.Emerald else Brand.Red)
            StatRow("Previous month net income", money(net[1]))
        }
        SectionCard(title = "Averages (completed months)") {
            StatRow("3-month average", money(avg(3))); StatRow("6-month average", money(avg(6))); StatRow("12-month average", money(net.drop(1).sum() / 11))
        }
        SectionCard(title = "By source this month") {
            monthOf(ym).filter { it.type == TxnType.INCOME }.groupBy { it.categoryId }.forEach { (cid, l) ->
                StatRow(cid?.let { catMap[it]?.name } ?: "Uncategorised", money(l.sumOf { it.amount }))
            }
        }
        Button(onClick = { nav.go("add?type=INCOME") }, modifier = Modifier.fillMaxWidth()) { Text("Record income") }
        SectionCard(title = "Recent income") {
            txns.filter { it.type == TxnType.INCOME }.take(30).forEach { t -> TxnRow(t, catMap, accMap) { nav.go("add?id=${t.id}&type=INCOME") } }
        }
        Text("Income is tracked for cash flow only. Your spending limit stays fixed unless you change it.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ------------------------------------------------------------------ emergency

@Composable
fun EmergencyScreen(vm: MainViewModel, nav: NavHostController) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val d = dash ?: return Loading()
    val ym = YearMonth.from(d.date)
    val list = txns.filter { it.isEmergency && it.epochDay >= ym.atDay(1).toEpochDay() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Emergency expenses · ${ym.format(Dates.MONTH)}") {
            StatRow("Emergency spending", money(d.r.emergencyMonth), bold = true)
            StatRow("Emergency reserve", money(d.budget.emergencyReserve))
            StatRow("Reserve remaining", money(d.r.reserveRemaining), valueColor = if (d.budget.emergencyReserve > 0 && d.r.reserveRemaining == 0L) Brand.Red else Color.Unspecified)
            StatRow("Actual total spending", money(d.r.monthSpent))
            StatRow("Normal spending (excl. emergencies)", money(d.normalSpentMonth))
            Text("Emergencies always count in the official budget and balances. They are excluded only from discipline scores and the optional report filter.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        OutlinedButton(onClick = { nav.go("budgetSettings") }) { Text("Set emergency reserve") }
        SectionCard(title = "This month") {
            if (list.isEmpty()) Text("No emergency expenses.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            list.forEach { t -> TxnRow(t, cats.associateBy { it.id }, accounts.associateBy { it.id }) { nav.go("add?id=${t.id}") } }
        }
    }
}

