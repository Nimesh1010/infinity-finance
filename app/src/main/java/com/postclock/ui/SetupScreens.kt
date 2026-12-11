package com.postclock.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.core.content.ContextCompat
import com.postclock.core.AppSettings
import com.postclock.core.AudienceCountry
import com.postclock.core.AudienceType
import com.postclock.core.AudienceZone
import com.postclock.core.Countries
import com.postclock.core.Country
import com.postclock.core.EditorialSuggestions
import com.postclock.core.Fmt
import com.postclock.core.Format
import com.postclock.core.FormatPlan
import com.postclock.core.MarketMode
import com.postclock.core.MinuteRange
import com.postclock.core.PersonalAnalytics
import com.postclock.core.Platform
import com.postclock.core.Profile
import com.postclock.core.QuietPolicy
import com.postclock.core.ScheduleMode
import com.postclock.core.Slot
import com.postclock.core.StoryTiming
import com.postclock.core.Topic
import com.postclock.core.hhmm
import com.postclock.core.short
import com.postclock.data.Repo
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.UUID

private fun newId() = UUID.randomUUID().toString().substring(0, 8)

fun defaultPlan(format: Format, today: LocalDate): FormatPlan = FormatPlan(
    id = newId(), format = format,
    mode = if (format.isLive) ScheduleMode.ONE_OFF else ScheduleMode.RECOMMENDED,
    perWeek = when { format.isLongVideo -> 1; format.platform == Platform.YOUTUBE -> 3; else -> 3 },
    oneOffDate = if (format.isLive) today.plusDays(7) else null,
    prepMinutes = if (format.isLongVideo) setOf(60) else setOf(15),
    uploadLeadMinutes = if (format.isLongVideo) 120 else null,
    createdOn = today
)

fun defaultAudience(repo: Repo, code: String, homeCountry: String, homeZone: String): AudienceCountry {
    val zones = repo.zones.zonesFor(code)
    val z = if (code == homeCountry && (homeZone in zones || zones.isEmpty())) homeZone else zones.firstOrNull() ?: "UTC"
    return AudienceCountry(code, listOf(AudienceZone(z)))
}

@Composable
fun SetupFlow(vm: MainViewModel, state: UiState, existing: Profile?, onboarding: Boolean, onDone: () -> Unit) {
    val repo = vm.repo
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    val phoneCountry = remember { Locale.getDefault().country.takeIf { it.length == 2 } ?: "LK" }
    val phoneZone = remember { ZoneId.systemDefault().id }
    var settings by remember {
        mutableStateOf(if (onboarding) state.settings.copy(homeCountry = phoneCountry, homeZone = phoneZone) else state.settings)
    }
    var draft by remember {
        mutableStateOf(existing ?: Profile(
            id = newId(), name = "My posts",
            audiences = listOf(defaultAudience(repo, settings.homeCountry, settings.homeCountry, settings.homeZone)),
            primaryCode = settings.homeCountry
        ))
    }
    val steps = if (onboarding) listOf(0, 1, 2, 3, 4) else listOf(1, 2, 3, 4)
    var idx by remember { mutableIntStateOf(0) }
    val step = steps[idx]
    var query by remember { mutableStateOf("") }
    var weightsOn by remember { mutableStateOf(draft.audiences.any { it.percent != null }) }
    val countries = remember { Countries.list(repo.zones) }

    fun save() {
        val s = settings
        val p = draft
        if (onboarding) vm.run { completeOnboarding(s.copy(remindersEnabled = true), p) } else vm.run { saveProfile(p, s) }
        onDone()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> save() }

    val titles = mapOf(0 to "Your home clock", 1 to "Your audience", 2 to "Your content", 3 to "Platforms & formats", 4 to "Schedule & preview")
    val canNext = when (step) {
        1 -> draft.audiences.isNotEmpty() && draft.audiences.all { it.zones.isNotEmpty() }
        3 -> draft.plans.isNotEmpty() && draft.name.isNotBlank()
        else -> true
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (onboarding) "Set up PostClock" else "Edit “${draft.name}”") },
                navigationIcon = {
                    if (!onboarding) IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (idx > 0) OutlinedButton(onClick = { idx--; query = "" }) { Text("Back") }
                    Spacer(Modifier.weight(1f))
                    if (idx < steps.lastIndex) {
                        Button(enabled = canNext, onClick = {
                            if (step == 0 && existing == null) {
                                val a = draft.audiences
                                if (a.size <= 1) draft = draft.copy(
                                    audiences = listOf(defaultAudience(repo, settings.homeCountry, settings.homeCountry, settings.homeZone)),
                                    primaryCode = settings.homeCountry
                                )
                            }
                            idx++; query = ""
                        }) { Text("Next") }
                    } else {
                        Button(onClick = {
                            val needs = onboarding && Build.VERSION.SDK_INT >= 33 &&
                                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                            if (needs) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else save()
                        }) { Text(if (onboarding) "Enable reminders" else "Save") }
                    }
                }
            }
        }
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            LinearProgressIndicator(progress = { (idx + 1f) / steps.size }, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
                item {
                    Text("Step ${idx + 1} of ${steps.size} · ${titles[step]}", style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary)
                }
                when (step) {
                    0 -> homeClockItems(repo, countries, settings, phoneCountry, phoneZone, query, { query = it }) { settings = it }
                    1 -> audienceItems(repo, countries, draft, settings, query, { query = it }, weightsOn, { weightsOn = it }) { draft = it }
                    2 -> contentItems(draft, today) { draft = it }
                    3 -> platformItems(repo, draft, settings, today) { draft = it }
                    4 -> scheduleItems(repo, draft, settings, today, { draft = it }) { settings = it }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------- step 0

fun LazyListScope.homeClockItems(
    repo: Repo, countries: List<Country>, settings: AppSettings, phoneCountry: String, phoneZone: String,
    query: String, onQuery: (String) -> Unit, onChange: (AppSettings) -> Unit
) {
    item {
        Text("Which country are you posting from?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        Hint("Suggested from your phone: ${Countries.name(phoneCountry)} · ${Countries.city(phoneZone)}. Correct either if needed.")
        InfoCard {
            Text("${Countries.name(settings.homeCountry)} / ${Countries.city(settings.homeZone)}", style = MaterialTheme.typography.titleMedium)
            Hint("Your home clock controls what you see and when quiet hours apply.")
        }
        val zones = (repo.zones.zonesFor(settings.homeCountry) + if (settings.homeCountry == phoneCountry) listOf(phoneZone) else emptyList()).distinct()
        if (zones.size > 1) {
            SectionTitle("City / time zone")
            ChipGroup(zones, setOf(settings.homeZone), { Countries.city(it) }) { onChange(settings.copy(homeZone = it)) }
        }
        SwitchRow("My clock follows the phone when I travel", settings.followPhone,
            "When on, your home clock switches to the phone's time zone automatically.") { onChange(settings.copy(followPhone = it)) }
        OutlinedTextField(query, onQuery, label = { Text("Search countries") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    val list = countries.filter { query.isBlank() || it.name.contains(query, true) || it.code.equals(query, true) }.take(80)
    items(list, key = { "h" + it.code }) { c ->
        Row(Modifier.fillMaxWidth().clickable { onChange(settings.copy(homeCountry = c.code, homeZone = c.zones.first())) }.padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected = c.code == settings.homeCountry, onClick = { onChange(settings.copy(homeCountry = c.code, homeZone = c.zones.first())) })
            Column { Text(c.name); Hint(c.zones.take(3).joinToString(", ") { Countries.city(it) } + if (c.zones.size > 3) "…" else "") }
        }
    }
}

@Composable
fun HomeClockScreen(vm: MainViewModel, state: UiState, onBack: () -> Unit) {
    var settings by remember { mutableStateOf(state.settings) }
    var query by remember { mutableStateOf("") }
    val countries = remember { Countries.list(vm.repo.zones) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Home clock") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            actions = { TextButton(onClick = { val s = settings; vm.run { saveSettings(s) }; onBack() }) { Text("Save") } })
    }) { inner ->
        LazyColumn(Modifier.padding(inner).fillMaxSize(), contentPadding = PaddingValues(16.dp)) {
            homeClockItems(vm.repo, countries, settings, Locale.getDefault().country, ZoneId.systemDefault().id, query, { query = it }) { settings = it }
        }
    }
}

// ---------------------------------------------------------------------------------------------- step 1

fun LazyListScope.audienceItems(
    repo: Repo, countries: List<Country>, draft: Profile, settings: AppSettings, query: String, onQuery: (String) -> Unit,
    weightsOn: Boolean, onWeights: (Boolean) -> Unit, onChange: (Profile) -> Unit
) {
    val home = settings.homeCountry
    fun setCodes(codes: List<String>) {
        val list = codes.distinct().map { c -> draft.audiences.firstOrNull { it.code == c } ?: defaultAudience(repo, c, home, settings.homeZone) }
        val primary = if (draft.primaryCode in codes) draft.primaryCode else codes.firstOrNull() ?: home
        onChange(draft.copy(audiences = list, primaryCode = primary))
    }
    item {
        Text("Who are you posting for?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        Hint("Shortcuts are setup suggestions. Edit the country chips before saving.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(false, { setCodes(listOf(home)) }, label = { Text("Local audience") })
            FilterChip(false, { setCodes(Countries.localPlusOverseas(home)) }, label = { Text("Local + overseas") })
            FilterChip(false, { setCodes(Countries.englishSpeaking) }, label = { Text("English-speaking countries") })
            FilterChip(false, { onQuery("") }, label = { Text("Custom") })
        }
        SectionTitle("Selected countries")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            draft.audiences.forEach { a ->
                FilterChip(true, { setCodes(draft.audiences.map { it.code } - a.code) }, label = { Text("${Countries.name(a.code)}  ✕") })
            }
        }
        if (draft.audiences.isEmpty()) Hint("Choose at least one country.")
        SwitchRow("Set audience percentages", weightsOn, "Off: every market counts equally.") { on ->
            onWeights(on)
            if (!on) onChange(draft.copy(audiences = draft.audiences.map { a -> a.copy(percent = null, zones = a.zones.map { it.copy(sharePercent = null) }) }))
        }
    }
    items(draft.audiences, key = { "a" + it.code }) { a ->
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Countries.name(a.code), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                RadioButton(selected = draft.primaryCode == a.code, onClick = { onChange(draft.copy(primaryCode = a.code)) })
                Text("Primary", style = MaterialTheme.typography.bodySmall)
            }
            val zones = repo.zones.zonesFor(a.code).ifEmpty { a.zones.map { it.zoneId } }
            fun update(n: AudienceCountry) = onChange(draft.copy(audiences = draft.audiences.map { if (it.code == a.code) n else it }))
            if (zones.size > 1) {
                Hint("This country spans several time zones. Which cities or zones do you target?")
                ChipGroup(zones, a.zones.map { it.zoneId }.toSet(), { Countries.city(it) }) { z ->
                    val has = a.zones.any { it.zoneId == z }
                    update(a.copy(zones = if (has) a.zones.filterNot { it.zoneId == z } else a.zones + AudienceZone(z)))
                }
                if (a.zones.isEmpty()) Hint("Pick at least one zone.")
            } else Hint(Countries.city(a.zones.firstOrNull()?.zoneId ?: zones.firstOrNull() ?: ""))
            if (weightsOn) {
                NumberField("% of audience (optional)", a.percent?.toInt(), Modifier.fillMaxWidth()) { update(a.copy(percent = it?.toDouble())) }
                if (a.zones.size > 1) {
                    Hint("Split across zones (blank = equal split)")
                    a.zones.forEach { z ->
                        NumberField("${Countries.city(z.zoneId)} %", z.sharePercent?.toInt(), Modifier.fillMaxWidth()) { v ->
                            update(a.copy(zones = a.zones.map { if (it.zoneId == z.zoneId) it.copy(sharePercent = v?.toDouble()) else it }))
                        }
                    }
                }
            }
        }
    }
    item {
        SectionTitle("Add countries")
        OutlinedTextField(query, onQuery, label = { Text("Search countries") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
    val chosen = draft.audiences.map { it.code }.toSet()
    val list = countries.filter { it.code !in chosen && (query.isBlank() || it.name.contains(query, true) || it.code.equals(query, true)) }.take(60)
    items(list, key = { "c" + it.code }) { c ->
        Row(Modifier.fillMaxWidth().clickable { setCodes(draft.audiences.map { it.code } + c.code) }.padding(vertical = 10.dp)) {
            Text("+  ${c.name}", Modifier.weight(1f))
            if (c.multiZone) Hint("${c.zones.size} zones")
        }
    }
}

// ---------------------------------------------------------------------------------------------- step 2

fun LazyListScope.contentItems(draft: Profile, today: LocalDate, onChange: (Profile) -> Unit) {
    item {
        Text("What do you create?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        SectionTitle("Topics")
        ChipGroup(Topic.entries, draft.topics, { it.label }) { t ->
            onChange(draft.copy(topics = if (t in draft.topics) draft.topics - t else draft.topics + t))
        }
        if (Topic.CUSTOM in draft.topics) {
            OutlinedTextField(draft.customTopic, { onChange(draft.copy(customTopic = it)) }, label = { Text("Custom topic") },
                singleLine = true, modifier = Modifier.fillMaxWidth())
        }
        SectionTitle("Audience")
        ChipGroup(AudienceType.entries, draft.audienceTypes, { it.label }) { t ->
            onChange(draft.copy(audienceTypes = if (t in draft.audienceTypes) draft.audienceTypes - t else draft.audienceTypes + t))
        }
        val sug = EditorialSuggestions.suggest(draft.topics, draft.audienceTypes)
        InfoCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Suggested formats", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Pill("Editorial suggestion")
            }
            Hint("Ideas based on your topics, not measured timing. Tick or untick; you can change platforms next.")
            if (sug.isEmpty()) Hint("Pick a topic to see suggestions.")
            val selected = draft.plans.map { it.format }.toSet()
            ChipGroup(sug, selected, { it.noun }) { f -> onChange(togglePlan(draft, f, today)) }
        }
    }
}

fun togglePlan(draft: Profile, f: Format, today: LocalDate): Profile =
    if (draft.plans.any { it.format == f }) draft.copy(plans = draft.plans.filterNot { it.format == f })
    else draft.copy(plans = draft.plans + defaultPlan(f, today))

// ---------------------------------------------------------------------------------------------- step 3

fun LazyListScope.platformItems(repo: Repo, draft: Profile, settings: AppSettings, today: LocalDate, onChange: (Profile) -> Unit) {
    item {
        Text("Choose platforms and formats", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        OutlinedTextField(draft.name, { onChange(draft.copy(name = it)) }, label = { Text("Profile name, e.g. Business Quotes") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        Hint("Each profile has its own audience, formats and reminders. A quote on an image is a photo.")
    }
    items(Platform.entries, key = { "p" + it.name }) { p ->
        Column(Modifier.padding(vertical = 6.dp)) {
            Text(p.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            ChipGroup(Format.of(p), draft.plans.map { it.format }.toSet(), { it.label }) { f -> onChange(togglePlan(draft, f, today)) }
        }
    }
    item {
        val codes = draft.audiences.map { it.code }
        val opt = repo.presets.optInRecords(codes)
        if (opt.isNotEmpty()) {
            SectionTitle("Optional research presets")
            opt.forEach { r ->
                val label = "${Countries.name(r.marketCodes.first())}: ${r.slots.first().let { s -> if (s.end == null) "${s.day.short()} ${hhmm(s.start)}" else "${hhmm(s.start)}–${hhmm(s.end)} (trial ${hhmm(s.appMinute)})" }}"
                val key = r.optIn ?: return@forEach
                SwitchRow("$label · ${r.tier.label}, ${r.sourceYear}", key in draft.optIns, "${r.measured} ${r.limitation ?: ""}") { on ->
                    onChange(draft.copy(optIns = if (on) draft.optIns + key else draft.optIns - key))
                }
            }
        }
        val platforms = draft.plans.map { it.format.platform }.toSet()
        val blocked = repo.presets.availability.filter { !it.available && it.country in codes && it.platform in platforms }
        if (blocked.isNotEmpty()) {
            SectionTitle("Platform availability")
            blocked.forEach { a ->
                val key = "${a.country}:${a.platform.name}"
                SwitchRow("Target ${Countries.name(a.country)} on ${a.platform.label}", key in draft.availabilityOverrides,
                    "Off by default. Entry dated ${a.asOf}: ${a.note}") { on ->
                    onChange(draft.copy(availabilityOverrides = if (on) draft.availabilityOverrides + key else draft.availabilityOverrides - key))
                }
            }
        }
        AnalyticsEditor(draft, settings, onChange)
    }
}

@Composable
fun AnalyticsEditor(draft: Profile, settings: AppSettings, onChange: (Profile) -> Unit) {
    SectionTitle("Your analytics (optional)")
    Hint("Enter peak times from your own insights, e.g. YouTube Studio's viewer-activity report (past 28 days), with the clock Studio displays. These come first.")
    draft.analytics.forEachIndexed { i, a ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${a.platform.label}: ${a.slots.joinToString { it.label() }} (${Countries.city(a.zoneId)})", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { onChange(draft.copy(analytics = draft.analytics.filterIndexed { j, _ -> j != i })) }) { Text("Remove") }
        }
    }
    var platform by remember { mutableStateOf(Platform.YOUTUBE) }
    var days by remember { mutableStateOf(setOf<DayOfWeek>()) }
    var from by remember { mutableStateOf<Int?>(null) }
    var to by remember { mutableStateOf<Int?>(null) }
    val zoneOptions = (listOf(settings.homeZone) + draft.audiences.flatMap { a -> a.zones.map { it.zoneId } } + "UTC").distinct()
    var zone by remember { mutableStateOf(settings.homeZone) }
    InfoCard {
        ChipGroup(Platform.entries, setOf(platform), { it.label }) { platform = it }
        Spacer(Modifier.height(4.dp))
        ChipGroup(DayOfWeek.entries, days, { it.short() }) { d -> days = if (d in days) days - d else days + d }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("From", from, Modifier.weight(1f)) { from = it }
            TimeField("To (blank = exact time)", to, Modifier.weight(1f)) { to = it }
        }
        Hint("Clock shown in your analytics")
        ChipGroup(zoneOptions, setOf(zone), { Countries.city(it) }) { zone = it }
        OutlinedButton(enabled = days.isNotEmpty() && from != null, onClick = {
            val f = from ?: return@OutlinedButton
            val slots = days.sorted().map { Slot(it, f, to) }
            onChange(draft.copy(analytics = draft.analytics + PersonalAnalytics(platform, emptySet(), slots, zone)))
            days = emptySet(); from = null; to = null
        }) { Text("Add analytics times") }
    }
}

// ---------------------------------------------------------------------------------------------- step 4

fun LazyListScope.scheduleItems(
    repo: Repo, draft: Profile, settings: AppSettings, today: LocalDate, onChange: (Profile) -> Unit, onSettings: (AppSettings) -> Unit
) {
    item {
        Text("When should we remind you?", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
        Hint("Days refer to ${Countries.name(draft.primaryCode)}'s calendar (your primary market).")
        SectionTitle("Quiet hours (optional, ${Countries.city(settings.homeZone)} time)")
        QuietEditor(settings, onSettings)
    }
    items(draft.plans, key = { "plan" + it.id }) { plan ->
        PlanEditor(repo, draft, plan, today) { np -> onChange(draft.copy(plans = draft.plans.map { if (it.id == np.id) np else it })) }
    }
    item {
        SectionTitle("Preview: next 7 days")
        Hint("Times in your clock and the audience's clock. Notifications start after you enable them.")
    }
    val preview = runCatching { repo.planner.plan(draft, settings, Instant.now(), 7) }.getOrNull()
    if (preview != null) {
        if (preview.occurrences.isEmpty()) item { Hint("No posts fall in the next 7 days with these choices.") }
        items(preview.occurrences, key = { "pv" + it.id }) { o -> OccurrenceRow(o, settings, null) }
        if (preview.warnings.isNotEmpty()) item {
            InfoCard(container = MaterialTheme.colorScheme.secondaryContainer) { preview.warnings.take(6).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } }
        }
    }
    item { Spacer(Modifier.height(48.dp)) }
}

@Composable
fun QuietEditor(settings: AppSettings, onSettings: (AppSettings) -> Unit) {
    var from by remember { mutableStateOf(settings.quietHours?.start) }
    var to by remember { mutableStateOf(settings.quietHours?.end) }
    fun push(f: Int?, t: Int?) {
        onSettings(settings.copy(quietHours = if (f != null && t != null && f != t) MinuteRange(f, t) else null))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeField("Quiet from", from, Modifier.weight(1f)) { from = it; push(it, to) }
        TimeField("Quiet until", to, Modifier.weight(1f)) { to = it; push(from, it) }
    }
    if (settings.quietHours != null) {
        Hint("If a post falls in quiet hours:")
        ChipGroup(QuietPolicy.entries, setOf(settings.quietPolicy), { it.label }) { onSettings(settings.copy(quietPolicy = it)) }
    }
}

@Composable
fun PlanEditor(repo: Repo, profile: Profile, plan: FormatPlan, today: LocalDate, onChange: (FormatPlan) -> Unit) {
    val primaryZone = profile.primary.zones.firstOrNull()?.zoneId ?: "UTC"
    InfoCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${plan.format.platform.label} · ${plan.format.label}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Pill("Measured timing")
        }
        ChipGroup(ScheduleMode.entries, setOf(plan.mode), { it.label }) { onChange(plan.copy(mode = it)) }
        when (plan.mode) {
            ScheduleMode.RECOMMENDED -> {
                Stepper("Posts per week", plan.perWeek, 1, 7) { onChange(plan.copy(perWeek = it)) }
                val days = runCatching { repo.planner.recommendedDays(profile, plan) }.getOrDefault(emptyList())
                Hint("Recommended days: ${days.joinToString { it.short() }}")
            }
            ScheduleMode.WEEKDAYS -> ChipGroup(DayOfWeek.entries, plan.weekdays, { it.short() }) { d ->
                onChange(plan.copy(weekdays = if (d in plan.weekdays) plan.weekdays - d else plan.weekdays + d))
            }
            ScheduleMode.ONE_OFF -> DateField("Date (yyyy-mm-dd)", plan.oneOffDate ?: today) { onChange(plan.copy(oneOffDate = it)) }
            ScheduleMode.EVERY_DAY -> Hint("Every day, using each day's own research time.")
        }
        if (plan.format.isStory) {
            Hint("Stories were not measured.")
            ChipGroup(StoryTiming.entries, setOf(plan.storyTiming), { if (it == StoryTiming.MANUAL) "Manual time" else "Feed-based estimate" }) {
                onChange(plan.copy(storyTiming = it))
            }
        }
        TimeField(if (plan.format.isLive) "Event time" else "Your own time (optional)", plan.userTime, Modifier.fillMaxWidth()) {
            onChange(plan.copy(userTime = it))
        }
        Hint("On ${Countries.city(primaryZone)} time. Leave blank to use research suggestions.")
        var hFrom by remember(plan.id) { mutableStateOf(plan.postingHours?.start) }
        var hTo by remember(plan.id) { mutableStateOf(plan.postingHours?.end) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("Available from", hFrom, Modifier.weight(1f)) { hFrom = it; onChange(plan.copy(postingHours = range(it, hTo))) }
            TimeField("until", hTo, Modifier.weight(1f)) { hTo = it; onChange(plan.copy(postingHours = range(hFrom, it))) }
        }
        Hint("Your posting hours on your home clock (blank = any time).")
        SwitchRow("Reminder at publish time", plan.publishAlert) { onChange(plan.copy(publishAlert = it)) }
        Text("Preparation reminders", style = MaterialTheme.typography.bodyMedium)
        ChipGroup(listOf(15, 30, 60), plan.prepMinutes, { "$it min before" }) { m ->
            onChange(plan.copy(prepMinutes = if (m in plan.prepMinutes) plan.prepMinutes - m else plan.prepMinutes + m))
        }
        if (plan.format.isLongVideo) {
            NumberField("Upload lead time (minutes before publishing)", plan.uploadLeadMinutes, Modifier.fillMaxWidth()) {
                onChange(plan.copy(uploadLeadMinutes = it))
            }
        }
        if (profile.audiences.size > 1) {
            Hint("Several markets")
            ChipGroup(MarketMode.entries, setOf(plan.marketMode), { it.label }) { onChange(plan.copy(marketMode = it)) }
        }
        OutlinedTextField(plan.title, { onChange(plan.copy(title = it)) }, label = { Text("Content title (optional)") },
            singleLine = true, modifier = Modifier.fillMaxWidth())
        SwitchRow("Active", plan.enabled, "Pause this format without deleting it.") { onChange(plan.copy(enabled = it)) }
    }
}

private fun range(a: Int?, b: Int?): MinuteRange? = if (a != null && b != null && a != b) MinuteRange(a, b) else null

@Composable
fun DateField(label: String, value: LocalDate, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (LocalDate) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    var err by remember { mutableStateOf(false) }
    OutlinedTextField(text, { t ->
        text = t
        val d = runCatching { LocalDate.parse(t.trim()) }.getOrNull()
        err = d == null
        if (d != null) onChange(d)
    }, label = { Text(label) }, isError = err, singleLine = true, modifier = modifier)
}

@Composable
fun OccurrenceRow(o: com.postclock.core.Occurrence, settings: AppSettings, onClick: (() -> Unit)?) {
    val home = Countries.safeZone(settings.homeZone)
    val aud = Countries.safeZone(o.anchorZone)
    val m = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    Column(m.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(o.title.ifBlank { o.format.noun }, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            TierPill(o.tier)
        }
        Text(Fmt.clockLine(o.publishAt, home), style = MaterialTheme.typography.bodyMedium)
        if (aud.id != home.id) Hint("Audience: " + Fmt.clockLine(o.publishAt, aud, withAbbr = true))
        Hint(o.reason)
        o.quietNote?.let { Hint("Quiet hours: $it") }
        if (o.status != com.postclock.core.OccStatus.PENDING) Pill(o.status.label)
        HorizontalDivider(Modifier.padding(top = 8.dp))
    }
}
