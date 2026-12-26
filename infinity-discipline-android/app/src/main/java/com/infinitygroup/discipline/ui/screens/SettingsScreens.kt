package com.infinitygroup.discipline.ui.screens

import androidx.compose.ui.res.stringResource
import com.infinitygroup.discipline.R
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.infinitygroup.discipline.core.*
import com.infinitygroup.discipline.data.*
import com.infinitygroup.discipline.ui.*
import com.infinitygroup.discipline.ui.components.*
import com.infinitygroup.discipline.ui.theme.LocalPalette
import java.time.Instant
import java.time.LocalDate
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.ui.semantics.semantics
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.LocalActivity
import com.infinitygroup.discipline.AppContainer
import com.infinitygroup.discipline.MainActivity
import com.infinitygroup.discipline.security.PinResult
import com.infinitygroup.discipline.notify.Notifier
import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.launch

fun biometricAvailable(activity: FragmentActivity?): Boolean = activity != null &&
    BiometricManager.from(activity).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

fun askBiometric(activity: FragmentActivity, title: String, cancel: String, onSuccess: () -> Unit) {
    val callback = object : BiometricPrompt.AuthenticationCallback() {
        override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
    }
    BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(
        BiometricPrompt.PromptInfo.Builder().setTitle(title).setNegativeButtonText(cancel)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK).build()
    )
}

/** Asks for the notification permission at the moment it is first needed. Reports whether prompts can be shown. */
@Composable
fun rememberNotificationRequest(result: (Boolean) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val current by rememberUpdatedState(result)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { current(Notifier.allowed(ctx)) }
    return {
        if (Notifier.allowed(ctx) || Build.VERSION.SDK_INT < 33) current(Notifier.allowed(ctx))
        else launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}

@Composable
fun LockScreen(container: AppContainer, settings: AppSettings) {
    val scope = rememberCoroutineScope()
    val activity = LocalActivity.current as? FragmentActivity
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<PinResult?>(null) }
    var checking by remember { mutableStateOf(false) }
    var forgot by remember { mutableStateOf(false) }
    val title = stringResource(R.string.unlock_infinity)
    val cancel = stringResource(R.string.use_pin)
    val biometric = settings.biometric && biometricAvailable(activity)
    fun prompt() { if (activity != null) askBiometric(activity, title, cancel) { container.lock.unlock() } }
    LaunchedEffect(Unit) { if (biometric) prompt() }
    fun submit() {
        checking = true
        scope.launch {
            val r = container.lock.check(pin)
            checking = false
            pin = ""
            result = r
            if (r == PinResult.Correct) container.lock.unlock()
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).systemBarsPadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        InfinityMark(width = 80.dp, stroke = 4.dp)
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.enter_your_pin), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(18.dp))
        val entered = stringResource(R.string.x_digits_entered, pin.length)
        Row(Modifier.height(16.dp).semantics { contentDescription = entered }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(maxOf(4, pin.length)) { i ->
                Box(Modifier.size(12.dp).clip(CircleShape).background(if (i < pin.length) LocalPalette.current.accent else LocalPalette.current.line))
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            when (val r = result) {
                is PinResult.Blocked -> stringResource(R.string.too_many_attempts_try_again_in, r.seconds.toInt())
                PinResult.Wrong -> stringResource(R.string.that_pin_is_not_correct)
                else -> ""
            },
            Modifier.heightIn(min = 24.dp), color = LocalPalette.current.negative, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(10.dp))
        PinPad(onDigit = { if (pin.length < 8) { pin += it; result = null } }, onDelete = { pin = pin.dropLast(1) }, onBiometric = if (biometric) ::prompt else null)
        Spacer(Modifier.height(18.dp))
        MainButton(stringResource(R.string.unlock), Modifier.widthIn(max = 280.dp), enabled = pin.length >= 4 && !checking) { submit() }
        TextButton({ forgot = true }) { Text(stringResource(R.string.forgot_your_pin)) }
    }
    if (forgot) ConfirmDialog(
        stringResource(R.string.forgot_your_pin),
        stringResource(R.string.a_pin_cannot_be_recovered_because),
        stringResource(R.string.erase_everything), { forgot = false },
    ) { scope.launch { container.eraseEverything(); MainActivity.restart(ctx) } }
}

@Composable
private fun PinPad(onDigit: (String) -> Unit, onDelete: () -> Unit, onBiometric: (() -> Unit)?) {
    val key = Modifier.size(72.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf("123", "456", "789").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) { row.forEach { d -> DigitKey(d.toString(), onDigit) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(key, Alignment.Center) { if (onBiometric != null) IconButton(onBiometric, key) { Icon(Icons.Outlined.Fingerprint, stringResource(R.string.use_fingerprint_or_face), Modifier.size(30.dp)) } }
            DigitKey("0", onDigit)
            IconButton(onDelete, key) { Icon(Icons.AutoMirrored.Outlined.Backspace, stringResource(R.string.delete_digit)) }
        }
    }
}

@Composable
private fun DigitKey(digit: String, onDigit: (String) -> Unit) {
    Surface({ onDigit(digit) }, Modifier.size(72.dp), shape = CircleShape, color = LocalPalette.current.card, contentColor = LocalPalette.current.text) {
        Box(contentAlignment = Alignment.Center) { Text(digit, style = MaterialTheme.typography.headlineMedium) }
    }
}

@Composable
fun ProfileScreen(go: (String) -> Unit) {
    val vm = infinityViewModel(::SettingsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val settings = vm.settings.collectAsStateWithLifecycle().value ?: return
    Page(stringResource(R.string.profile)) {
        Panel(onClick = { go("personal") }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                InfinityMark(width = 52.dp, stroke = 3.dp)
                Column(Modifier.weight(1f).padding(start = 18.dp)) {
                    Text(snap.profile.name.ifBlank { stringResource(R.string.add_your_name) }, style = MaterialTheme.typography.titleLarge)
                    Muted(stringResource(R.string.using_infinity_since_x, shortDate(snap.profile.createdOn)))
                }
            }
        }
        val rows = PaddingValues(horizontal = 18.dp, vertical = 6.dp)
        Panel(padding = rows) {
            LinkRow(stringResource(R.string.personal_details), icon = Icons.Outlined.PersonOutline) { go("personal") }
            LinkRow(stringResource(R.string.recovery), icon = Icons.Outlined.Shield) { go("recovery") }
            LinkRow(stringResource(R.string.scoring_weights), icon = Icons.Outlined.Tune) { go("weights") }
            LinkRow(stringResource(R.string.notifications), icon = Icons.Outlined.Notifications) { go("notifications") }
        }
        Panel(padding = rows) {
            LinkRow(stringResource(R.string.privacy_and_app_lock), if (settings.pinRecord != null) stringResource(R.string.on) else stringResource(R.string.off), Icons.Outlined.Lock) { go("privacy") }
            LinkRow(stringResource(R.string.backup_and_restore), icon = Icons.Outlined.SaveAlt) { go("backup") }
            LinkRow(stringResource(R.string.about_infinity), icon = Icons.Outlined.Info) { go("about") }
        }
        SectionTitle(stringResource(R.string.appearance))
        Pills(ThemeMode.entries, { it == settings.theme }, {
            when (it) { ThemeMode.DARK -> stringResource(R.string.dark); ThemeMode.LIGHT -> stringResource(R.string.light); ThemeMode.SYSTEM -> stringResource(R.string.match_phone) }
        }) { vm.setTheme(it) }
    }
}

@Composable
fun PersonalScreen(back: () -> Unit) {
    val vm = infinityViewModel(::SettingsViewModel)
    val snap = vm.snapshot.collectAsStateWithLifecycle().value ?: return
    val old = snap.profile
    val form = rememberProfileForm(old)
    var contactName by rememberSaveable { mutableStateOf(old.trustedName) }
    var contactPhone by rememberSaveable { mutableStateOf(old.trustedPhone) }
    Page(stringResource(R.string.personal_details), back) {
        Muted(stringResource(R.string.everything_is_optional_and_stays_on))
        SectionTitle(stringResource(R.string.about_you)); AboutFields(form)
        SectionTitle(stringResource(R.string.daily_rhythm)); RhythmFields(form)
        SectionTitle(stringResource(R.string.money)); MoneyFields(form)
        SectionTitle(stringResource(R.string.main_personal_goals))
        Field(stringResource(R.string.what_are_you_working_towards), form.goals.value, lines = 3) { form.goals.value = it.take(500) }
        SectionTitle(stringResource(R.string.trusted_person))
        Muted(stringResource(R.string.shown_when_you_manage_an_urge))
        Field(stringResource(R.string.name), contactName) { contactName = it.take(60) }
        Field(stringResource(R.string.phone_number), contactPhone, keyboard = KeyboardType.Phone) { contactPhone = it.filter { c -> c.isDigit() || c in "+ -()" }.take(24) }
        MainButton(stringResource(R.string.save_details), enabled = form.valid) {
            vm.saveProfile(form.apply(old).copy(trustedName = contactName.trim(), trustedPhone = contactPhone.trim()), back)
        }
    }
}

@Composable
fun NotificationsScreen(back: () -> Unit) {
    val vm = infinityViewModel(::SettingsViewModel)
    val prompts = vm.prompts.collectAsStateWithLifecycle().value ?: return
    val ctx = LocalContext.current
    var allowed by remember { mutableStateOf(Notifier.allowed(ctx)) }
    var pending by remember { mutableStateOf<NotificationPreference?>(null) }
    val ask = rememberNotificationRequest { ok -> allowed = ok; pending?.let { if (ok) vm.savePrompt(it.copy(enabled = true)) }; pending = null }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) { allowed = Notifier.allowed(ctx); onPauseOrDispose { } }
    Page(stringResource(R.string.notifications), back) {
        Muted(stringResource(R.string.prompts_are_never_shown_between_your))
        if (!allowed) Panel {
            Text(stringResource(R.string.notifications_are_off_for_infinity), style = MaterialTheme.typography.titleMedium)
            Muted(stringResource(R.string.allow_them_in_android_settings_to))
            Spacer(Modifier.height(12.dp))
            SideButton(stringResource(R.string.open_android_settings)) {
                ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName))
            }
        }
        com.infinitygroup.discipline.notify.Prompt.entries.forEach { prompt ->
            val pref = prompts.firstOrNull { it.key == prompt.key } ?: return@forEach
            Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
                ToggleRow(prompt.title(), prompt.text(ctx), pref.enabled) { on ->
                    if (!on) vm.savePrompt(pref.copy(enabled = false)) else { pending = pref; ask() }
                }
                if (pref.enabled) {
                    TimeRow(stringResource(R.string.time), pref.minuteOfDay) { vm.savePrompt(pref.copy(minuteOfDay = it)) }
                    WeekdayPicker(pref.weekdays) { if (it != 0) vm.savePrompt(pref.copy(weekdays = it)) }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        Muted(stringResource(R.string.set_reminders_for_single_habits_when))
    }
}

@Composable
private fun com.infinitygroup.discipline.notify.Prompt.title(): String = when (this) {
    com.infinitygroup.discipline.notify.Prompt.MORNING -> stringResource(R.string.morning_start)
    com.infinitygroup.discipline.notify.Prompt.FOCUS -> stringResource(R.string.important_work)
    com.infinitygroup.discipline.notify.Prompt.MIDDAY -> stringResource(R.string.midday_check)
    com.infinitygroup.discipline.notify.Prompt.WORKOUT -> stringResource(R.string.workout)
    com.infinitygroup.discipline.notify.Prompt.EVENING -> stringResource(R.string.evening_close)
}

private enum class PinTask { CREATE, CHANGE, REMOVE }

@Composable
fun PrivacyScreen(back: () -> Unit) {
    val vm = infinityViewModel(::SettingsViewModel)
    val settings = vm.settings.collectAsStateWithLifecycle().value ?: return
    val activity = LocalActivity.current as? FragmentActivity
    val ctx = LocalContext.current
    var task by rememberSaveable { mutableStateOf<PinTask?>(null) }
    var erasing by rememberSaveable { mutableStateOf(false) }
    val locked = settings.pinRecord != null
    val biometrics = biometricAvailable(activity)
    val confirmTitle = stringResource(R.string.confirm_it_is_you)
    val cancel = stringResource(R.string.cancel)
    Page(stringResource(R.string.privacy_and_app_lock), back) {
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
            ToggleRow(stringResource(R.string.lock_infinity_with_a_pin), stringResource(R.string.asked_when_you_open_the_app), locked) { task = if (it) PinTask.CREATE else PinTask.REMOVE }
            if (locked) {
                LinkRow(stringResource(R.string.change_pin)) { task = PinTask.CHANGE }
                ToggleRow(
                    stringResource(R.string.unlock_with_fingerprint_or_face), if (biometrics) null else stringResource(R.string.set_this_up_in_android_settings), settings.biometric && biometrics, enabled = biometrics,
                ) { on -> if (on && activity != null) askBiometric(activity, confirmTitle, cancel) { vm.setBiometric(true) } else vm.setBiometric(false) }
            }
        }
        if (locked) {
            FieldLabel(stringResource(R.string.lock_after_leaving_the_app))
            Pills(listOf(0, 1, 5, 15), { it == settings.autoLockMinutes }, { if (it == 0) stringResource(R.string.at_once) else if (it == 1) stringResource(R.string.n1_minute) else stringResource(R.string.x_minutes, it) }) { vm.setAutoLock(it) }
        }
        Panel(padding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)) {
            ToggleRow(stringResource(R.string.block_screenshots_everywhere), stringResource(R.string.recovery_and_private_screens_are_always), settings.blockScreenshots) { vm.setBlockScreenshots(it) }
        }
        Muted(stringResource(R.string.your_records_are_encrypted_with_a))
        SideButton(stringResource(R.string.delete_all_data), danger = true) { erasing = true }
    }
    task?.let { PinDialog(vm, it) { task = null } }
    if (erasing) ConfirmDialog(
        stringResource(R.string.delete_all_data_2), stringResource(R.string.every_habit_score_tracker_goal_and),
        stringResource(R.string.delete_everything), { erasing = false },
    ) { vm.eraseEverything { MainActivity.restart(ctx) } }
}

@Composable
private fun PinDialog(vm: SettingsViewModel, task: PinTask, onDismiss: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var first by remember { mutableStateOf("") }
    var second by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<PinResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    val creating = task != PinTask.REMOVE
    val needsCurrent = task != PinTask.CREATE
    val mismatch = creating && second.length >= first.length && second.isNotEmpty() && first != second
    fun digits(s: String) = s.filter(Char::isDigit).take(8)
    val hide = androidx.compose.ui.text.input.PasswordVisualTransformation()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(when (task) { PinTask.CREATE -> stringResource(R.string.create_a_pin); PinTask.CHANGE -> stringResource(R.string.change_pin); PinTask.REMOVE -> stringResource(R.string.turn_off_the_lock) }, style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val problem = when (val e = error) {
                    is PinResult.Blocked -> stringResource(R.string.too_many_attempts_try_again_in, e.seconds.toInt())
                    PinResult.Wrong -> stringResource(R.string.that_pin_is_not_correct)
                    else -> null
                }
                if (needsCurrent) Field(stringResource(R.string.current_pin), current, keyboard = KeyboardType.NumberPassword, transformation = hide, error = problem) { current = digits(it); error = null }
                if (creating) {
                    Field(stringResource(R.string.new_pin_4_to_8_digits), first, keyboard = KeyboardType.NumberPassword, transformation = hide) { first = digits(it) }
                    Field(stringResource(R.string.repeat_new_pin), second, keyboard = KeyboardType.NumberPassword, transformation = hide, error = if (mismatch) stringResource(R.string.the_pins_do_not_match) else null) { second = digits(it) }
                    Muted(stringResource(R.string.a_forgotten_pin_cannot_be_recovered))
                }
            }
        },
        confirmButton = {
            TextButton({
                busy = true
                fun apply() { if (creating) vm.setPin(first, onDismiss) else { vm.removePin(); onDismiss() } }
                if (needsCurrent) vm.checkPin(current) { r -> if (r == PinResult.Correct) apply() else { busy = false; error = r } } else apply()
            }, enabled = !busy && (!creating || first.length >= 4 && first == second) && (!needsCurrent || current.length >= 4)) {
                Text(if (creating) stringResource(R.string.save_pin) else stringResource(R.string.turn_off))
            }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun BackupScreen(back: () -> Unit) {
    val vm = infinityViewModel(::SettingsViewModel)
    val ctx = LocalContext.current
    val message by vm.message.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var restorePassword by remember { mutableStateOf("") }
    var restoreFrom by remember { mutableStateOf<android.net.Uri?>(null) }
    val hide = androidx.compose.ui.text.input.PasswordVisualTransformation()
    val busy = message == SettingsViewModel.BackupMessage.WORKING
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri -> if (uri != null) vm.export(uri, password) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> restoreFrom = uri }
    Page(stringResource(R.string.backup_and_restore), back) {
        val text = when (message) {
            SettingsViewModel.BackupMessage.WORKING -> stringResource(R.string.working)
            SettingsViewModel.BackupMessage.SAVED -> stringResource(R.string.backup_saved_keep_the_file_and)
            SettingsViewModel.BackupMessage.SAVE_FAILED -> stringResource(R.string.the_backup_could_not_be_saved)
            SettingsViewModel.BackupMessage.NOT_A_BACKUP -> stringResource(R.string.that_file_is_not_an_infinity)
            SettingsViewModel.BackupMessage.WRONG_PASSWORD -> stringResource(R.string.the_password_is_wrong_or_the)
            SettingsViewModel.BackupMessage.NEWER_VERSION -> stringResource(R.string.this_backup_was_made_by_a)
            SettingsViewModel.BackupMessage.UNREADABLE -> stringResource(R.string.the_backup_could_not_be_read)
            null -> null
        }
        if (text != null) Panel { Text(text) }
        SectionTitle(stringResource(R.string.save_a_backup))
        Muted(stringResource(R.string.the_file_is_encrypted_with_your))
        Field(stringResource(R.string.backup_password_at_least_8_characters), password, keyboard = KeyboardType.Password, transformation = hide) { password = it }
        Field(stringResource(R.string.repeat_password), repeat, keyboard = KeyboardType.Password, transformation = hide, error = if (repeat.isNotEmpty() && repeat.length >= password.length && repeat != password) stringResource(R.string.the_passwords_do_not_match) else null) { repeat = it }
        MainButton(stringResource(R.string.save_backup_file), enabled = password.length >= 8 && password == repeat && !busy) {
            vm.expectReturn()
            save.launch("Infinity-${LocalDate.now()}.infinitybackup")
        }
        SectionTitle(stringResource(R.string.restore))
        Muted(stringResource(R.string.restoring_replaces_everything_currently_in_the))
        Field(stringResource(R.string.password_of_the_backup), restorePassword, keyboard = KeyboardType.Password, transformation = hide) { restorePassword = it }
        SideButton(stringResource(R.string.choose_a_backup_file), enabled = restorePassword.isNotEmpty() && !busy) { vm.expectReturn(); pick.launch(arrayOf("*/*")) }
    }
    restoreFrom?.let { uri ->
        ConfirmDialog(stringResource(R.string.replace_current_data), stringResource(R.string.everything_in_the_app_now_will), stringResource(R.string.restore), { restoreFrom = null }) {
            vm.restore(uri, restorePassword) { MainActivity.restart(ctx) }
        }
    }
}

@Composable
fun AboutScreen(back: () -> Unit) {
    Page(stringResource(R.string.about_infinity), back) {
        Spacer(Modifier.height(20.dp))
        InfinityMark(Modifier.align(Alignment.CenterHorizontally))
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.infinity_discipline_os), Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Text(stringResource(R.string.master_your_habits_master_your_life), Modifier.fillMaxWidth(), color = LocalPalette.current.muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Panel {
            DetailLine(stringResource(R.string.company), stringResource(R.string.infinity_group))
            DetailLine(stringResource(R.string.version), com.infinitygroup.discipline.BuildConfig.VERSION_NAME)
            DetailLine(stringResource(R.string.build), "${com.infinitygroup.discipline.BuildConfig.VERSION_CODE}")
            DetailLine(stringResource(R.string.language), stringResource(R.string.english_uk))
        }
        Muted(stringResource(R.string.infinity_works_fully_offline_it_has))
        Muted(stringResource(R.string.fonts_outfit_and_figtree_used_under))
    }
}
