package com.postclock.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Minutes after local midnight; [end] is exclusive and may be 1440 (24:00). end < start means the range crosses midnight. */
data class MinuteRange(val start: Int, val end: Int) {
    val crossesMidnight get() = end <= start
    fun contains(minute: Int): Boolean = if (!crossesMidnight) minute in start until end else minute >= start || minute < end
    override fun toString() = "${hhmm(start)}–${hhmm(end)}"
    fun toJson(): JObj = mapOf("start" to hhmm(start), "end" to hhmm(end))
    companion object {
        fun fromJson(o: JObj?): MinuteRange? = o?.let { MinuteRange(parseHhmm(it.str("start")), parseHhmm(it.str("end"))) }
    }
}

fun hhmm(min: Int): String = "%02d:%02d".format(min / 60, min % 60)
fun parseHhmm(s: String): Int {
    val p = s.trim().split(":")
    require(p.size == 2) { "Time must be HH:MM" }
    val h = p[0].toInt(); val m = p[1].toInt()
    require(h in 0..24 && m in 0..59 && (h < 24 || m == 0)) { "Invalid time $s" }
    return h * 60 + m
}
fun parseHhmmOrNull(s: String?): Int? = try { s?.let { parseHhmm(it) } } catch (e: Exception) { null }
fun LocalTime.minuteOfDay() = hour * 60 + minute
fun minuteToTime(m: Int): LocalTime = LocalTime.of((m / 60) % 24, m % 60)

val DAY_CODES = mapOf("MON" to DayOfWeek.MONDAY, "TUE" to DayOfWeek.TUESDAY, "WED" to DayOfWeek.WEDNESDAY, "THU" to DayOfWeek.THURSDAY,
    "FRI" to DayOfWeek.FRIDAY, "SAT" to DayOfWeek.SATURDAY, "SUN" to DayOfWeek.SUNDAY)
fun DayOfWeek.code(): String = name.substring(0, 3)
fun DayOfWeek.short(): String = name.substring(0, 1) + name.substring(1, 3).lowercase()

data class AudienceZone(val zoneId: String, val sharePercent: Double? = null)

/** One audience country. [percent] is optional; unset countries share the remainder equally. */
data class AudienceCountry(val code: String, val zones: List<AudienceZone>, val percent: Double? = null) {
    fun toJson(): JObj = mapOf("code" to code, "percent" to percent,
        "zones" to zones.map { mapOf("zone" to it.zoneId, "share" to it.sharePercent) })
    companion object {
        fun fromJson(o: JObj) = AudienceCountry(o.str("code"), o.objs("zones").map { AudienceZone(it.str("zone"), it.dbl("share")) }, o.dbl("percent"))
    }
}

enum class ScheduleMode(val label: String) { RECOMMENDED("Recommended days"), EVERY_DAY("Every day"), WEEKDAYS("Selected weekdays"), ONE_OFF("One-off post") }
enum class MarketMode(val label: String) {
    AUTO("Shared when peaks overlap, else one per market"),
    COMBINED("One shared upload"),
    ONE_MARKET("One market for this format"),
    SEPARATE("Separate opportunity per market"),
    ROTATE("Rotate markets")
}
enum class StoryTiming { FEED_ESTIMATE, MANUAL }
enum class QuietPolicy(val label: String) { BEFORE_QUIET("Earlier alert before quiet hours"), NIGHT_ALERT("Ring at night anyway"), NEXT_SLOT("Choose the next slot outside quiet hours") }

data class FormatPlan(
    val id: String,
    val format: Format,
    val mode: ScheduleMode = ScheduleMode.RECOMMENDED,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val perWeek: Int = 3,
    val oneOffDate: LocalDate? = null,
    /** Explicit time on the primary audience's clock ("Your chosen time"). */
    val userTime: Int? = null,
    /** Hours the creator can post, on the home clock. Null = any time. */
    val postingHours: MinuteRange? = null,
    val publishAlert: Boolean = true,
    val prepMinutes: Set<Int> = emptySet(),
    val uploadLeadMinutes: Int? = null,
    val marketMode: MarketMode = MarketMode.AUTO,
    val marketCode: String? = null,
    val storyTiming: StoryTiming = StoryTiming.FEED_ESTIMATE,
    val title: String = "",
    val enabled: Boolean = true,
    val createdOn: LocalDate = LocalDate.of(2026, 1, 5)
) {
    fun toJson(): JObj = mapOf(
        "id" to id, "format" to format.name, "mode" to mode.name, "weekdays" to weekdays.sorted().map { it.code() },
        "perWeek" to perWeek, "oneOffDate" to oneOffDate?.toString(), "userTime" to userTime?.let { hhmm(it) },
        "postingHours" to postingHours?.toJson(), "publishAlert" to publishAlert, "prep" to prepMinutes.sorted(),
        "uploadLead" to uploadLeadMinutes, "marketMode" to marketMode.name, "marketCode" to marketCode, "storyTiming" to storyTiming.name,
        "title" to title, "enabled" to enabled, "createdOn" to createdOn.toString()
    )
    companion object {
        fun fromJson(o: JObj) = FormatPlan(
            id = o.str("id"), format = Format.valueOf(o.str("format")), mode = ScheduleMode.valueOf(o.str("mode")),
            weekdays = o.strs("weekdays").mapNotNull { DAY_CODES[it] }.toSet(), perWeek = o.int("perWeek", 3),
            oneOffDate = o.strOrNull("oneOffDate")?.let { LocalDate.parse(it) }, userTime = parseHhmmOrNull(o.strOrNull("userTime")),
            postingHours = MinuteRange.fromJson(o.obj("postingHours")), publishAlert = o.bool("publishAlert", true),
            prepMinutes = o.list("prep").mapNotNull { (it as? Number)?.toInt() }.toSet(), uploadLeadMinutes = o.intOrNull("uploadLead"),
            marketMode = MarketMode.valueOf(o.strOrNull("marketMode") ?: "COMBINED"), marketCode = o.strOrNull("marketCode"),
            storyTiming = StoryTiming.valueOf(o.strOrNull("storyTiming") ?: "FEED_ESTIMATE"),
            title = o.strOrNull("title") ?: "", enabled = o.bool("enabled", true),
            createdOn = o.strOrNull("createdOn")?.let { LocalDate.parse(it) } ?: LocalDate.of(2026, 1, 5)
        )
    }
}

/** Creator-entered analytics, e.g. YouTube Studio "When your viewers are on YouTube", with the clock Studio displayed. */
data class PersonalAnalytics(val platform: Platform, val formats: Set<Format>, val slots: List<Slot>, val zoneId: String, val note: String = "") {
    fun toJson(): JObj = mapOf("platform" to platform.name, "formats" to formats.map { it.name }, "zone" to zoneId, "note" to note,
        "slots" to slots.map { it.toJson() })
    companion object {
        fun fromJson(o: JObj) = PersonalAnalytics(Platform.valueOf(o.str("platform")), o.strs("formats").map { Format.valueOf(it) }.toSet(),
            o.objs("slots").map { Slot.fromJson(it) }, o.str("zone"), o.strOrNull("note") ?: "")
    }
}

data class Profile(
    val id: String,
    val name: String,
    /** Target audience countries. Only these contribute posting windows. */
    val audiences: List<AudienceCountry>,
    val primaryCode: String,
    val topics: Set<Topic> = emptySet(),
    val customTopic: String = "",
    val audienceTypes: Set<AudienceType> = emptySet(),
    val plans: List<FormatPlan> = emptyList(),
    /** Opt-in research records, e.g. "lk_trial" and "in_ig_2021". */
    val optIns: Set<String> = emptySet(),
    /** Country/platform pairs the creator explicitly enabled despite an availability entry, e.g. "IN:TIKTOK". */
    val availabilityOverrides: Set<String> = emptySet(),
    val analytics: List<PersonalAnalytics> = emptyList(),
    val paused: Boolean = false,
    /** Where this page/channel is based (ISO 3166-1 alpha-2). Describes the page; never adds a posting window. */
    val pageCountry: String = "",
    val pageCountryConfirmed: Boolean = true
) {
    val primary: AudienceCountry? get() = audiences.firstOrNull { it.code == primaryCode } ?: audiences.firstOrNull()

    fun toJson(): JObj = mapOf(
        "id" to id, "name" to name, "audiences" to audiences.map { it.toJson() }, "primary" to primaryCode,
        "topics" to topics.map { it.name }, "customTopic" to customTopic, "audienceTypes" to audienceTypes.map { it.name },
        "plans" to plans.map { it.toJson() }, "optIns" to optIns.toList(), "availabilityOverrides" to availabilityOverrides.toList(),
        "analytics" to analytics.map { it.toJson() }, "paused" to paused,
        "pageCountry" to pageCountry, "pageCountryConfirmed" to pageCountryConfirmed
    )
    companion object {
        fun fromJson(o: JObj) = Profile(
            id = o.str("id"), name = o.str("name"), audiences = o.objs("audiences").map { AudienceCountry.fromJson(it) },
            primaryCode = o.str("primary"), topics = o.strs("topics").map { Topic.valueOf(it) }.toSet(),
            customTopic = o.strOrNull("customTopic") ?: "", audienceTypes = o.strs("audienceTypes").map { AudienceType.valueOf(it) }.toSet(),
            plans = o.objs("plans").map { FormatPlan.fromJson(it) }, optIns = o.strs("optIns").toSet(),
            availabilityOverrides = o.strs("availabilityOverrides").toSet(),
            analytics = o.objs("analytics").map { PersonalAnalytics.fromJson(it) }, paused = o.bool("paused"),
            pageCountry = o.strOrNull("pageCountry") ?: "",
            // Legacy profiles had only an ambiguous "home country": ask once to confirm the page country.
            pageCountryConfirmed = o.strOrNull("pageCountry") != null && o.bool("pageCountryConfirmed", true)
        )
        fun listToJson(list: List<Profile>) = Json.stringify(list.map { it.toJson() })
        @Suppress("UNCHECKED_CAST")
        fun listFromJson(s: String?): List<Profile> = if (s.isNullOrBlank()) emptyList() else
            (Json.parse(s) as List<*>).map { fromJson(it as JObj) }
    }
}

data class AppSettings(
    val onboarded: Boolean = false,
    val homeCountry: String = "LK",
    val homeZone: String = "Asia/Colombo",
    val followPhone: Boolean = false,
    val quietHours: MinuteRange? = null,
    val quietPolicy: QuietPolicy = QuietPolicy.BEFORE_QUIET,
    val preciseMode: Boolean = false,
    val remindersEnabled: Boolean = true
) {
    fun toJson(): String = Json.stringify(mapOf(
        "onboarded" to onboarded, "homeCountry" to homeCountry, "homeZone" to homeZone, "followPhone" to followPhone,
        "quiet" to quietHours?.toJson(), "quietPolicy" to quietPolicy.name, "precise" to preciseMode, "reminders" to remindersEnabled
    ))
    companion object {
        fun fromJson(s: String?): AppSettings {
            if (s.isNullOrBlank()) return AppSettings()
            val o = Json.parseObject(s)
            return AppSettings(o.bool("onboarded"), o.strOrNull("homeCountry") ?: "LK", o.strOrNull("homeZone") ?: "Asia/Colombo",
                o.bool("followPhone"), MinuteRange.fromJson(o.obj("quiet")), QuietPolicy.valueOf(o.strOrNull("quietPolicy") ?: "BEFORE_QUIET"),
                o.bool("precise"), o.bool("reminders", true))
        }
    }
}

/** Audience weights: optional country percentages, remainder split equally, then split across zones. */
object Weights {
    data class ZoneWeight(val country: String, val zoneId: String, val weight: Double)

    fun countryWeights(audiences: List<AudienceCountry>): Map<String, Double> {
        if (audiences.isEmpty()) return emptyMap()
        val fixed = audiences.filter { it.percent != null }
        val fixedSum = fixed.sumOf { it.percent!! }
        val free = audiences.filter { it.percent == null }
        val raw = LinkedHashMap<String, Double>()
        if (fixed.isEmpty()) audiences.forEach { raw[it.code] = 1.0 / audiences.size }
        else {
            val remainder = (100.0 - fixedSum).coerceAtLeast(0.0)
            audiences.forEach { a -> raw[a.code] = a.percent ?: if (free.isEmpty()) 0.0 else remainder / free.size }
            val total = raw.values.sum().takeIf { it > 0 } ?: 1.0
            raw.keys.toList().forEach { raw[it] = raw[it]!! / total }
        }
        return raw
    }

    fun zoneWeights(audiences: List<AudienceCountry>): List<ZoneWeight> {
        val cw = countryWeights(audiences)
        return audiences.flatMap { a ->
            val w = cw[a.code] ?: 0.0
            val zones = a.zones.ifEmpty { return@flatMap emptyList() }
            val shares = zones.filter { it.sharePercent != null }
            if (shares.isEmpty()) zones.map { ZoneWeight(a.code, it.zoneId, w / zones.size) }
            else {
                val sum = shares.sumOf { it.sharePercent!! }
                val rest = zones.filter { it.sharePercent == null }
                val restShare = ((100.0 - sum).coerceAtLeast(0.0)) / (rest.size.takeIf { it > 0 } ?: 1)
                val parts = zones.map { it.sharePercent ?: restShare }
                val pt = parts.sum().takeIf { it > 0 } ?: 1.0
                zones.mapIndexed { i, z -> ZoneWeight(a.code, z.zoneId, w * parts[i] / pt) }
            }
        }
    }
}
