package com.postclock.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.postclock.alarm.AndroidAlarmGateway
import com.postclock.alarm.Notifier
import com.postclock.core.AlarmMode
import com.postclock.core.Countries
import com.postclock.core.Fmt
import com.postclock.core.Format
import com.postclock.core.FormatPlan
import com.postclock.core.OccStatus
import com.postclock.core.Occurrence
import com.postclock.core.Platform
import com.postclock.core.Reminders
import com.postclock.core.ScheduleMode
import com.postclock.core.minuteOfDay
import com.postclock.core.minuteToTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime

// ================================================================================================ dashboard

@Composable
fun DashboardScreen(vm: MainViewModel, state: UiState, onOpen: (String) -> Unit, onSettings: () -> Unit, onAdd: () -> Unit) {
    val ctx = LocalContext.current
    val home = Countries.safeZone(state.settings.homeZone)
    val now = Instant.now()
    val today = now.atZone(home).toLocalDate()
    val visible = state.occurrences.filter { it.status != OccStatus.CANCELLED }
    val upcoming = visible.filter { !it.status.isFinal && it.publishAt.isAfter(now.minusSeconds(3 * 3600)) }.sortedBy { it.publishAt }
    val todays = visible.filter { it.publishAt.atZone(home).toLocalDate() == today }.sortedBy { it.publishAt }
    val week = upcoming.filter { val d = it.publishAt.atZone(home).toLocalDate(); d.isAfter(today) && !d.isAfter(today.plusDays(7)) }
    val next = upcoming.firstOrNull { it.publishAt.isAfter(now) }
    val canNotify = Notifier.canNotify(ctx)
    val delayed = Reminders.mayBeDelayed(state.settings.preciseMode, AndroidAlarmGateway.canScheduleExact(ctx))
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> vm.run { refresh(false) } }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("PostClock") }, actions = {
                TextButton(onClick = onSettings) { Text("Profiles") }
                IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, "Settings") }
            })
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAdd, icon = { Icon(Icons.Filled.Add, null) }, text = { Text("Add reminder") })
        }
    ) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp)) {
            item {
                Hint("${Countries.name(state.settings.homeCountry)} · ${Fmt.clockLine(now, home)}")
                if (!state.settings.remindersEnabled) InfoCard(container = MaterialTheme.colorScheme.errorContainer) {
                    Text("All reminders are paused. Turn them on in Settings.")
                }
                if (!canNotify) InfoCard(container = MaterialTheme.colorScheme.errorContainer) {
                    Text("Notifications are off. Your schedule is kept, but reminders won't appear.")
                    TextButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                    }) { Text("Allow notifications") }
                }
                if (delayed) InfoCard(container = MaterialTheme.colorScheme.secondaryContainer) {
                    Text("Reminders may arrive a few minutes late.", style = MaterialTheme.typography.bodyMedium)
                    Hint(if (state.settings.preciseMode) "Precise reminders need exact-alarm access. Grant it in Settings." else "Turn on precise reminders in Settings for on-the-minute alerts.")
                }
                SectionTitle("Next post")
                if (next == null) Hint("Nothing scheduled. Tap Add reminder or edit a profile.")
                else InfoCard(container = MaterialTheme.colorScheme.primaryContainer) {
                    Text(next.format.reminderText(state.profiles.firstOrNull { it.id == next.profileId }?.topics.orEmpty()),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    if (next.title.isNotBlank()) Text(next.title)
                    Text(Fmt.bothClocks(next.publishAt, home, Countries.safeZone(next.anchorZone)))
                    Row(verticalAlignment = Alignment.CenterVertically) { TierPill(next.tier); Spacer(Modifier.padding(4.dp)); Hint(profileName(state, next)) }
                    TextButton(onClick = { onOpen(next.id) }) { Text("Open post") }
                }
                SectionTitle("Today")
                if (todays.isEmpty()) Hint("No posts today.")
            }
            items(todays, key = { "t" + it.id }) { o -> OccurrenceRow(o, state.settings) { onOpen(o.id) } }
            item { SectionTitle("This week") ; if (week.isEmpty()) Hint("No posts in the next 7 days.") }
            items(week, key = { "w" + it.id }) { o -> OccurrenceRow(o, state.settings) { onOpen(o.id) } }
            if (state.warnings.isNotEmpty()) item {
                SectionTitle("Planner notes")
                state.warnings.take(8).forEach { Hint("• $it") }
            }
        }
    }
}

private fun profileName(state: UiState, o: Occurrence) = state.profiles.firstOrNull { it.id == o.profileId }?.name ?: ""

// ================================================================================================ post detail

@Composable
fun PostScreen(vm: MainViewModel, state: UiState, id: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val o = state.occurrences.firstOrNull { it.id == id }
    val home = Countries.safeZone(state.settings.homeZone)
    var showWhy by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Post") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { inner ->
        if (o == null) {
            Column(Modifier.padding(inner).padding(16.dp)) { Text("This post no longer exists.") }
            return@Scaffold
        }
        val aud = Countries.safeZone(o.anchorZone)
        val profile = state.profiles.firstOrNull { it.id == o.profileId }
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                Text(o.format.reminderText(profile?.topics.orEmpty()), style = MaterialTheme.typography.headlineSmall)
                if (o.title.isNotBlank()) Text(o.title, style = MaterialTheme.typography.titleMedium)
                Hint("${o.format.platform.label} · ${o.format.label} · ${profile?.name ?: ""}")
                InfoCard {
                    Text("Your time: ${Fmt.dayTime(o.publishAt, home)} (${Countries.city(home.id)})", style = MaterialTheme.typography.titleMedium)
                    Text("Audience time: ${Fmt.dayTime(o.publishAt, aud)} ${Countries.city(aud.id)} (${Fmt.abbreviation(o.publishAt, aud)})")
                    Hint("Audience day: ${o.anchorDate.dayOfWeek.name.lowercase().replaceFirstChar { it.uppercase() }} ${o.anchorDate}")
                    o.notifyAt?.let { Hint("Reminder moved to ${Fmt.dayTime(it, home)} because of quiet hours.") }
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        TierPill(o.tier); Spacer(Modifier.padding(4.dp)); Pill(o.status.label)
                    }
                    Hint(o.reason)
                    if (o.matched.isNotEmpty()) Hint("Matches: ${o.matched.joinToString { Countries.name(it) }} (${Math.round(o.coverage * 100)}% of audience weight)")
                    o.limitations.forEach { Hint("Limitation: $it") }
                    if (o.notificationBlocked) Hint("A reminder for this post was due while notifications were off.")
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { ctx.startActivity(Notifier.platformIntent(ctx, o.format.platform)) }) { Text("Open ${o.format.platform.label}") }
                    OutlinedButton(onClick = { ctx.startActivity(Notifier.browserIntent(o.format.platform)) }) { Text("Open in browser") }
                }
                Hint("Opening a platform leaves this post pending until you mark it.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!o.status.isFinal) {
                        Button(onClick = { vm.run { markPosted(o.id) } }) { Text("Mark posted") }
                        OutlinedButton(onClick = { vm.run { snooze(o.id) } }) { Text("Snooze 15 min") }
                        OutlinedButton(onClick = { vm.run { skip(o.id) } }) { Text("Skip") }
                        OutlinedButton(onClick = { editing = !editing }) { Text("Edit time") }
                        OutlinedButton(onClick = { vm.run { delete(o.id) }; onBack() }) { Text("Delete") }
                    } else {
                        OutlinedButton(onClick = { vm.run { reopen(o.id) } }) { Text("Mark as pending") }
                    }
                }
                if (editing) EditTime(o, home) { at -> vm.run { editTime(o.id, at) }; editing = false }
                TextButton(onClick = { showWhy = !showWhy }) { Text(if (showWhy) "Hide “Why this time?”" else "Why this time?") }
                if (showWhy) InfoCard {
                    Text(o.why, style = MaterialTheme.typography.bodySmall)
                    if (o.sourceUrls.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("Sources", style = MaterialTheme.typography.labelLarge)
                        o.sourceUrls.forEach { u ->
                            TextButton(onClick = { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }) { Text(u, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    Hint("Research presets v${vm.repo.presets.version}, reviewed ${vm.repo.presets.reviewDate}. Source windows are shown as published; the app-selected minute starts at the midpoint.")
                }
                if (o.alternatives.isNotEmpty() && !o.status.isFinal) {
                    SectionTitle("Other options")
                    o.alternatives.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(a.label, style = MaterialTheme.typography.bodyMedium)
                                Hint(Fmt.bothClocks(a.instant, home, aud))
                            }
                            TextButton(onClick = { vm.run { useAlternative(o.id, a) } }) { Text("Use") }
                        }
                    }
                }
                o.quietNote?.let { InfoCard(container = MaterialTheme.colorScheme.secondaryContainer) { Text(it, style = MaterialTheme.typography.bodySmall) } }
            }
        }
    }
}

@Composable
private fun EditTime(o: Occurrence, home: java.time.ZoneId, onSave: (Instant) -> Unit) {
    val z = o.publishAt.atZone(home)
    var date by remember { mutableStateOf(z.toLocalDate()) }
    var minute by remember { mutableStateOf<Int?>(z.toLocalTime().minuteOfDay()) }
    InfoCard {
        Text("New time on your clock (${Countries.city(home.id)})")
        DateField("Date", date) { date = it }
        TimeField("Time", minute, Modifier.fillMaxWidth(), allowEmpty = false) { minute = it }
        Button(enabled = minute != null, onClick = {
            val m = minute ?: return@Button
            onSave(ZonedDateTime.of(date, minuteToTime(m), home).toInstant())
        }) { Text("Save time") }
    }
}

// ================================================================================================ add reminder

@Composable
fun AddReminderScreen(vm: MainViewModel, state: UiState, onBack: () -> Unit) {
    val home = Countries.safeZone(state.settings.homeZone)
    var profileId by remember { mutableStateOf(state.profiles.firstOrNull()?.id) }
    var format by remember { mutableStateOf(Format.FB_PHOTO) }
    var platform by remember { mutableStateOf(Platform.FACEBOOK) }
    var date by remember { mutableStateOf(LocalDate.now(home).plusDays(1)) }
    var time by remember { mutableStateOf<Int?>(null) }
    var title by remember { mutableStateOf("") }
    var prep by remember { mutableStateOf(setOf(15)) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Add reminder") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                SectionTitle("Profile")
                ChipGroup(state.profiles.map { it.id }, setOfNotNull(profileId), { id -> state.profiles.first { it.id == id }.name }) { profileId = it }
                SectionTitle("Platform and format")
                ChipGroup(Platform.entries, setOf(platform), { it.label }) { platform = it; format = Format.of(it).first() }
                ChipGroup(Format.of(platform), setOf(format), { it.label }) { format = it }
                OutlinedTextField(title, { title = it }, label = { Text("Content title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                SectionTitle("When")
                DateField("Date on your clock (yyyy-mm-dd)", date) { date = it }
                TimeField("Time on your clock (blank = suggest best time)", time, Modifier.fillMaxWidth()) { time = it }
                Text("Preparation reminders", Modifier.padding(top = 8.dp))
                ChipGroup(listOf(15, 30, 60), prep, { "$it min" }) { m -> prep = if (m in prep) prep - m else prep + m }
                Spacer(Modifier.height(12.dp))
                Button(enabled = profileId != null, onClick = {
                    val p = state.profiles.firstOrNull { it.id == profileId } ?: return@Button
                    val primaryZone = Countries.safeZone(p.primary.zones.firstOrNull()?.zoneId)
                    val t = time
                    val (d, ut) = if (t != null) {
                        val at = ZonedDateTime.of(date, minuteToTime(t), home).withZoneSameInstant(primaryZone)
                        at.toLocalDate() to at.toLocalTime().minuteOfDay()
                    } else date to null
                    val plan = FormatPlan(id = "one-" + java.util.UUID.randomUUID().toString().substring(0, 8), format = format,
                        mode = ScheduleMode.ONE_OFF, oneOffDate = d, userTime = ut, prepMinutes = prep, title = title,
                        uploadLeadMinutes = if (format.isLongVideo) 120 else null, createdOn = LocalDate.now(home))
                    vm.run { saveProfile(p.copy(plans = p.plans + plan)) }
                    onBack()
                }) { Text("Save reminder") }
                Hint("Without a time, PostClock suggests the best slot on that date for this profile's audience.")
            }
        }
    }
}

// ================================================================================================ settings

@Composable
fun SettingsScreen(vm: MainViewModel, state: UiState, onBack: () -> Unit, onEditProfile: (String?) -> Unit, onHomeClock: () -> Unit) {
    val ctx = LocalContext.current
    val s = state.settings
    var testResult by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableIntStateOf(0) }
    val canExact = remember(refreshTick) { AndroidAlarmGateway.canScheduleExact(ctx) }
    val canNotify = remember(refreshTick) { Notifier.canNotify(ctx) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> refreshTick++ }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Settings") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } })
    }) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            item {
                SectionTitle("Home clock")
                InfoCard {
                    Text("${Countries.name(s.homeCountry)} / ${Countries.city(s.homeZone)}")
                    Hint("Controls what you see and when quiet hours apply.")
                    TextButton(onClick = onHomeClock) { Text("Change") }
                }
                SwitchRow("Clock follows the phone when I travel", s.followPhone) { vm.run { saveSettings(s.copy(followPhone = it)) } }

                SectionTitle("Quiet hours")
                QuietEditor(s) { ns -> vm.run { saveSettings(ns) } }

                SectionTitle("Delivery")
                SwitchRow("Reminders on", s.remindersEnabled, "Pause every reminder without losing your schedule.") { vm.run { saveSettings(s.copy(remindersEnabled = it)) } }
                SwitchRow("Precise reminders", s.preciseMode, "Uses exact alarms when Android allows it.") { vm.run { saveSettings(s.copy(preciseMode = it)) } }
                val mode = Reminders.alarmMode(s.preciseMode, canExact)
                Hint(if (mode == AlarmMode.EXACT) "Precise mode active." else "Delivery may be delayed by a few minutes (inexact alarms).")
                if (s.preciseMode && !canExact && Build.VERSION.SDK_INT >= 31) {
                    OutlinedButton(onClick = {
                        ctx.startActivity(Intent(AndroidSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")))
                        refreshTick++
                    }) { Text("Grant exact-alarm access") }
                }
                Hint(if (canNotify) "Notifications allowed." else "Notifications are off. The schedule is kept.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!canNotify) OutlinedButton(onClick = {
                        if (Build.VERSION.SDK_INT >= 33) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        else ctx.startActivity(Intent(AndroidSettings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(AndroidSettings.EXTRA_APP_PACKAGE, ctx.packageName))
                    }) { Text("Allow notifications") }
                    OutlinedButton(onClick = { testResult = if (Notifier.showTest(ctx)) "Test notification sent." else "Couldn't show it: notifications are off." }) {
                        Text("Test notification")
                    }
                    OutlinedButton(onClick = { vm.run { refresh(full = true) }; refreshTick++; testResult = "Reminders rebuilt." }) { Text("Rebuild reminders") }
                }
                testResult?.let { Hint(it) }

                SectionTitle("Profiles")
            }
            items(state.profiles, key = { "pr" + it.id }) { p ->
                InfoCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Hint("${p.audiences.joinToString { Countries.name(it.code) }} · ${p.plans.size} formats" + if (p.paused) " · paused" else "")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onEditProfile(p.id) }) { Text("Edit") }
                        TextButton(onClick = { vm.run { saveProfile(p.copy(paused = !p.paused)) } }) { Text(if (p.paused) "Resume" else "Pause") }
                        if (state.profiles.size > 1) TextButton(onClick = { vm.run { deleteProfile(p.id) } }) { Text("Delete") }
                    }
                }
            }
            item {
                OutlinedButton(onClick = { onEditProfile(null) }, modifier = Modifier.padding(top = 8.dp)) { Text("Add profile") }
                SectionTitle("Research data")
                Hint("Presets v${vm.repo.presets.version} · ${vm.repo.presets.records.size} records · reviewed ${vm.repo.presets.reviewDate}. Works offline; no social sign-in needed.")
                Spacer(Modifier.height(32.dp))
            }
        }
    }
}
