package com.infinitydesigners.finance.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.infinitydesigners.finance.FinanceApp
import com.infinitydesigners.finance.MainActivity
import com.infinitydesigners.finance.backup.BackupManager
import com.infinitydesigners.finance.core.Dates
import com.infinitydesigners.finance.core.Money
import com.infinitydesigners.finance.data.AppSettings
import com.infinitydesigners.finance.data.AppSettings.K
import com.infinitydesigners.finance.data.FdPresetEntity
import com.infinitydesigners.finance.notify.Channels
import com.infinitydesigners.finance.notify.Notifier
import com.infinitydesigners.finance.notify.Scheduler
import com.infinitydesigners.finance.ui.MainViewModel
import com.infinitydesigners.finance.ui.components.ChipRow
import com.infinitydesigners.finance.ui.components.DateField
import com.infinitydesigners.finance.ui.components.Dot
import com.infinitydesigners.finance.ui.components.MoneyField
import com.infinitydesigners.finance.ui.components.Picker
import com.infinitydesigners.finance.ui.components.SectionCard
import com.infinitydesigners.finance.ui.components.StatRow
import com.infinitydesigners.finance.ui.components.SwitchRow
import com.infinitydesigners.finance.ui.components.TextInput
import com.infinitydesigners.finance.ui.go
import com.infinitydesigners.finance.ui.theme.Brand
import com.infinitydesigners.finance.core.AlertLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess

@Composable
fun SettingsScreen(vm: MainViewModel, nav: NavHostController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return Loading()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "General") {
            listOf(
                "Budget, daily modes & alert thresholds" to "budgetSettings",
                "Accounts & reconciliation" to "accounts",
                "Categories" to "categories",
                "Exchange rates & FD presets" to "rates",
                "Notifications & reminders" to "notifications",
                "Alert history" to "alerts",
                "Privacy & security" to "security",
                "Backup, export & restore" to "backup",
                "Import bank statement (CSV)" to "import",
                "Money lent to others" to "lending",
                "Card installment plans" to "installments",
            ).forEach { (label, route) ->
                Text(label, Modifier.fillMaxWidth().clickable { nav.go(route) }.padding(vertical = 13.dp), style = MaterialTheme.typography.bodyLarge)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
        SectionCard(title = "Appearance") {
            ChipRow(listOf("DARK", "LIGHT", "SYSTEM"), s.theme, { it.lowercase().replaceFirstChar { c -> c.uppercase() } }) { vm.setSetting(K.THEME, it) }
        }
        ResetCard(vm)
        Text("Infinity Finance v1.0 · works fully offline · no ads, trackers or analytics. Never enter banking passwords, card PINs or OTPs here.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun minutesText(m: Int) = "%02d:%02d".format(m / 60, m % 60)
private fun parseMinutes(t: String): Int? = t.split(":").takeIf { it.size == 2 }?.let { p ->
    val h = p[0].toIntOrNull(); val mm = p[1].toIntOrNull()
    if (h != null && mm != null && h in 0..23 && mm in 0..59) h * 60 + mm else null
}

@Composable
fun NotificationSettingsScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val s = settings ?: return Loading()
    var morning by remember { mutableStateOf(minutesText(s.morningMinutes)) }
    var evening by remember { mutableStateOf(minutesText(s.eveningMinutes)) }
    var maturity by remember { mutableStateOf(s.maturityReminderDays) }
    fun set(k: String, v: Boolean) = vm.setSetting(k, v.toString())
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!Notifier.canNotify(context)) SectionCard {
            Text("Notifications are turned off for Infinity Finance.", color = Brand.Orange)
            TextButton(onClick = { openAppNotificationSettings(context) }) { Text("Open Android settings") }
        }
        SectionCard(title = "Budget alerts") {
            SwitchRow("Daily budget alerts", s.dailyAlerts, { set(K.DAILY_ALERTS_ON, it) }, sub = "Only when a threshold is crossed")
            SwitchRow("Monthly budget alerts", s.monthlyAlerts, { set(K.MONTHLY_ALERTS_ON, it) })
            SwitchRow("Vibrate on overspending", s.vibrate, { set(K.VIBRATE, it) })
            Text("Sounds per category can be changed in Android's notification settings.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { openAppNotificationSettings(context) }) { Text("Notification categories & sounds") }
        }
        SectionCard(title = "Daily reminders") {
            SwitchRow("Morning allowance", s.morningEnabled, { set(K.MORNING_ON, it) })
            TextInput("Morning time (HH:MM)", morning, { morning = it })
            SwitchRow("Evening summary", s.eveningEnabled, { set(K.EVENING_ON, it) })
            TextInput("Evening time (HH:MM)", evening, { evening = it })
            SwitchRow("Weekly summary (Mondays)", s.weeklyEnabled, { set(K.WEEKLY_ON, it) })
            SwitchRow("Monthly summary (1st of month)", s.monthlyEnabled, { set(K.MONTHLY_ON, it) })
            Button(onClick = {
                val m = parseMinutes(morning); val e = parseMinutes(evening)
                if (m == null || e == null) vm.toast("Use 24-hour HH:MM, e.g. 07:00")
                else vm.act("Times saved") {
                    putSetting(K.MORNING_AT, m.toString()); putSetting(K.EVENING_AT, e.toString())
                    Scheduler.scheduleNext(context)
                }
            }) { Text("Save times") }
            Text("Android may delay background reminders a little to save battery; they are delivered as close to these times as the system allows. " +
                "For best results, set Battery › Infinity Finance to \"Unrestricted\".", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = {
                runCatching { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))) }
            }) { Text("Open battery / app settings") }
        }
        SectionCard(title = "Payments & investments") {
            SwitchRow("Payment due reminders", s.paymentReminders, { set(K.PAYMENT_REM_ON, it) }, sub = "Days are set per commitment (default 7, 3, 1)")
            SwitchRow("Investment reminders", s.investmentReminders, { set(K.INV_REM_ON, it) })
            TextInput("Maturity reminder days before", maturity, { maturity = it.filter { c -> c.isDigit() || c == ',' } })
            OutlinedButton(onClick = { vm.setSetting(K.MATURITY_DAYS, maturity.ifBlank { "30,14,7,3,1" }) }) { Text("Save") }
        }
        OutlinedButton(onClick = {
            Notifier.show(context, Channels.DAILY_BUDGET, 4242, "Test notification", "Infinity Finance notifications are working.")
        }) { Text("Send test notification") }
    }
}

fun openAppNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
}

@Composable
fun SecurityScreen(vm: MainViewModel, activity: MainActivity) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val s = settings ?: return Loading()
    val secure = (activity.application as FinanceApp).secure
    var hasPin by remember { mutableStateOf(secure.hasPin()) }
    var pin by remember { mutableStateOf("") }
    val bio = remember { biometricAvailable(activity) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "App lock") {
            SwitchRow("Lock the app", s.lockEnabled, { on ->
                if (on && !bio && !hasPin) vm.toast("Set a PIN first (no fingerprint available)")
                else if (on && bio) showBiometric(activity, { vm.setSetting(K.LOCK_ON, "true") }) { vm.toast(it) }
                else vm.setSetting(K.LOCK_ON, on.toString())
            }, sub = if (bio) "Fingerprint" + (if (hasPin) " or PIN" else "") else if (hasPin) "PIN" else "Fingerprint not available")
            Picker("Lock after", listOf(0, 30, 60, 300, 900), s.lockTimeoutSec, { if (it == 0) "Immediately" else if (it < 60) "$it seconds" else "${it / 60} minutes" },
                { vm.setSetting(K.LOCK_TIMEOUT, it.toString()) })
        }
        SectionCard(title = "PIN") {
            OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text(if (hasPin) "New PIN (4–8 digits)" else "Set PIN (4–8 digits)") },
                visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = pin.length >= 4, onClick = { secure.setPin(pin); hasPin = true; pin = ""; vm.toast("PIN saved (encrypted with Android Keystore)") }) { Text("Save PIN") }
                if (hasPin) OutlinedButton(onClick = { secure.setPin(null); hasPin = false; vm.toast("PIN removed") }) { Text("Remove PIN") }
            }
        }
        SectionCard(title = "Privacy") {
            SwitchRow("Hide financial figures", s.hideValues, { vm.setSetting(K.HIDE_VALUES, it.toString()) }, sub = "Same as the eye button at the top")
            SwitchRow("Block screenshots & recent-apps preview", s.blockScreenshots, { vm.setSetting(K.BLOCK_SCREENSHOTS, it.toString()) })
        }
        Text("Data is stored only on this phone. The app has no internet permission, no ads, trackers or analytics, and never asks for banking passwords, card PINs or OTPs.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun BackupScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val txns by vm.txns.collectAsStateWithLifecycle()
    val cats by vm.categories.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var restoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePw by remember { mutableStateOf("") }

    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { BackupManager.backup(context, uri, password.ifBlank { null }) } }
            vm.toast(if (r.isSuccess) "Backup saved" else "Backup failed: ${r.exceptionOrNull()?.message}")
        }
    }
    val pickRestore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreUri = uri }
    val exportCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            val csv = BackupManager.transactionsCsv(txns, cats.associateBy { it.id }, accounts.associateBy { it.id })
            val r = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(csv.toByteArray()) } } }
            vm.toast(if (r.isSuccess) "Exported ${txns.size} transactions" else "Export failed")
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Full backup") {
            OutlinedTextField(password, { password = it }, label = { Text("Encryption password (optional, recommended)") },
                visualTransformation = PasswordVisualTransformation(), singleLine = true, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick = { createBackup.launch("Infinity_Finance_backup_${Dates.today()}.iffb") }) { Text("Create backup file") }
            Text("Choose any folder — including Google Drive in the file picker — to keep a copy off the phone. With a password the file is AES-256 encrypted; it cannot be restored if the password is lost.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(title = "Restore") {
            OutlinedButton(onClick = { pickRestore.launch(arrayOf("*/*")) }) { Text("Choose backup file") }
            Text("Restoring replaces all current data (no merging, so nothing is duplicated). The app restarts afterwards.",
                style = MaterialTheme.typography.bodySmall, color = Brand.Orange)
        }
        SectionCard(title = "Exports") {
            OutlinedButton(onClick = { exportCsv.launch("Infinity_Transactions_${Dates.today()}.csv") }) { Text("Export all transactions (CSV)") }
            Text("Monthly and annual PDF reports and portfolio exports are on the Reports and Investments tabs, with Android's Share sheet.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    restoreUri?.let { uri ->
        AlertDialog(
            onDismissRequest = { restoreUri = null },
            title = { Text("Replace all data?") },
            text = {
                Column {
                    Text("Every current record will be replaced by the backup. This cannot be undone.")
                    OutlinedTextField(restorePw, { restorePw = it }, label = { Text("Backup password (if encrypted)") },
                        visualTransformation = PasswordVisualTransformation(), singleLine = true)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { BackupManager.restore(context, uri, restorePw.ifBlank { null }) } }
                        if (r.isSuccess) {
                            vm.toast("Restored. Restarting…")
                            val i = context.packageManager.getLaunchIntentForPackage(context.packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            if (i != null) context.startActivity(i)
                            exitProcess(0)
                        } else vm.toast(r.exceptionOrNull()?.message ?: "Restore failed")
                        restoreUri = null
                    }
                }) { Text("Replace data") }
            },
            dismissButton = { TextButton(onClick = { restoreUri = null }) { Text("Cancel") } },
        )
    }
}

@Composable
fun AlertsScreen(vm: MainViewModel) {
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (alerts.isEmpty()) Text("No alerts yet.", color = MaterialTheme.colorScheme.onSurfaceVariant)
        else TextButton(onClick = { vm.act("Cleared") { dao.clearAlerts() } }) { Text("Clear history") }
        alerts.forEach { a ->
            val lvl = runCatching { AlertLevel.valueOf(a.level) }.getOrDefault(AlertLevel.GREEN)
            SectionCard {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Dot(Brand.level(lvl)); Spacer(Modifier.padding(4.dp))
                    Text(a.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                }
                Text(a.message, style = MaterialTheme.typography.bodyMedium)
                Text("${Channels.label(a.channel)} · ${Dates.fmtMillis(a.time)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun RatesScreen(vm: MainViewModel) {
    val rates by vm.rates.collectAsStateWithLifecycle()
    val presets by vm.presets.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var currency by remember { mutableStateOf("USD") }
    var rate by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(Dates.today()) }
    var source by remember { mutableStateOf("Commercial Bank selling rate") }
    var editPreset by remember { mutableStateOf<FdPresetEntity?>(null) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionCard(title = "Current rates") {
            rates.groupBy { it.currency }.forEach { (c, l) ->
                val latest = l.first()
                StatRow("1 $c", "Rs. ${Money.rateToString(latest.rate)}", sub = "Updated ${Dates.fmtDay(latest.effectiveEpochDay)} · ${latest.source}")
            }
        }
        SectionCard(title = "Add / update a rate") {
            TextInput("Currency code (USD, EUR, GBP…)", currency, { currency = it.uppercase().take(3) })
            MoneyField("LKR per 1 $currency", rate, { rate = it })
            DateField("Effective date", date, { date = it })
            TextInput("Source", source, { source = it })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = currency.length == 3 && Money.parseRate(rate) != null, onClick = {
                    Money.parseRate(rate)?.let { r ->
                        val cur = currency; val dt = date; val src = source
                        vm.act("Rate saved. Past transactions keep their original rate.") { addRate(cur, r, dt, src) }
                    }
                    rate = ""
                }) { Text("Save rate") }
                OutlinedButton(onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.combank.lk/rates-tariff"))) } }) {
                    Text("Commercial Bank rates")
                }
            }
            Text("Manual rates work offline. Unpaid future subscriptions use the new rate; completed transactions never change.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SectionCard(title = "History") {
            rates.take(30).forEach { StatRow("${it.currency} · ${Dates.fmtDay(it.effectiveEpochDay)}", Money.rateToString(it.rate), sub = it.source) }
        }
        SectionCard(title = "Fixed deposit reference presets") {
            Text("Reference values only, not guaranteed current rates.", style = MaterialTheme.typography.bodySmall, color = Brand.Amber)
            presets.forEach { p ->
                StatRow(p.label, if (p.rate == 0L) "Set rate" else "${Money.rateToString(p.rate)}%",
                    sub = (p.aer?.let { "AER ${Money.rateToString(it)}% · " } ?: "") + "verified ${Dates.fmtDay(p.verifiedEpochDay)}")
                TextButton(onClick = { editPreset = p }) { Text("Edit ${p.label}") }
            }
        }
        editPreset?.let { p ->
            var r by remember(p) { mutableStateOf(if (p.rate == 0L) "" else Money.rateToString(p.rate)) }
            var a by remember(p) { mutableStateOf(p.aer?.let { Money.rateToString(it) } ?: "") }
            SectionCard(title = "Edit ${p.label}") {
                MoneyField("Annual rate", r, { r = it }, suffix = "%")
                MoneyField("AER", a, { a = it }, suffix = "%")
                Button(onClick = {
                    vm.act("Preset updated") { dao.upsertPreset(p.copy(rate = Money.parseRate(r) ?: 0L, aer = Money.parseRate(a), verifiedEpochDay = Dates.today().toEpochDay())) }
                    editPreset = null
                }) { Text("Save") }
            }
        }
    }
}

@Suppress("unused") private val keepSettings: Class<AppSettings> = AppSettings::class.java


@Composable
private fun ResetCard(vm: MainViewModel) {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    SectionCard(title = "Reset") {
        Text("Delete every transaction, account, bill, investment and setting, and start again from the setup screen.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { typed = ""; ask = true }) { Text("Reset all data", color = Brand.Critical) }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text("Reset all data?") },
        text = {
            Column {
                Text("This permanently deletes everything in the app. Make a backup first if you may need it. The app will close; open it again to start fresh.")
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(typed, { typed = it }, label = { Text("Type RESET to confirm") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = typed.trim().equals("RESET", ignoreCase = true), onClick = {
                ask = false
                val am = context.getSystemService(android.app.ActivityManager::class.java)
                if (am == null || !am.clearApplicationUserData()) vm.toast("Reset failed. Use Android Settings › Apps › Infinity Finance › Clear data.")
            }) { Text("Delete everything", color = Brand.Critical) }
        },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Cancel") } },
    )
}
