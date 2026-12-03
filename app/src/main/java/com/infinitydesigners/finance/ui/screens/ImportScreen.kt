package com.infinitydesigners.finance.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.backup.Csv
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.core.TxnType
import com.infinitydesigners.finance.data.AccountEntity
import com.infinitydesigners.finance.data.AccountType
import com.infinitydesigners.finance.data.CategoryEntity
import com.infinitydesigners.finance.data.CategoryKind
import com.infinitydesigners.finance.data.TxnEntity
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.theme.Brand
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormats = listOf("dd/MM/yyyy", "yyyy-MM-dd", "dd-MM-yyyy", "MM/dd/yyyy", "dd.MM.yyyy", "dd MMM yyyy", "dd-MMM-yyyy", "dd-MMM-yy", "d/M/yyyy")

private val keywordCategories = listOf(
    listOf("ATM", "CASH WITHDRAWAL", "CASH WDL") to "__CASH__",
    listOf("FUEL", "LIOC", "CEYPETCO", "FILLING") to "Fuel",
    listOf("KEELLS", "CARGILLS", "ARPICO", "GLOMARK", "SPAR", "LAUGFS SUPER", "FOOD CITY") to "Groceries",
    listOf("PICKME FOOD", "UBER EATS", "KFC", "PIZZA", "BURGER", "RESTAURANT", "CAFE", "BAKERY") to "Restaurants and takeaway",
    listOf("UBER", "PICKME", "TAXI") to "Transport",
    listOf("DIALOG", "MOBITEL", "HUTCH", "AIRTEL", "RELOAD") to "Mobile reloads",
    listOf("SLT", "FIBRE", "BROADBAND") to "Internet",
    listOf("CEB", "LECO", "ELECTRICITY") to "Electricity",
    listOf("NWSDB", "WATER BOARD") to "Water",
    listOf("OPENAI", "CHATGPT", "ANTHROPIC", "CLAUDE", "GOOGLE", "NETFLIX", "SPOTIFY", "ADOBE", "CANVA") to "Software subscriptions",
    listOf("PHARMACY", "HOSPITAL", "OSU", "CHANNEL", "MEDICAL", "HEALTHGUARD") to "Healthcare",
    listOf("CHARGE", "FEE", "COMMISSION", "SMS ALERT", "STAMP DUTY") to "Bank charges",
    listOf("GYM", "FITNESS") to "Gym and fitness",
    listOf("DARAZ", "AMAZON", "ALIEXPRESS") to "Electronics",
)

private data class ImportRow(
    val date: LocalDate, val desc: String, val amount: Long, val credit: Boolean, val ref: String,
    var include: Boolean, var type: String, var categoryId: Long?, val duplicate: Boolean,
)

@Composable
fun ImportScreen(vm: MainViewModel, nav: NavHostController) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val txns by vm.txns.collectAsStateWithLifecycle()
    var table by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    var hasHeader by remember { mutableStateOf(true) }
    var colDate by remember { mutableStateOf(0) }
    var colEff by remember { mutableStateOf(-1) }
    var colDesc by remember { mutableStateOf(1) }
    var colDebit by remember { mutableStateOf(2) }
    var colCredit by remember { mutableStateOf(3) }
    var colRef by remember { mutableStateOf(-1) }
    var fmt by remember { mutableStateOf(dateFormats[0]) }
    var account by remember { mutableStateOf<AccountEntity?>(null) }
    val rows = remember { mutableStateListOf<ImportRow>() }
    var reviewing by remember { mutableStateOf(false) }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } }.getOrNull() }
            table = if (text == null) emptyList() else Csv.parse(text.removePrefix("﻿"))
            if (table.isNotEmpty()) autoMap(table.first()).let { m ->
                colDate = m[0]; colEff = m[1]; colDesc = m[2]; colDebit = m[3]; colCredit = m[4]; colRef = m[5]
            }
            reviewing = false; rows.clear()
        }
    }

    val headers = table.firstOrNull()?.mapIndexed { i, h -> if (hasHeader) "${i + 1}: $h" else "Column ${i + 1}" } ?: emptyList()
    val colOptions = listOf(-1) + headers.indices.toList()
    fun colLabel(i: Int) = if (i < 0) "— none —" else headers.getOrNull(i) ?: "Column ${i + 1}"
    val expCats = cats.filter { it.kind == CategoryKind.EXPENSE && !it.archived }
    val incCats = cats.filter { it.kind == CategoryKind.INCOME && !it.archived }
    val cashAccount = accounts.firstOrNull { it.type == AccountType.CASH }

    fun buildRows() {
        val f = DateTimeFormatter.ofPattern(fmt, Locale.ENGLISH)
        val acc = account ?: return
        rows.clear()
        val data = if (hasHeader) table.drop(1) else table
        for (r in data) {
            val date = runCatching { LocalDate.parse(r.getOrNull(colDate)?.trim() ?: "", f) }.getOrNull() ?: continue
            val desc = r.getOrNull(colDesc)?.trim().orEmpty()
            val debit = r.getOrNull(colDebit)?.let { Money.parse(it.replace("(", "").replace(")", "").replace("-", "")) } ?: 0L
            val credit = if (colCredit >= 0) r.getOrNull(colCredit)?.let { Money.parse(it.replace("-", "")) } ?: 0L else 0L
            val isCredit = credit > 0 && debit == 0L
            val amount = if (isCredit) credit else debit
            if (amount <= 0) continue
            val ref = if (colRef >= 0) r.getOrNull(colRef)?.trim().orEmpty() else ""
            val up = desc.uppercase()
            val match = keywordCategories.firstOrNull { (keys, _) -> keys.any { up.contains(it) } }?.second
            val past = txns.firstOrNull { it.merchant.equals(desc, true) && it.categoryId != null }
            val type = when {
                isCredit && (up.contains("REVERSAL") || up.contains("REFUND")) -> TxnType.REFUND
                isCredit -> TxnType.INCOME
                match == "__CASH__" -> TxnType.TRANSFER
                else -> TxnType.EXPENSE
            }
            val catId = when (type) {
                TxnType.INCOME -> incCats.firstOrNull { (up.contains("FIVERR") && it.name == "Fiverr income") || (up.contains("INTEREST") && it.name == "Bank savings interest") }?.id
                TxnType.TRANSFER -> null
                else -> past?.categoryId ?: expCats.firstOrNull { it.name == match }?.id
            }
            val refKey = if (ref.isNotBlank()) "ref:$ref" else null
            val dup = (refKey != null && txns.any { it.importRef == refKey }) ||
                txns.any { it.epochDay == date.toEpochDay() && it.amount == amount && (it.accountId == acc.id || it.toAccountId == acc.id) }
            rows += ImportRow(date, desc, amount, isCredit, ref, !dup, type, catId, dup)
        }
        reviewing = true
    }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Spacer(Modifier.height(8.dp))
            Text("Statements are read on this phone only. Nothing is uploaded. Every row is reviewed before import.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            Button(onClick = { pick.launch(arrayOf("text/*", "text/csv", "application/vnd.ms-excel", "application/octet-stream")) }) { Text("Choose CSV statement") }
        }
        if (table.isNotEmpty() && !reviewing) item {
            SectionCard(title = "Column mapping · ${table.size} rows") {
                SwitchRow("First row is a header", hasHeader, { hasHeader = it })
                Picker("Account this statement belongs to", accounts.filter { !it.archived }, account, AccountEntity::name, { account = it })
                Picker("Posting date", colOptions.drop(1), colDate, ::colLabel, { colDate = it })
                Picker("Effective date (optional)", colOptions, colEff, ::colLabel, { colEff = it })
                Picker("Description", colOptions.drop(1), colDesc, ::colLabel, { colDesc = it })
                Picker("Debit (money out)", colOptions.drop(1), colDebit, ::colLabel, { colDebit = it })
                Picker("Credit (money in)", colOptions, colCredit, ::colLabel, { colCredit = it })
                Picker("Transaction reference (optional)", colOptions, colRef, ::colLabel, { colRef = it })
                Picker("Date format", dateFormats, fmt, { it }, { fmt = it })
                table.drop(if (hasHeader) 1 else 0).firstOrNull()?.let { Text("Sample: " + it.joinToString(" | "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                Spacer(Modifier.height(8.dp))
                Button(enabled = account != null, onClick = { buildRows() }) { Text("Review transactions") }
            }
        }
        if (reviewing) {
            item {
                Text("${rows.count { it.include }} of ${rows.size} selected · ${rows.count { it.duplicate }} possible duplicates (unticked)",
                    style = MaterialTheme.typography.titleSmall)
                Text("ATM withdrawals are suggested as transfers to your cash wallet, not expenses. Change any row's type by tapping it.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            itemsIndexed(rows) { i, r ->
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(r.include, { rows[i] = r.copy(include = it) })
                        Column(Modifier.weight(1f)) {
                            Text(r.desc.ifBlank { "(no description)" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(Dates.fmt(r.date) + (if (r.duplicate) " · possible duplicate" else ""), style = MaterialTheme.typography.bodySmall,
                                color = if (r.duplicate) Brand.Orange else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text((if (r.credit) "+" else "−") + Money.format(r.amount), color = if (r.credit) Brand.Emerald else MaterialTheme.colorScheme.onSurface)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val types = if (r.credit) listOf(TxnType.INCOME, TxnType.REFUND, TxnType.TRANSFER) else listOf(TxnType.EXPENSE, TxnType.TRANSFER, TxnType.INVEST_OUT)
                        AssistChip(onClick = { rows[i] = r.copy(type = types[(types.indexOf(r.type) + 1) % types.size]) }, label = { Text(TxnType.label(r.type)) })
                        if (r.type == TxnType.EXPENSE || r.type == TxnType.INCOME || r.type == TxnType.REFUND) {
                            val list = if (r.type == TxnType.INCOME) incCats else expCats
                            Picker("Category", list, list.firstOrNull { it.id == r.categoryId }, CategoryEntity::name, { rows[i] = r.copy(categoryId = it.id) }, Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 12.dp)) {
                    OutlinedButton(onClick = { reviewing = false }) { Text("Back") }
                    Button(onClick = {
                        val acc = account
                        if (acc == null) { vm.toast("Choose the account first"); return@Button }
                        val selected = rows.filter { it.include }.toList()
                        vm.act("Imported ${selected.size} transactions") {
                            for (r in selected) {
                                val millis = Dates.millisOf(r.date)
                                val transferIn = r.type == TxnType.TRANSFER && r.credit
                                dao.insertTxn(TxnEntity(
                                    type = r.type, amount = r.amount, dateTime = millis, epochDay = r.date.toEpochDay(),
                                    accountId = if (transferIn) cashAccount?.id else acc.id,
                                    toAccountId = when { r.type == TxnType.TRANSFER && !r.credit -> cashAccount?.id; transferIn -> acc.id; else -> null },
                                    categoryId = r.categoryId, merchant = r.desc.take(80), notes = "Imported",
                                    importRef = if (r.ref.isNotBlank()) "ref:${r.ref}" else "imp:${r.date}:${r.amount}:${r.desc.hashCode()}",
                                ))
                            }
                        }
                        nav.popBackStack()
                    }) { Text("Import selected") }
                }
            }
        }
        item { Spacer(Modifier.height(40.dp)) }
    }
}

/** Guesses column indexes from header names: date, effective, description, debit, credit, reference. */
private fun autoMap(h: List<String>): IntArray {
    val l = h.map { it.lowercase() }
    fun find(vararg keys: String, default: Int) = l.indexOfFirst { c -> keys.any { c.contains(it) } }.let { if (it < 0) default else it }
    return intArrayOf(
        find("posting", "date", "txn date", default = 0), l.indexOfFirst { it.contains("value") || it.contains("effective") },
        find("description", "narration", "details", "particular", default = 1), find("debit", "withdraw", "dr", default = 2),
        find("credit", "deposit", "cr", default = 3), l.indexOfFirst { it.contains("ref") || it.contains("cheque") },
    )
}
