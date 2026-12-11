package com.postclock.core

import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

object TestSupport {
    val presets: PresetRepository by lazy {
        val candidates = listOf("src/main/assets/presets.json", "app/src/main/assets/presets.json")
        val f = candidates.map { File(it) }.firstOrNull { it.exists() } ?: error("presets.json not found from ${File(".").absolutePath}")
        PresetRepository.parse(f.readText())
    }
    val catalog: CountryCatalog by lazy {
        val f = listOf("src/main/assets/countries.tsv", "app/src/main/assets/countries.tsv").map { File(it) }.first { it.exists() }
        CountryCatalog.parse(f.readText()).also { Countries.install(it) }
    }
    val planner by lazy { catalog; Planner(presets) }

    fun at(local: String, zone: String): Instant = LocalDateTime.parse(local).atZone(ZoneId.of(zone)).toInstant()

    fun audience(code: String, vararg zones: String, percent: Double? = null) =
        AudienceCountry(code, zones.map { AudienceZone(it) }, percent)

    fun plan(format: Format, vararg days: DayOfWeek, userTime: String? = null, prep: Set<Int> = emptySet(),
             mode: ScheduleMode = ScheduleMode.WEEKDAYS, id: String = "p1") =
        FormatPlan(id = id, format = format, mode = mode, weekdays = days.toSet(), perWeek = days.size.coerceAtLeast(1),
            userTime = userTime?.let { parseHhmm(it) }, prepMinutes = prep)

    fun profile(primary: String, audiences: List<AudienceCountry>, plans: List<FormatPlan>, optIns: Set<String> = emptySet()) =
        Profile(id = "prof", name = "Business Quotes", audiences = audiences, primaryCode = primary, plans = plans, optIns = optIns,
            topics = setOf(Topic.BUSINESS_QUOTES))

    fun settings(home: String = "Asia/Colombo", quiet: MinuteRange? = null, policy: QuietPolicy = QuietPolicy.BEFORE_QUIET) =
        AppSettings(onboarded = true, homeCountry = "LK", homeZone = home, quietHours = quiet, quietPolicy = policy)

    fun onDate(r: PlanResult, date: String) = r.occurrences.filter { it.anchorDate == LocalDate.parse(date) }
}

/** Behaves like AlarmManager + PendingIntent: same key replaces, cancel removes. Reboot drops everything. */
class FakeGateway : AlarmGateway {
    val active = LinkedHashMap<String, AlarmSpec>()
    var scheduleCalls = 0
    override fun schedule(spec: AlarmSpec) { active[spec.key] = spec; scheduleCalls++ }
    override fun cancel(key: String) { active.remove(key) }
    fun reboot() = active.clear()
}
