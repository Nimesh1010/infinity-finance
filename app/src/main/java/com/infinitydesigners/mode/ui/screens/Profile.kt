package com.infinitydesigners.mode.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.infinitydesigners.mode.ModeApp
import com.infinitydesigners.mode.data.Backup
import com.infinitydesigners.mode.data.Clock
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.notify.Channels
import com.infinitydesigners.mode.notify.Notifier
import com.infinitydesigners.mode.notify.Scheduler
import com.infinitydesigners.mode.ui.LocalNav
import com.infinitydesigners.mode.ui.LocalRepo
import com.infinitydesigners.mode.ui.Route
import com.infinitydesigners.mode.ui.Tab
import com.infinitydesigners.mode.ui.components.*
import com.infinitydesigners.mode.ui.theme.P
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun ProfileScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val settings by repo.settingsFlow.collectAsState(initial = Settings(emptyMap()))
    var profile by remember { mutableStateOf<Profile?>(null) }
    LaunchedEffect(Unit) { profile = repo.profile() }

    LazyColumn(
        Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding(),
        contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        block { Heading(settings.name.ifBlank { "Profile" }, "Assessments, preferences and settings.") }
        profile?.let { p ->
            block {
                ModeCard(onClick = { nav.push(Route.ProfileReport) }) {
                    Label("Development profile")
                    Spacer(Modifier.height(8.dp))
                    Text(p.summary, style = MaterialTheme.typography.bodyMedium, color = P.c.text, maxLines = 4)
                    Spacer(Modifier.height(8.dp))
                    Text("View full profile", style = MaterialTheme.typography.labelLarge, color = P.c.accent)
                }
            }
        }
        block {
            ModeCard(padding = 6.dp) {
                Row4("Retake assessment", "Compare with your starting point") { nav.push(Route.Reassess) }
                Row4("Routine & preferences", "Schedule, available time, theme") { nav.push(Route.Preferences) }
                Row4("Notifications", if (settings.notifEnabled) "On · quiet ${Settings.fmtTime(settings.quietStart)}–${Settings.fmtTime(settings.quietEnd)}" else "Off") { nav.push(Route.Notifications) }
                Row4("Privacy & security", if (settings.lockEnabled) "App lock on" else "App lock off") { nav.push(Route.Security) }
                Row4("Your data", "Export, back up, restore or delete") { nav.push(Route.DataPrivacy) }
            }
        }
        block {
            ModeCard(padding = 6.dp) {
                Row4("Find support", "When things feel like too much") { nav.push(Route.Support) }
                Row4("About MODE", "Philosophy, disclaimers, version") { nav.push(Route.About) }
            }
        }
    }
}

@Composable
private fun Row4(title: String, sub: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 12.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = P.c.text)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = P.c.text2)
    }
}

@Composable
fun ProfileReportScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    var profile by remember { mutableStateOf<Profile?>(null) }
    LaunchedEffect(Unit) { profile = repo.profile() }
    Column(Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding()) {
        TopBar("Development profile", nav::pop)
        val p = profile
        if (p == null) Empty("No assessment yet.") else Box(Modifier.weight(1f)) {
            ProfileResult(p, "Close") { nav.pop() }
        }
    }
}

@Composable
fun ReassessScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var answers by remember { mutableStateOf(mapOf<String, List<String>>()) }
    var index by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<Profile?>(null) }
    val visible = Assessment.visible(Answers(answers))
    Column(Modifier.fillMaxSize().background(P.c.bg).statusBarsPadding().imePadding()) {
        val r = result
        if (r != null) {
            TopBar("New profile", nav::pop)
            Box(Modifier.weight(1f)) {
                ProfileResult(r, "Save and update my routine") {
                    scope.launch {
                        repo.saveAssessment(Answers(answers), "REASSESS")
                        repo.regenerate(Clock.todayEpoch())
                        nav.home(Tab.PROGRESS)
                    }
                }
            }
        } else {
            val q = visible.getOrNull(index.coerceAtMost(visible.lastIndex))
            if (q != null) QuestionPage(
                q, index, visible.size, Answers(answers),
                onAnswer = { v -> answers = answers + (q.id to v) },
                onNext = {
                    val nv = Assessment.visible(Answers(answers))
                    val i = nv.indexOfFirst { it.id == q.id }
                    if (i >= nv.lastIndex) result = Assessment.profile(Answers(answers)) else index = i + 1
                },
                onBack = { if (index > 0) index-- else nav.pop() },
            )
        }
    }
}

@Composable
fun PreferencesScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var s by remember { mutableStateOf<Settings?>(null) }
    LaunchedEffect(Unit) { s = repo.settings() }
    val cur = s
    if (cur == null) { Screen("Preferences", nav::pop) { block { Empty("Loading…") } }; return }
    var name by remember { mutableStateOf(cur.name) }
    var wake by remember { mutableIntStateOf(cur.wake) }
    var sleep by remember { mutableIntStateOf(cur.sleep) }
    var ws by remember { mutableIntStateOf(cur.workStart) }
    var we by remember { mutableIntStateOf(cur.workEnd) }
    var days by remember { mutableStateOf(cur.workDays) }
    var available by remember { mutableIntStateOf(cur.available) }
    var theme by remember { mutableStateOf(cur.theme) }
    var haptics by remember { mutableStateOf(cur.haptics) }
    var adaptive by remember { mutableStateOf(cur.adaptive) }
    var support by remember { mutableStateOf(cur.supportPrompts) }

    Screen("Routine & preferences", nav::pop) {
        block { ModeTextField(name, { name = it.take(40) }, "Name", singleLine = true) }
        block {
            Label("Daily rhythm"); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { TimeField("Wake up", wake, Modifier.weight(1f)) { wake = it }; TimeField("Bedtime", sleep, Modifier.weight(1f)) { sleep = it } }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { TimeField("Work starts", ws, Modifier.weight(1f)) { ws = it }; TimeField("Work ends", we, Modifier.weight(1f)) { we = it } }
            Spacer(Modifier.height(10.dp))
            DayPicker(days) { days = it }
        }
        block {
            Label("Daily time for development"); Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (m in listOf(15, 30, 45, 60, 90, 120)) SelectChip("$m min", available == m) { available = m }
            }
        }
        block {
            Label("Appearance"); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, l) in listOf("DARK" to "Dark", "LIGHT" to "Light", "SYSTEM" to "System")) SelectChip(l, theme == k, Modifier.weight(1f)) { theme = k }
            }
        }
        block {
            ModeCard(padding = 12.dp) {
                SwitchRow("Haptic feedback", "Subtle vibrations on actions", haptics) { haptics = it }
                SwitchRow("Adaptive routines", "Ease off when you're struggling, step up when you're thriving", adaptive) { adaptive = it }
                SwitchRow("Support reminders", "Suggest reaching out if check-ins show severe or persistent distress", support) { support = it }
            }
        }
        block {
            PrimaryButton("Save", Modifier.fillMaxWidth()) {
                scope.launch {
                    repo.putAll(
                        mapOf(
                            Settings.K.NAME to name.trim(), Settings.K.WAKE to "$wake", Settings.K.SLEEP to "$sleep", Settings.K.WORK_START to "$ws",
                            Settings.K.WORK_END to "$we", Settings.K.WORK_DAYS to days.sorted().joinToString(","), Settings.K.AVAILABLE to "$available",
                            Settings.K.THEME to theme, Settings.K.HAPTICS to if (haptics) "1" else "0", Settings.K.ADAPTIVE to if (adaptive) "1" else "0",
                            Settings.K.SUPPORT to if (support) "1" else "0",
                        )
                    )
                    val scheduleChanged = wake != cur.wake || sleep != cur.sleep || ws != cur.workStart || we != cur.workEnd || days != cur.workDays || available != cur.available
                    if (scheduleChanged) repo.regenerate(Clock.todayEpoch())
                    nav.pop()
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by repo.settingsFlow.collectAsState(initial = Settings(emptyMap()))
    val can = remember(s) { Notifier.canNotify(context) }
    fun set(k: String, v: String) = scope.launch { repo.put(k, v); Scheduler.schedule(context) }
    fun setB(k: String, v: Boolean) = set(k, if (v) "1" else "0")

    Screen("Notifications", nav::pop) {
        if (!can) block {
            ModeCard(border = P.c.warning) {
                Text("Notifications are blocked for MODE in Android settings.", style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                TextButton(onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Open settings", color = P.c.accent) }
            }
        }
        block { ModeCard(padding = 12.dp) { SwitchRow("Notifications", "All MODE reminders", s.notifEnabled) { setB(Settings.K.N_ENABLED, it) } } }
        if (s.notifEnabled) {
            block {
                Label("Frequency"); Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((k, l) in listOf("ESSENTIAL" to "Essential", "BALANCED" to "Balanced", "FULL" to "Everything")) SelectChip(l, s.notifStyle == k, Modifier.weight(1f)) { set(Settings.K.N_STYLE, k) }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when (s.notifStyle) { "ESSENTIAL" -> "Only check-ins, sleep preparation and the weekly review."; "FULL" -> "All reminders, including regular break reminders during work hours."; else -> "Check-ins, routines, habits, focus sessions and sleep preparation." },
                    style = MaterialTheme.typography.bodySmall, color = P.c.text2,
                )
            }
            block {
                ModeCard(padding = 12.dp) {
                    SwitchRow("Daily routine", "When each part of your routine begins", s.nRoutine) { setB(Settings.K.N_ROUTINE, it) }
                    SwitchRow("Habit reminders", "At the times you set per habit", s.nHabits) { setB(Settings.K.N_HABITS, it) }
                    SwitchRow("Check-ins", "Morning and evening", s.nCheckIns) { setB(Settings.K.N_CHECKINS, it) }
                    SwitchRow("Focus sessions", "Scheduled focus blocks", s.nFocus) { setB(Settings.K.N_FOCUS, it) }
                    SwitchRow("Break reminders", "During work hours (shown with ‘Everything’)", s.nBreaks) { setB(Settings.K.N_BREAKS, it) }
                    SwitchRow("Sleep preparation", "Before your bedtime", s.nSleep) { setB(Settings.K.N_SLEEP, it) }
                    SwitchRow("Weekly review", "Once a week", s.nWeekly) { setB(Settings.K.N_WEEKLY, it) }
                }
            }
            block {
                Label("Timing"); Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeField("Morning check-in", s.morningCheckIn, Modifier.weight(1f)) { set(Settings.K.MORNING_CHECKIN, "$it") }
                    TimeField("Evening check-in", s.eveningCheckIn, Modifier.weight(1f)) { set(Settings.K.EVENING_CHECKIN, "$it") }
                }
                Spacer(Modifier.height(12.dp))
                Text("Sleep preparation before bedtime", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in listOf(30, 45, 60, 90)) SelectChip("$m min", s.sleepPrepLead == m, Modifier.weight(1f)) { set(Settings.K.SLEEP_LEAD, "$m") } }
                Spacer(Modifier.height(12.dp))
                Text("Break reminder every", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { for (m in listOf(45, 60, 90, 120)) SelectChip("$m min", s.breakInterval == m, Modifier.weight(1f)) { set(Settings.K.BREAK_INTERVAL, "$m") } }
                Spacer(Modifier.height(12.dp))
                Text("Weekly review day", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(6.dp))
                val names = listOf("M", "T", "W", "T", "F", "S", "S")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { for (d in 1..7) SelectChip(names[d - 1], s.weeklyDay == d, Modifier.weight(1f)) { set(Settings.K.WEEKLY_DAY, "$d") } }
            }
            block {
                ModeCard(padding = 12.dp) {
                    SwitchRow("Quiet hours", "No notifications during this window", s.quietEnabled) { setB(Settings.K.QUIET_ENABLED, it) }
                    if (s.quietEnabled) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TimeField("From", s.quietStart, Modifier.weight(1f)) { set(Settings.K.QUIET_START, "$it") }
                        TimeField("Until", s.quietEnd, Modifier.weight(1f)) { set(Settings.K.QUIET_END, "$it") }
                    }
                }
            }
            block {
                SecondaryButton("Send a test notification", Modifier.fillMaxWidth()) {
                    Notifier.show(context, Channels.ROUTINE, 4242, "MODE notifications are working", "You'll receive gentle, concise reminders at the times you set.")
                }
                Spacer(Modifier.height(6.dp))
                Text("Android may delay reminders by a few minutes to save battery.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
    }
}

@Composable
fun SecurityScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val secure = (context.applicationContext as ModeApp).secure
    val scope = rememberCoroutineScope()
    val s by repo.settingsFlow.collectAsState(initial = Settings(emptyMap()))
    var hasPin by remember { mutableStateOf(secure.hasPin()) }
    var pinDialog by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val bioAvailable = remember { activity != null && biometricAvailable(activity) }

    Screen("Privacy & security", nav::pop) {
        block {
            ModeCard {
                Label("How your data is protected")
                Spacer(Modifier.height(8.dp))
                Bullet("Everything is stored only on this device. MODE has no account, no servers and works fully offline.")
                Bullet("The database is encrypted (AES-256) with a key held in the Android Keystore.")
                Bullet("Android cloud backup is disabled for MODE. Back up manually from ‘Your data’.")
            }
        }
        block {
            ModeCard(padding = 12.dp) {
                SwitchRow("App lock", if (!hasPin && !bioAvailable) "Set a PIN first" else "Require PIN or fingerprint to open MODE", s.lockEnabled) { on ->
                    if (on && !hasPin && !(bioAvailable && s.biometric)) { pinDialog = true; return@SwitchRow }
                    scope.launch { repo.put(Settings.K.LOCK, on) }
                }
                InfoRow(if (hasPin) "Change PIN" else "Set PIN", if (hasPin) "Set" else "Not set") { pinDialog = true }
                if (hasPin) TextButton(onClick = {
                    secure.setPin(null); hasPin = false
                    if (!s.biometric) scope.launch { repo.put(Settings.K.LOCK, false) }
                    message = "PIN removed."
                }) { Text("Remove PIN", color = P.c.error) }
                if (bioAvailable) SwitchRow("Fingerprint unlock", "Use your device's biometric authentication", s.biometric) { on ->
                    if (on && activity != null) showBiometric(activity, "Enable fingerprint unlock", { scope.launch { repo.put(Settings.K.BIOMETRIC, true) } }) { message = it }
                    else scope.launch { repo.put(Settings.K.BIOMETRIC, false); if (!hasPin) repo.put(Settings.K.LOCK, false) }
                } else Text("Biometric unlock isn't available on this device.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
        if (s.lockEnabled) block {
            Label("Lock after leaving the app"); Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((sec, l) in listOf(0 to "Immediately", 60 to "1 min", 300 to "5 min")) SelectChip(l, s.lockTimeoutSec == sec, Modifier.weight(1f)) { scope.launch { repo.put(Settings.K.LOCK_TIMEOUT, sec) } }
            }
        }
        message?.let { m -> block { Text(m, style = MaterialTheme.typography.bodySmall, color = P.c.text2) } }
    }

    if (pinDialog) {
        var pin by remember { mutableStateOf("") }
        var confirm by remember { mutableStateOf("") }
        val valid = pin.length in 4..8 && pin == confirm
        AlertDialog(
            onDismissRequest = { pinDialog = false }, containerColor = P.c.card,
            title = { Text("Set a PIN", color = P.c.text) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(pin, { pin = it.filter(Char::isDigit).take(8) }, label = { Text("PIN (4–8 digits)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    OutlinedTextField(confirm, { confirm = it.filter(Char::isDigit).take(8) }, label = { Text("Confirm PIN") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                    if (confirm.isNotEmpty() && pin != confirm) Text("PINs don't match.", color = P.c.error, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    scope.launch {
                        withContext(Dispatchers.Default) { secure.setPin(pin) }
                        hasPin = true; pinDialog = false
                        repo.put(Settings.K.LOCK, true)
                        message = "PIN saved. App lock is on."
                    }
                }) { Text("Save", color = if (valid) P.c.accent else P.c.text2) }
            },
            dismissButton = { TextButton(onClick = { pinDialog = false }) { Text("Cancel", color = P.c.text2) } },
        )
    }
}

@Composable
fun DataScreen() {
    val repo = LocalRepo.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val secure = (context.applicationContext as ModeApp).secure
    val scope = rememberCoroutineScope()
    var encrypt by remember { mutableStateOf(true) }
    var password by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var importPassword by remember { mutableStateOf("") }
    var askPassword by remember { mutableStateOf(false) }
    var confirmImport by remember { mutableStateOf(false) }
    var deleteText by remember { mutableStateOf("") }
    var deleteDialog by remember { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = try { Backup.export(context, repo, uri, if (encrypt) password else null); "Backup saved." } catch (e: Exception) { "Export failed: ${e.message}" }
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            importUri = uri
            try {
                if (Backup.isEncrypted(context, uri)) askPassword = true else confirmImport = true
            } catch (e: Exception) { status = e.message }
        }
    }
    fun runImport() {
        val uri = importUri ?: return
        scope.launch {
            status = try {
                Backup.import(context, repo, uri, importPassword.ifBlank { null })
                Scheduler.schedule(context)
                "Backup restored."
            } catch (e: Backup.WrongPassword) { "Incorrect password." } catch (e: Exception) { e.message ?: "Restore failed." }
            importPassword = ""
        }
    }

    Screen("Your data", nav::pop) {
        block {
            ModeCard {
                Label("Export / back up")
                Spacer(Modifier.height(8.dp))
                Text("Save a complete copy of your data as a file you control — on your phone, a USB drive or a cloud folder of your choice.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                SwitchRow("Protect with a password", "Recommended: backups contain your private reflections", encrypt) { encrypt = it }
                if (encrypt) OutlinedTextField(password, { password = it.take(64) }, label = { Text("Backup password (8+ characters)") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(12.dp))
                PrimaryButton("Export backup", Modifier.fillMaxWidth(), enabled = !encrypt || password.length >= 8) {
                    exporter.launch("MODE-backup-${LocalDate.now()}.json")
                }
                if (!encrypt) { Spacer(Modifier.height(6.dp)); Text("Unencrypted backups can be read by anyone with the file.", style = MaterialTheme.typography.bodySmall, color = P.c.warning) }
            }
        }
        block {
            ModeCard {
                Label("Restore")
                Spacer(Modifier.height(8.dp))
                Text("Replace all current data with a MODE backup file.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Choose backup file", Modifier.fillMaxWidth()) { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
            }
        }
        status?.let { m -> block { Text(m, style = MaterialTheme.typography.bodyMedium, color = P.c.accent) } }
        block {
            ModeCard(border = P.c.error.copy(alpha = 0.5f)) {
                Label("Delete all data", color = P.c.error)
                Spacer(Modifier.height(8.dp))
                Text("Permanently erases your profile, routines, habits, check-ins and reflections from this device. This cannot be undone.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Delete everything", Modifier.fillMaxWidth(), color = P.c.error) { deleteDialog = true }
            }
        }
    }

    if (askPassword) AlertDialog(
        onDismissRequest = { askPassword = false }, containerColor = P.c.card,
        title = { Text("Backup password", color = P.c.text) },
        text = { OutlinedTextField(importPassword, { importPassword = it }, label = { Text("Password") }, singleLine = true, visualTransformation = PasswordVisualTransformation()) },
        confirmButton = { TextButton(onClick = { askPassword = false; confirmImport = true }) { Text("Continue", color = P.c.accent) } },
        dismissButton = { TextButton(onClick = { askPassword = false; importPassword = "" }) { Text("Cancel", color = P.c.text2) } },
    )
    if (confirmImport) ConfirmDialog("Restore backup?", "All current data on this device will be replaced by the backup.", "Restore", true, { confirmImport = false; importPassword = "" }) {
        confirmImport = false; runImport()
    }
    if (deleteDialog) AlertDialog(
        onDismissRequest = { deleteDialog = false }, containerColor = P.c.card,
        title = { Text("Delete everything?", color = P.c.text) },
        text = {
            Column {
                Text("Type DELETE to confirm.", color = P.c.text2)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(deleteText, { deleteText = it }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = deleteText.trim() == "DELETE", onClick = {
                deleteDialog = false
                scope.launch {
                    repo.deleteAll()
                    secure.setPin(null)
                    androidx.work.WorkManager.getInstance(context).cancelAllWork()
                    Scheduler.schedule(context)
                    nav.home(Tab.TODAY)
                }
            }) { Text("Delete", color = if (deleteText.trim() == "DELETE") P.c.error else P.c.text2) }
        },
        dismissButton = { TextButton(onClick = { deleteDialog = false }) { Text("Cancel", color = P.c.text2) } },
    )
}

@Composable
fun SupportScreen() {
    val nav = LocalNav.current
    val context = LocalContext.current
    fun dial(n: String) = context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$n")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    Screen("Find support", nav::pop) {
        block { Text("MODE can help with everyday stress, but it isn't a substitute for medical or psychological care. If things have felt heavy for a while, reaching out is a strong step, not a weak one.", style = MaterialTheme.typography.bodyLarge, color = P.c.text) }
        block {
            ModeCard(border = P.c.error.copy(alpha = 0.6f)) {
                Label("If you are in danger", color = P.c.error)
                Spacer(Modifier.height(6.dp))
                Text("If you might act on thoughts of harming yourself, or you're in immediate danger, call your local emergency number now or go to the nearest hospital.", style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Call emergency services (Sri Lanka: 1990 ambulance)", Modifier.fillMaxWidth()) { dial("1990") }
            }
        }
        block {
            ModeCard {
                Label("Talk to someone")
                Spacer(Modifier.height(6.dp))
                Text("Sri Lanka — CCCline 1333: free, confidential mental health support, available 24 hours.", style = MaterialTheme.typography.bodyMedium, color = P.c.text)
                Spacer(Modifier.height(8.dp))
                PrimaryButton("Call 1333", Modifier.fillMaxWidth()) { dial("1333") }
                Spacer(Modifier.height(10.dp))
                Text("Outside Sri Lanka, search for your country's mental health or crisis helpline, or contact a local doctor.", style = MaterialTheme.typography.bodySmall, color = P.c.text2)
            }
        }
        block {
            ModeCard {
                Label("Other good steps")
                Spacer(Modifier.height(6.dp))
                Bullet("Tell someone you trust how you've been feeling.")
                Bullet("Book an appointment with a GP, counsellor or psychologist.")
                Bullet("Keep basic routines gentle: sleep, food, water, a little daylight.")
                Bullet("Switch to Recovery Mode to lower demands while you get support.")
            }
        }
    }
}

@Composable
fun AboutScreen() {
    val nav = LocalNav.current
    Screen("About MODE", nav::pop) {
        block { Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) { Wordmark() } }
        block {
            ModeCard {
                Label("Philosophy")
                Spacer(Modifier.height(6.dp))
                Text("Understand yourself. Choose your direction. Develop sustainably. Become your desired self.", style = MaterialTheme.typography.bodyLarge, color = P.c.text)
            }
        }
        block {
            ModeCard {
                Label("Important")
                Spacer(Modifier.height(6.dp))
                Bullet("Profiles and progress charts are self-reported, descriptive indicators — not validated psychological measurements or diagnoses.")
                Bullet("Modes are lifestyle frameworks, not scientifically established personality types.")
                Bullet("Programme lengths give structure; they don't promise a personality change in a fixed time.")
                Bullet("MODE never asks you to sacrifice sleep, health or relationships in the name of discipline.")
                Bullet("MODE is not a medical device and not a substitute for professional care.")
            }
        }
        block {
            ModeCard {
                InfoRow("Version", "1.0")
                InfoRow("Recommendation engine", Recommender.engine.name)
                InfoRow("Data", "On-device, encrypted")
            }
        }
    }
}
