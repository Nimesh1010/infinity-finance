package com.infinitydesigners.finance.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.CategoryKind
import com.infinitydesigners.finance.data.TxnEntity
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.ConfirmDialog
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import java.time.LocalDate
import java.time.LocalTime

private val typeOptions = listOf(TxnType.EXPENSE, TxnType.INCOME, TxnType.TRANSFER, TxnType.REFUND)

@Composable
fun AddTransactionScreen(vm: MainViewModel, nav: NavHostController, initialType: String, editId: Long, preAmount: String, preDesc: String) {
    val context = LocalContext.current
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val rates by vm.rates.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    var type by remember { mutableStateOf(if (initialType in typeOptions) initialType else TxnType.EXPENSE) }
    var amount by remember { mutableStateOf(preAmount) }
    var currency by remember { mutableStateOf("LKR") }
    var rateText by remember { mutableStateOf("") }
    var actualCharged by remember { mutableStateOf("") }
    var categoryId by remember { mutableStateOf<Long?>(null) }
    var date by remember { mutableStateOf(Dates.today()) }
    var time by remember { mutableStateOf(LocalTime.now(Money.ZONE).withSecond(0).withNano(0)) }
    var accountId by remember { mutableStateOf<Long?>(null) }
    var toAccountId by remember { mutableStateOf<Long?>(null) }
    var merchant by remember { mutableStateOf(preDesc) }
    var notes by remember { mutableStateOf("") }
    var receipt by remember { mutableStateOf<String?>(null) }
    var business by remember { mutableStateOf(false) }
    var essential by remember { mutableStateOf(false) }
    var emergency by remember { mutableStateOf(false) }
    var alreadyDeducted by remember { mutableStateOf(false) }
    var grossText by remember { mutableStateOf("") }
    var platformFee by remember { mutableStateOf("") }
    var withdrawalFee by remember { mutableStateOf("") }
    var linkedId by remember { mutableStateOf<Long?>(null) }
    var existing by remember { mutableStateOf<TxnEntity?>(null) }
    var loaded by remember { mutableStateOf(false) }
    var overDialog by remember { mutableStateOf(false) }
    var deleteDialog by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(editId, txns, accounts) {
        if (loaded) return@LaunchedEffect
        if (editId != 0L) {
            val t = txns.firstOrNull { it.id == editId } ?: return@LaunchedEffect
            existing = t; type = t.type; currency = t.currency
            amount = Money.plain(if (t.currency == "LKR") t.amount else t.originalAmount)
            if (t.currency != "LKR") { rateText = Money.rateToString(t.fxRate); actualCharged = Money.plain(t.amount) }
            categoryId = t.categoryId; accountId = t.accountId; toAccountId = t.toAccountId
            val dt = Dates.toLocalDateTime(t.dateTime); date = dt.toLocalDate(); time = dt.toLocalTime()
            merchant = t.merchant; notes = t.notes; receipt = t.receiptUri; business = t.isBusiness
            essential = t.isEssential; emergency = t.isEmergency; linkedId = t.linkedTxnId
            alreadyDeducted = t.type == TxnType.EXPENSE && t.accountId == null
            if (t.type == TxnType.INCOME && t.grossAmount != null) { grossText = Money.plain(t.grossAmount); platformFee = Money.plain(t.feeAmount) }
            loaded = true
        } else if (accounts.isNotEmpty()) {
            val recent = txns.firstOrNull { it.type == type }
            accountId = settings?.defaultAccountId ?: recent?.accountId ?: accounts.first().id
            if (preDesc.isNotBlank()) txns.firstOrNull { it.merchant == preDesc }?.let { categoryId = it.categoryId; accountId = it.accountId ?: accountId; essential = it.isEssential }
            loaded = true
            runCatching { focus.requestFocus() }
        }
    }

    val pickReceipt = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            receipt = uri.toString()
        }
    }

    val latestRate = rates.firstOrNull { it.currency == currency }?.rate
    val rate = if (currency == "LKR") Money.RATE_SCALE else (Money.parseRate(rateText) ?: latestRate ?: 0L)
    val original = Money.parse(amount) ?: 0L
    val s = settings
    val computedLkr = if (currency == "LKR") original else Money.convertWithFees(original, rate, s?.fxFeePct ?: 0, s?.cardMarkupPct ?: 0)
    val incomeFees = (Money.parse(platformFee) ?: 0L) + (Money.parse(withdrawalFee) ?: 0L)
    val finalLkr = when {
        currency != "LKR" && Money.parse(actualCharged) != null -> Money.parse(actualCharged)!!
        type == TxnType.INCOME && incomeFees > 0 -> computedLkr - incomeFees
        else -> computedLkr
    }

    val catKind = when { type == TxnType.INCOME -> CategoryKind.INCOME; emergency -> CategoryKind.EMERGENCY; else -> CategoryKind.EXPENSE }
    val catList = cats.filter { it.kind == catKind && !it.archived }
    val activeAccounts = accounts.filter { !it.archived && (type == TxnType.TRANSFER || it.type != AccountType.LENT) }
    val recentMerchants = txns.asSequence().filter { it.type == type && it.merchant.isNotBlank() }.map { it.merchant }.distinct().take(8).toList()

    fun build(asEmergency: Boolean = emergency): TxnEntity {
        val dt = Dates.millisOf(date, time.hour, time.minute)
        val gross = if (type == TxnType.INCOME && incomeFees > 0) computedLkr else null
        return TxnEntity(
            id = existing?.id ?: 0, type = type, amount = finalLkr, currency = currency, originalAmount = original,
            fxRate = rate, feeAmount = if (type == TxnType.INCOME) incomeFees else maxOf(0L, finalLkr - Money.convert(original, rate)),
            grossAmount = gross, dateTime = dt, epochDay = date.toEpochDay(), accountId = if (alreadyDeducted && type == TxnType.EXPENSE) null else accountId,
            toAccountId = if (type == TxnType.TRANSFER) toAccountId else existing?.toAccountId,
            principalPart = existing?.principalPart, investmentId = existing?.investmentId,
            categoryId = if (type == TxnType.TRANSFER) null else categoryId, merchant = merchant.trim(), notes = notes.trim(),
            receiptUri = receipt, isBusiness = business, isEssential = essential || asEmergency, isEmergency = asEmergency,
            emergencyType = if (asEmergency) catList.firstOrNull { it.id == categoryId }?.name else null,
            linkedTxnId = if (type == TxnType.REFUND) linkedId else null, occurrenceId = existing?.occurrenceId,
            importRef = existing?.importRef, createdAt = existing?.createdAt ?: System.currentTimeMillis(),
        )
    }

    fun save(t: TxnEntity) {
        vm.act(if (existing == null) "Saved" else "Updated") { saveTxn(t) }
        nav.popBackStack()
    }

    val valid = finalLkr > 0 && (accountId != null || (alreadyDeducted && type == TxnType.EXPENSE)) && (type != TxnType.TRANSFER || (toAccountId != null && toAccountId != accountId))

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            typeOptions.forEachIndexed { i, t ->
                SegmentedButton(selected = type == t, onClick = { type = t; categoryId = null },
                    shape = SegmentedButtonDefaults.itemShape(i, typeOptions.size)) { Text(TxnType.label(t), maxLines = 1) }
            }
        }

        OutlinedTextField(
            value = amount, onValueChange = { v -> amount = v.filter { it.isDigit() || it == '.' || it == ',' } },
            label = { Text(if (currency == "LKR") "Amount (LKR)" else "Amount ($currency)") },
            textStyle = MaterialTheme.typography.headlineMedium.copy(fontSize = 30.sp), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )

        val currencies = (listOf("LKR") + rates.map { it.currency }).distinct()
        Picker("Currency", currencies, currency, { it }, { currency = it; rateText = "" })
        if (currency != "LKR") SectionCard(title = "Currency conversion") {
            MoneyField("Rate (LKR per $currency)", rateText.ifEmpty { latestRate?.let { Money.rateToString(it) } ?: "" }, { rateText = it })
            Spacer(Modifier.height(6.dp))
            MoneyField("Actual charged amount (LKR, optional override)", actualCharged, { actualCharged = it })
            StatRow("Converted incl. fees/markup", Money.format(computedLkr))
            StatRow("Recorded LKR amount", Money.format(finalLkr), bold = true)
            Text("The rate and LKR amount are frozen on this transaction; later rate changes will not alter it.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (type == TxnType.EXPENSE) SwitchRow("Emergency expense", emergency, { emergency = it; categoryId = null },
            sub = "Counts towards daily and monthly totals; uses the emergency reserve first")

        if (type != TxnType.TRANSFER) Picker("Category", catList, catList.firstOrNull { it.id == categoryId }, CategoryEntity::name, {
            categoryId = it.id; if (it.essentialDefault) essential = true
        })

        if (type == TxnType.EXPENSE) SwitchRow(
            "Already paid before I entered my balances", alreadyDeducted, { alreadyDeducted = it },
            sub = if (alreadyDeducted) "Counts in the budget only — wallet and bank balances stay the same"
            else "Turn on for old payments, so they aren't taken from your balances again")
        if (!(type == TxnType.EXPENSE && alreadyDeducted)) Picker(if (type == TxnType.TRANSFER) "From account" else "Account / payment method", activeAccounts,
            activeAccounts.firstOrNull { it.id == accountId }, { a: AccountEntity -> a.name + " · " + AccountType.label(a.type) }, { accountId = it.id })
        if (type == TxnType.TRANSFER) {
            Picker("To account", activeAccounts.filter { it.id != accountId }, activeAccounts.firstOrNull { it.id == toAccountId },
                { a: AccountEntity -> a.name + " · " + AccountType.label(a.type) }, { toAccountId = it.id })
            Text("Transfers (ATM withdrawals, card bill payments, moving money between your accounts) are never counted as spending.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (type == TxnType.REFUND) {
            val expenses = txns.filter { it.type == TxnType.EXPENSE }.take(60)
            Picker("Original transaction (optional)", expenses, expenses.firstOrNull { it.id == linkedId },
                { t: TxnEntity -> "${Dates.fmtDay(t.epochDay)} · ${t.merchant.ifBlank { "Expense" }} · ${Money.format(t.amount)}" },
                { linkedId = it.id; categoryId = it.categoryId; if (merchant.isBlank()) merchant = it.merchant; emergency = it.isEmergency })
        }
        if (type == TxnType.INCOME) SectionCard(title = "Fees (optional)") {
            MoneyField("Platform fee (LKR)", platformFee, { platformFee = it })
            Spacer(Modifier.height(6.dp))
            MoneyField("Withdrawal / bank fee (LKR)", withdrawalFee, { withdrawalFee = it })
            StatRow("Gross", Money.format(computedLkr)); StatRow("Net received", Money.format(finalLkr), bold = true)
            Text("Income never raises your spending limit.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        TextInput(if (type == TxnType.INCOME) "Source / client" else "Description or merchant", merchant, { merchant = it })
        if (recentMerchants.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            recentMerchants.forEach { m ->
                AssistChip(onClick = {
                    merchant = m
                    txns.firstOrNull { it.merchant == m && it.type == type }?.let { categoryId = it.categoryId; essential = it.isEssential; business = it.isBusiness }
                }, label = { Text(m) })
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DateField("Date", date, { date = it }, Modifier.weight(1f))
            OutlinedTextField(
                value = "%02d:%02d".format(time.hour, time.minute),
                onValueChange = { v -> runCatching { LocalTime.parse(v.padStart(5, '0')) }.getOrNull()?.let { time = it } },
                label = { Text("Time") }, singleLine = true, modifier = Modifier.weight(0.6f),
            )
        }

        if (type == TxnType.EXPENSE || type == TxnType.INCOME) {
            SwitchRow("Business", business, { business = it }, sub = if (business) "Business" else "Personal")
        }
        if (type == TxnType.EXPENSE) SwitchRow("Essential", essential, { essential = it }, sub = if (essential) "Essential" else "Discretionary")

        TextInput("Notes (optional)", notes, { notes = it }, singleLine = false)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickReceipt.launch(arrayOf("image/*")) }) { Text(if (receipt == null) "Attach receipt photo" else "Change receipt") }
            if (receipt != null) TextButton(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(receipt)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
            }) { Text("View") }
        }

        Button(
            enabled = valid,
            onClick = {
                val d = dash
                val isToday = date == Dates.today()
                if (type == TxnType.EXPENSE && !emergency && !alreadyDeducted && isToday && d != null && existing == null &&
                    d.r.todayCounted + finalLkr > d.allowance) overDialog = true
                else save(build())
            },
            modifier = Modifier.fillMaxWidth().height(54.dp),
        ) { Text(if (existing == null) "Save" else "Update") }

        if (existing != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { vm.act("Duplicated") { duplicateTxn(editId) }; nav.popBackStack() }, modifier = Modifier.weight(1f)) { Text("Duplicate") }
            OutlinedButton(onClick = { deleteDialog = true }, modifier = Modifier.weight(1f)) { Text("Delete") }
        }
        if (existing?.occurrenceId != null) Text("Linked to a compulsory payment. Deleting it marks the payment unpaid again.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(40.dp))
    }

    if (overDialog) {
        val d = dash
        val over = if (d == null) 0L else d.r.todayCounted + finalLkr - d.allowance
        AlertDialog(
            onDismissRequest = { overDialog = false },
            title = { Text("This exceeds today's limit") },
            text = {
                Column {
                    Text("Saving this expense puts you ${Money.format(over)} over today's allowance of ${Money.format(d?.allowance ?: 0L)}.")
                    Spacer(Modifier.height(6.dp))
                    Text("Your remaining monthly allowance will fall to ${Money.format(maxOf(0L, (d?.r?.monthRemaining ?: 0L) - finalLkr))}.")
                }
            },
            confirmButton = {
                Column(horizontalAlignment = androidx.compose.ui.Alignment.End) {
                    TextButton(onClick = { overDialog = false; save(build()) }) { Text("Save expense anyway") }
                    TextButton(onClick = { overDialog = false; save(build(asEmergency = true)) }) { Text("Mark as emergency expense") }
                    TextButton(onClick = { overDialog = false }) { Text("Cancel transaction") }
                }
            },
        )
    }
    if (deleteDialog) ConfirmDialog("Delete transaction?", "Balances and budgets will be recalculated.", "Delete",
        onConfirm = { vm.act("Deleted") { deleteTxn(editId) }; nav.popBackStack() }, onDismiss = { deleteDialog = false })
}

