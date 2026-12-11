package com.postclock.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.postclock.core.AppSettings
import com.postclock.core.AudienceCountry
import com.postclock.core.AudienceType
import com.postclock.core.AudienceZone
import com.postclock.core.CountryCatalog
import com.postclock.core.CountryEntry
import com.postclock.core.Countries
import com.postclock.core.Fmt
import com.postclock.core.Format
import com.postclock.core.FormatPlan
import com.postclock.core.MarketMode
import com.postclock.core.MinuteRange
import com.postclock.core.Occurrence
import com.postclock.core.PersonalAnalytics
import com.postclock.core.Platform
import com.postclock.core.Profile
import com.postclock.core.QuietPolicy
import com.postclock.core.ScheduleMode
import com.postclock.core.Slot
import com.postclock.core.StoryTiming
import com.postclock.core.Topic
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
    perWeek = if (format.isLongVideo) 1 else 3,
    oneOffDate = if (format.isLive) today.plusDays(7) else null,
    uploadLeadMinutes = if (format.isLongVideo) 120 else null,
    createdOn = today
)

/** Optional starter templates; they only tick formats and a topic. */
enum class Template(val label: String, val topic: Topic, val formats: List<Format>) {
    QUOTES("Business Quotes", Topic.BUSINESS_QUOTES, listOf(Format.FB_PHOTO, Format.IG_PHOTO, Format.PIN_IMAGE)),
    COMEDY("Silent Comedy", Topic.COMEDY, listOf(Format.YT_SHORT, Format.FB_REEL, Format.IG_REEL, Format.TT_VIDEO)),
    PSYCH("Psychology/Education", Topic.PSYCH_EDU, listOf(Format.YT_SHORT, Format.YT_LONG, Format.IG_CAROUSEL, Format.TT_VIDEO))
}

fun targetFor(repo: Repo, code: String): AudienceCountry =
    AudienceCountry(code, listOfNotNull(repo.zones.zonesFor(code).firstOrNull()?.let { AudienceZone(it) }))

private fun newDraft(repo: Repo): Profile {
    val phone = Locale.getDefault().country.uppercase()
    val page = if (repo.catalog.get(phone) != null) phone else "US"
    return Profile(id = newId(), name = "My page", audiences = emptyList(), primaryCode = "", pageCountry = page, pageCountryConfirmed = false)
}

/**
 * Setup: 1) page country, 2) target countries, 3) formats, then a review of the next 7 days.
 * Choices live in [draft] for the whole flow, so Back, search and page-country edits never lose them.
 */
@Composable
fun SetupFlow(vm: MainViewModel, state: UiState, existing: Profile?, onboarding: Boolean, startStep: Int, onDone: () -> Unit) {
    val repo = vm.repo
    val ctx = LocalContext.current
    val today = remember { LocalDate.now() }
    var draft by remember { mutableStateOf(existing ?: (if (onboarding) state.draft else null) ?: newDraft(repo)) }
    var settings by remember { mutableStateOf(state.settings) }
    var step by remember { mutableIntStateOf(startStep) }
    var pageQuery by remember { mutableStateOf("") }
    var targetQuery by remember { mutableStateOf("") }

    LaunchedEffect(draft) { if (onboarding) { val d = draft; vm.run { saveDraft(d) } } }

    fun save() {
        val s = settings
        val p = draft.copy(primaryCode = draft.primary?.code ?: "")
        if (onboarding) vm.run { completeOnboarding(s.copy(remindersEnabled = true), p) } else vm.run { saveProfile(p, s) }
        onDone()
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> save() }
    fun back() { if (step > 0) step-- else if (!onboarding) onDone() }
    BackHandler(enabled = step > 0 || !onboarding) { back() }

    val heading = when (step) {
        0 -> "Where is your page or channel based?"
        1 -> "Which countries do you want to reach?"
        2 -> "What do you want to post?"
        else -> if (onboarding) "Your next 7 days" else draft.name
    }
    val formatsCount = draft.plans.size
    val mainLabel = when (step) {
        0 -> "Confirm ${repo.catalog.name(draft.pageCountry)}"
        1 -> "Continue (${draft.audiences.size} selected)"
        2 -> "Continue ($formatsCount ${if (formatsCount == 1) "format" else "formats"})"
        else -> if (onboarding) "Turn on reminders" else "Save"
    }
    val mainEnabled = when (step) {
        0 -> repo.catalog.get(draft.pageCountry) != null
        1 -> draft.audiences.isNotEmpty() && draft.audiences.all { it.zones.isNotEmpty() }
        2 -> draft.plans.isNotEmpty()
        else -> draft.audiences.isNotEmpty() && draft.plans.isNotEmpty()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (onboarding) "Set up PostClock" else "Edit profile") },
                navigationIcon = {
                    if (step > 0 || !onboarding) IconButton(onClick = { back() }, modifier = Modifier.testTag("back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    enabled = mainEnabled,
                    onClick = {
                        when (step) {
                            0 -> { draft = draft.copy(pageCountryConfirmed = true); step = if (onboarding || existing == null) 1 else 3 }
                            1 -> { if (draft.primary == null || draft.audiences.none { it.code == draft.primaryCode }) draft = draft.copy(primaryCode = draft.audiences.first().code); step = if (onboarding || existing == null) 2 else 3 }
                            2 -> step = 3
                            else -> {
                                val needs = Build.VERSION.SDK_INT >= 33 &&
                                    ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                                if (needs) permission.launch(Manifest.permission.POST_NOTIFICATIONS) else save()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp).testTag("continue")
                ) { Text(mainLabel, style = MaterialTheme.typography.titleMedium) }
            }
        }
    ) { inner ->
        Column(Modifier.padding(inner).fillMaxSize()) {
            LinearProgressIndicator(progress = { (step + 1f) / 4f }, modifier = Modifier.fillMaxWidth())
            LazyColumn(Modifier.fillMaxSize().testTag("setup-list"), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)) {
                item {
                    Text(heading, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.testTag("heading"))
                }
                when (step) {
                    0 -> pageCountryItems(repo.catalog, draft.pageCountry, pageQuery, { pageQuery = it }) { code -> draft = draft.copy(pageCountry = code) }
                    1 -> targetItems(repo, draft, targetQuery, { targetQuery = it }, onChangePage = { step = 0 }) { draft = it }
                    2 -> formatItems(draft, today) { draft = it }
                    else -> reviewItems(repo, draft, settings, today, onChangeStep = { step = it }, onChange = { draft = it }) { settings = it }
                }
            }
        }
    }
}

// ============================================================================================== country rows

@Composable
private fun CountryRow(entry: CountryEntry, selected: Boolean, multi: Boolean, tag: String, onClick: () -> Unit) {
    val m = if (multi) Modifier.toggleable(value = selected, onValueChange = { onClick() }, role = Role.Checkbox)
    else Modifier.selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
    Row(m.fillMaxWidth().heightIn(min = 56.dp).testTag(tag).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (multi) Checkbox(checked = selected, onCheckedChange = null) else RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(entry.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(entry.iso2, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun LazyListScope.countryList(
    catalog: CountryCatalog, query: String, prefix: String, isSelected: (String) -> Boolean, multi: Boolean, onClick: (String) -> Unit
) {
    if (query.isBlank()) {
        item { SectionTitle("Popular") }
        items(catalog.popular, key = { "$prefix-pop-${it.iso2}" }) { c ->
            CountryRow(c, isSelected(c.iso2), multi, "$prefix-pop-${c.iso2}") { onClick(c.iso2) }
        }
        item { SectionTitle("All countries and territories (A–Z)") }
        items(catalog.alphabetical, key = { "$prefix-${it.iso2}" }) { c ->
            CountryRow(c, isSelected(c.iso2), multi, "$prefix-${c.iso2}") { onClick(c.iso2) }
        }
    } else {
        val results = catalog.search(query)
        if (results.isEmpty()) item { Hint("No country matches “$query”.") }
        itemsIndexed(results, key = { _, c -> "$prefix-r-${c.iso2}" }) { i, c ->
            CountryRow(c, isSelected(c.iso2), multi, "$prefix-result-$i") { onClick(c.iso2) }
        }
    }
}

@Composable
private fun SearchField(query: String, tag: String, onQuery: (String) -> Unit) {
    OutlinedTextField(
        value = query, onValueChange = onQuery, singleLine = true,
        label = { Text("Search country, code or alias") },
        trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Filled.Close, "Clear search") } },
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag(tag)
    )
}

// ============================================================================================== 1 page country

fun LazyListScope.pageCountryItems(catalog: CountryCatalog, page: String, query: String, onQuery: (String) -> Unit, onPick: (String) -> Unit) {
    item {
        Text("Choose the country for this Facebook Page, YouTube channel or creator profile.", style = MaterialTheme.typography.bodyMedium)
        Hint("This describes the page. Reminders use your phone's time zone (${Countries.city(ZoneId.systemDefault().id)}) automatically.")
        SearchField(query, "page-search", onQuery)
    }
    countryList(catalog, query, "page", { it == page }, multi = false, onClick = onPick)
}

// ============================================================================================== 2 targets

fun LazyListScope.targetItems(
    repo: Repo, draft: Profile, query: String, onQuery: (String) -> Unit, onChangePage: () -> Unit, onChange: (Profile) -> Unit
) {
    val catalog = repo.catalog
    val selected = draft.audiences.map { it.code }
    fun toggle(code: String) {
        val list = if (code in selected) draft.audiences.filterNot { it.code == code } else draft.audiences + targetFor(repo, code)
        onChange(draft.copy(audiences = list, primaryCode = if (list.any { it.code == draft.primaryCode }) draft.primaryCode else list.firstOrNull()?.code ?: ""))
    }
    fun add(codes: List<String>) {
        val list = draft.audiences + codes.filter { it !in selected }.map { targetFor(repo, it) }
        onChange(draft.copy(audiences = list, primaryCode = if (list.any { it.code == draft.primaryCode }) draft.primaryCode else list.firstOrNull()?.code ?: ""))
    }
    item {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Page based in ${catalog.name(draft.pageCountry)}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onChangePage, modifier = Modifier.testTag("change-page")) { Text("Change") }
        }
        SearchField(query, "target-search", onQuery)
        if (draft.audiences.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                draft.audiences.forEach { a ->
                    InputChip(selected = true, onClick = { toggle(a.code) }, label = { Text(catalog.name(a.code)) },
                        trailingIcon = { Icon(Icons.Filled.Close, "Remove ${catalog.name(a.code)}") },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("chip-${a.code}"))
                }
            }
        }
        // While searching, keep results right under the field so they stay above the keyboard.
        if (query.isBlank()) {
            Hint("Only the countries you select get posting times and reminders.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (draft.pageCountry !in selected && catalog.get(draft.pageCountry) != null)
                    AssistChip(onClick = { add(listOf(draft.pageCountry)) }, label = { Text("Add ${catalog.name(draft.pageCountry)}") },
                        modifier = Modifier.testTag("suggest-page"))
                if (!selected.containsAll(listOf("US", "GB")))
                    AssistChip(onClick = { add(listOf("US", "GB")) }, label = { Text("Add US + UK") }, modifier = Modifier.testTag("suggest-usuk"))
            }
            if (draft.audiences.isEmpty()) Hint("No countries selected yet.")
            draft.audiences.forEach { a -> ZoneReference(repo, a) { n -> onChange(draft.copy(audiences = draft.audiences.map { if (it.code == a.code) n else it })) } }
        }
    }
    countryList(catalog, query, "target", { it in selected }, multi = true, onClick = { toggle(it) })
}

/** "United States · Eastern (New York) · Change". Single-zone countries are set automatically. */
@Composable
fun ZoneReference(repo: Repo, a: AudienceCountry, onChange: (AudienceCountry) -> Unit) {
    val zones = repo.zones.zonesFor(a.code)
    var open by remember { mutableStateOf(false) }
    if (zones.size <= 1 && a.zones.isNotEmpty()) return
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = true }.testTag("zone-${a.code}"), verticalAlignment = Alignment.CenterVertically) {
        val label = if (a.zones.isEmpty()) "Choose a time zone" else a.zones.joinToString(", ") { Countries.city(it.zoneId) }
        Text("${repo.catalog.name(a.code)} · $label", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("Change", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
    }
    if (open) {
        val options = zones.ifEmpty { ZoneId.getAvailableZoneIds().filter { it.contains('/') && !it.startsWith("Etc/") && !it.startsWith("SystemV/") }.sorted() }
        var filter by remember { mutableStateOf("") }
        var chosen by remember { mutableStateOf(a.zones.map { it.zoneId }.toSet()) }
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(if (zones.isEmpty()) "Time zone for ${repo.catalog.name(a.code)}" else "Cities in ${repo.catalog.name(a.code)}") },
            text = {
                Column {
                    if (zones.isEmpty()) OutlinedTextField(filter, { filter = it }, label = { Text("Search IANA zones") }, singleLine = true)
                    else Hint("Pick one, or several cities if your audience is spread out.")
                    LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(options.filter { filter.isBlank() || it.contains(filter, true) }.take(200)) { z ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(z in chosen, onValueChange = {
                                chosen = if (zones.isEmpty()) setOf(z) else if (z in chosen) chosen - z else chosen + z
                            }, role = Role.Checkbox), verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(checked = z in chosen, onCheckedChange = null)
                                Spacer(Modifier.width(8.dp))
                                Text(Countries.city(z))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = chosen.isNotEmpty(), onClick = {
                    onChange(a.copy(zones = options.filter { it in chosen }.map { z -> a.zones.firstOrNull { it.zoneId == z } ?: AudienceZone(z) }))
                    open = false
                }) { Text("Done") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    }
}

// ============================================================================================== 3 formats

fun togglePlan(draft: Profile, f: Format, today: LocalDate): Profile =
    if (draft.plans.any { it.format == f }) draft.copy(plans = draft.plans.filterNot { it.format == f })
    else draft.copy(plans = draft.plans + defaultPlan(f, today))

fun LazyListScope.formatItems(draft: Profile, today: LocalDate, onChange: (Profile) -> Unit) {
    item {
        OutlinedTextField(draft.name, { onChange(draft.copy(name = it)) }, label = { Text("Profile name (page or channel)") },
            singleLine = true, modifier = Modifier.fillMaxWidth().testTag("profile-name"))
        Hint("Optional templates")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Template.entries.forEach { t ->
                AssistChip(onClick = {
                    var d = draft.copy(topics = draft.topics + t.topic)
                    t.formats.forEach { f -> if (d.plans.none { it.format == f }) d = d.copy(plans = d.plans + defaultPlan(f, today)) }
                    if (draft.name == "My page" || draft.name.isBlank()) d = d.copy(name = t.label)
                    onChange(d)
                }, label = { Text(t.label) })
            }
        }
    }
    items(Platform.entries, key = { "pl-" + it.name }) { p -> PlatformCard(draft, p, today, onChange) }
    item {
        var more by remember { mutableStateOf(false) }
        TextButton(onClick = { more = !more }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (more) "Hide more options" else "More options: topics and audience type") }
        if (more) {
            Text("Topics", style = MaterialTheme.typography.titleSmall)
            ChipGroup(Topic.entries, draft.topics, { it.label }) { t -> onChange(draft.copy(topics = if (t in draft.topics) draft.topics - t else draft.topics + t)) }
            Text("Audience type", style = MaterialTheme.typography.titleSmall)
            ChipGroup(AudienceType.entries, draft.audienceTypes, { it.label }) { t ->
                onChange(draft.copy(audienceTypes = if (t in draft.audienceTypes) draft.audienceTypes - t else draft.audienceTypes + t))
            }
            Hint("Editorial suggestions only; they never change measured timing.")
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PlatformCard(draft: Profile, p: Platform, today: LocalDate, onChange: (Profile) -> Unit) {
    val chosen = draft.plans.filter { it.format.platform == p }
    var open by remember(p) { mutableStateOf(chosen.isNotEmpty()) }
    InfoCard {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { open = !open }.testTag("platform-${p.name}"), verticalAlignment = Alignment.CenterVertically) {
            Text(p.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (chosen.isNotEmpty()) Pill("${chosen.size} selected")
            Text(if (open) "  ▲" else "  ▼")
        }
        if (open) Format.of(p).forEach { f ->
            val plan = draft.plans.firstOrNull { it.format == f }
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(plan != null, onValueChange = { onChange(togglePlan(draft, f, today)) }, role = Role.Checkbox)
                .testTag("format-${f.name}"), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = plan != null, onCheckedChange = null)
                Spacer(Modifier.width(8.dp))
                Text(f.label)
            }
            if (plan != null) ScheduleEditor(draft, plan, today) { np -> onChange(draft.copy(plans = draft.plans.map { if (it.id == np.id) np else it })) }
        }
    }
}

@Composable
fun ScheduleEditor(profile: Profile, plan: FormatPlan, today: LocalDate, onChange: (FormatPlan) -> Unit) {
    Column(Modifier.padding(start = 12.dp, bottom = 8.dp)) {
        ChipGroup(ScheduleMode.entries, setOf(plan.mode), { it.label }) { onChange(plan.copy(mode = it)) }
        when (plan.mode) {
            ScheduleMode.RECOMMENDED -> Stepper("Posts per week", plan.perWeek, 1, 7) { onChange(plan.copy(perWeek = it)) }
            ScheduleMode.WEEKDAYS -> ChipGroup(DayOfWeek.entries, plan.weekdays, { it.short() }) { d ->
                onChange(plan.copy(weekdays = if (d in plan.weekdays) plan.weekdays - d else plan.weekdays + d))
            }
            ScheduleMode.ONE_OFF -> DateField("Date (yyyy-mm-dd, target's calendar)", plan.oneOffDate ?: today) { onChange(plan.copy(oneOffDate = it)) }
            ScheduleMode.EVERY_DAY -> Hint("Every day, each day's own research time.")
        }
        if (plan.format.isStory) ChipGroup(StoryTiming.entries, setOf(plan.storyTiming), { if (it == StoryTiming.MANUAL) "Manual time" else "Feed-based estimate" }) {
            onChange(plan.copy(storyTiming = it))
        }
        if (plan.format.isLive || plan.format.isStory && plan.storyTiming == StoryTiming.MANUAL) {
            val zone = profile.primary?.zones?.firstOrNull()?.zoneId ?: "UTC"
            TimeField(if (plan.format.isLive) "Event time (${Countries.city(zone)})" else "Story time (${Countries.city(zone)})", plan.userTime, Modifier.fillMaxWidth()) {
                onChange(plan.copy(userTime = it))
            }
        }
    }
}

// ============================================================================================== review

fun LazyListScope.reviewItems(
    repo: Repo, draft: Profile, settings: AppSettings, today: LocalDate,
    onChangeStep: (Int) -> Unit, onChange: (Profile) -> Unit, onSettings: (AppSettings) -> Unit
) {
    val catalog = repo.catalog
    item {
        SummaryRow("Page country", catalog.name(draft.pageCountry), "change-page") { onChangeStep(0) }
        if (!draft.pageCountryConfirmed) Hint("Please confirm where this page is based.")
        SummaryRow("Target countries", draft.audiences.joinToString { catalog.name(it.code) }.ifBlank { "None" }, "change-targets") { onChangeStep(1) }
        SummaryRow("Formats", draft.plans.joinToString { it.format.noun }.ifBlank { "None" }, "change-formats") { onChangeStep(2) }
        SectionTitle("Next 7 days")
        Hint("Your time is ${Countries.city(ZoneId.systemDefault().id)} (from your phone).")
    }
    val eff = settings.copy(homeZone = ZoneId.systemDefault().id)
    val preview = runCatching { repo.planner.plan(draft, eff, Instant.now(), 7) }.getOrNull()
    if (preview != null) {
        if (preview.occurrences.isEmpty()) item { Hint("No posts fall in the next 7 days with these choices.") }
        items(preview.occurrences, key = { "pv" + it.id }) { o -> UploadCard(o, null, draft.topics) }
        if (preview.warnings.isNotEmpty()) item {
            InfoCard(container = MaterialTheme.colorScheme.secondaryContainer) { preview.warnings.take(6).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) } }
        }
    }
    item {
        var more by remember { mutableStateOf(false) }
        TextButton(onClick = { more = !more }, modifier = Modifier.heightIn(min = 48.dp).testTag("more-options")) {
            Text(if (more) "Hide more options" else "More options")
        }
        if (more) MoreOptions(repo, draft, settings, onChange, onSettings)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SummaryRow(label: String, value: String, tag: String, onChange: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        TextButton(onClick = onChange, modifier = Modifier.testTag(tag)) { Text("Change") }
    }
    HorizontalDivider()
}

/** Leads with the phone time; target country, local day/time, city and format beneath. */
@Composable
fun UploadCard(o: Occurrence, onClick: (() -> Unit)?, topics: Set<Topic> = emptySet()) {
    val phone = ZoneId.systemDefault()
    val aud = Countries.safeZone(o.anchorZone)
    val m = if (onClick != null) Modifier.clickable { onClick() } else Modifier
    InfoCard(m) {
        Text("${Fmt.timeDate(o.publishAt, phone)} · Your time", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        val markets = o.markets.ifEmpty { o.matched }.filter { it != "ACCOUNT" }
        Text("${o.format.displayNoun(topics).replaceFirstChar { it.uppercase() }} · ${markets.joinToString { Countries.name(it) }.ifBlank { "All markets" }}",
            style = MaterialTheme.typography.bodyLarge)
        if (o.title.isNotBlank()) Text(o.title, style = MaterialTheme.typography.bodyMedium)
        Text("${Fmt.timeDate(o.publishAt, aud)} · ${Countries.city(aud.id)} (${Fmt.abbreviation(o.publishAt, aud)})", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box2 { TierPill(o.tier) }
            if (o.status != com.postclock.core.OccStatus.PENDING) { Spacer(Modifier.width(6.dp)); Pill(o.status.label) }
            if (!o.reminderOn) { Spacer(Modifier.width(6.dp)); Pill("Reminder off") }
        }
        Hint(o.reason)
        o.limitations.firstOrNull()?.let { Hint(it) }
        o.quietNote?.let { Hint(it) }
    }
}

@Composable private fun Box2(content: @Composable () -> Unit) { Row(Modifier.testTag("tier-label")) { content() } }

@Composable
private fun MoreOptions(repo: Repo, draft: Profile, settings: AppSettings, onChange: (Profile) -> Unit, onSettings: (AppSettings) -> Unit) {
    val catalog = repo.catalog
    SectionTitle("Quiet hours (your time)")
    QuietEditor(settings, onSettings)

    if (draft.audiences.size > 1) {
        SectionTitle("Several target countries")
        Hint("Primary market (wins ties for shared uploads)")
        ChipGroup(draft.audiences.map { it.code }, setOf(draft.primaryCode), { catalog.name(it) }) { onChange(draft.copy(primaryCode = it)) }
        Hint("Audience weights (optional, %). Weights only rank shared times; no market is ever dropped.")
        draft.audiences.forEach { a ->
            NumberField("${catalog.name(a.code)} %", a.percent?.toInt(), Modifier.fillMaxWidth()) { v ->
                onChange(draft.copy(audiences = draft.audiences.map { if (it.code == a.code) it.copy(percent = v?.toDouble()) else it }))
            }
        }
    }

    SectionTitle("Alerts per format")
    draft.plans.forEach { plan ->
        PlanAlerts(draft, plan) { np -> onChange(draft.copy(plans = draft.plans.map { if (it.id == np.id) np else it })) }
    }

    val codes = draft.audiences.map { it.code }
    val opt = repo.presets.optInRecords(codes)
    if (opt.isNotEmpty()) {
        SectionTitle("Optional research")
        opt.forEach { r ->
            val key = r.optIn ?: return@forEach
            val s = r.slots.first()
            val label = "${catalog.name(r.marketCodes.first())}: " + if (s.end == null) "${s.day.short()} ${com.postclock.core.hhmm(s.start)}" else "${com.postclock.core.hhmm(s.start)}–${com.postclock.core.hhmm(s.end)} (trial ${com.postclock.core.hhmm(s.appMinute)})"
            SwitchRow("$label · ${r.tier.label}, ${r.sourceYear}", key in draft.optIns, "${r.measured} ${r.limitation ?: ""}") { on ->
                onChange(draft.copy(optIns = if (on) draft.optIns + key else draft.optIns - key))
            }
        }
    }
    val platforms = draft.plans.map { it.format.platform }.toSet()
    repo.presets.availability.filter { !it.available && it.country in codes && it.platform in platforms }.forEach { a ->
        val key = "${a.country}:${a.platform.name}"
        SwitchRow("Target ${catalog.name(a.country)} on ${a.platform.label}", key in draft.availabilityOverrides, "Off by default. Entry dated ${a.asOf}: ${a.note}") { on ->
            onChange(draft.copy(availabilityOverrides = if (on) draft.availabilityOverrides + key else draft.availabilityOverrides - key))
        }
    }
    AnalyticsEditor(draft, onChange)
    SectionTitle("Sources")
    Hint("Research presets v${repo.presets.version}, reviewed ${repo.presets.reviewDate}. Each post's “Why this time?” lists its source and the full published window.")
}

@Composable
private fun PlanAlerts(profile: Profile, plan: FormatPlan, onChange: (FormatPlan) -> Unit) {
    InfoCard {
        Text("${plan.format.platform.label} · ${plan.format.label}", style = MaterialTheme.typography.titleSmall)
        SwitchRow("Alert at publish time", plan.publishAlert) { onChange(plan.copy(publishAlert = it)) }
        Text("Preparation alerts")
        val custom = plan.prepMinutes.filter { it !in listOf(15, 30, 60) }
        ChipGroup(listOf(15, 30, 60), plan.prepMinutes, { "$it min" }) { m -> onChange(plan.copy(prepMinutes = if (m in plan.prepMinutes) plan.prepMinutes - m else plan.prepMinutes + m)) }
        NumberField("Custom preparation (minutes)", custom.firstOrNull(), Modifier.fillMaxWidth()) { v ->
            onChange(plan.copy(prepMinutes = plan.prepMinutes.filter { it in listOf(15, 30, 60) }.toSet() + listOfNotNull(v?.takeIf { it in 1..1440 })))
        }
        if (plan.format.isLongVideo || plan.format.isLive) {
            NumberField("Upload lead time (minutes before publishing)", plan.uploadLeadMinutes, Modifier.fillMaxWidth()) { onChange(plan.copy(uploadLeadMinutes = it)) }
        }
        if (profile.audiences.size > 1) {
            ChipGroup(MarketMode.entries.filter { it != MarketMode.ROTATE }, setOf(plan.marketMode), { it.label }) { onChange(plan.copy(marketMode = it)) }
            if (plan.marketMode == MarketMode.ONE_MARKET) {
                ChipGroup(profile.audiences.map { it.code }, setOfNotNull(plan.marketCode ?: profile.primaryCode), { Countries.name(it) }) {
                    onChange(plan.copy(marketCode = it))
                }
            }
        }
        var hFrom by remember(plan.id) { mutableStateOf(plan.postingHours?.start) }
        var hTo by remember(plan.id) { mutableStateOf(plan.postingHours?.end) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("I can post from", hFrom, Modifier.weight(1f)) { hFrom = it; onChange(plan.copy(postingHours = range(it, hTo))) }
            TimeField("until", hTo, Modifier.weight(1f)) { hTo = it; onChange(plan.copy(postingHours = range(hFrom, it))) }
        }
        OutlinedTextField(plan.title, { onChange(plan.copy(title = it)) }, label = { Text("Content title (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    }
}

private fun range(a: Int?, b: Int?): MinuteRange? = if (a != null && b != null && a != b) MinuteRange(a, b) else null

@Composable
fun AnalyticsEditor(draft: Profile, onChange: (Profile) -> Unit) {
    SectionTitle("Your analytics (optional)")
    Hint("Enter peak times from your own insights, e.g. YouTube Studio's viewer activity (past 28 days), with the clock Studio shows. These come first.")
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
    val phone = ZoneId.systemDefault().id
    val zoneOptions = (listOf(phone) + draft.audiences.flatMap { a -> a.zones.map { it.zoneId } } + "UTC").distinct()
    var zone by remember { mutableStateOf(phone) }
    InfoCard {
        ChipGroup(Platform.entries, setOf(platform), { it.label }) { platform = it }
        ChipGroup(DayOfWeek.entries, days, { it.short() }) { d -> days = if (d in days) days - d else days + d }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeField("From", from, Modifier.weight(1f)) { from = it }
            TimeField("To (blank = exact)", to, Modifier.weight(1f)) { to = it }
        }
        Hint("Clock shown in your analytics")
        ChipGroup(zoneOptions, setOf(zone), { Countries.city(it) }) { zone = it }
        OutlinedButton(enabled = days.isNotEmpty() && from != null, onClick = {
            val f = from ?: return@OutlinedButton
            onChange(draft.copy(analytics = draft.analytics + PersonalAnalytics(platform, emptySet(), days.sorted().map { Slot(it, f, to) }, zone)))
            days = emptySet(); from = null; to = null
        }) { Text("Add analytics times") }
    }
}

@Composable
fun QuietEditor(settings: AppSettings, onSettings: (AppSettings) -> Unit) {
    var from by remember { mutableStateOf(settings.quietHours?.start) }
    var to by remember { mutableStateOf(settings.quietHours?.end) }
    fun push(f: Int?, t: Int?) { onSettings(settings.copy(quietHours = if (f != null && t != null && f != t) MinuteRange(f, t) else null)) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TimeField("Quiet from", from, Modifier.weight(1f)) { from = it; push(it, to) }
        TimeField("Quiet until", to, Modifier.weight(1f)) { to = it; push(from, it) }
    }
    if (settings.quietHours != null) {
        Hint("When a target peak falls in quiet hours:")
        ChipGroup(QuietPolicy.entries, setOf(settings.quietPolicy), { it.label }) { onSettings(settings.copy(quietPolicy = it)) }
    }
}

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
