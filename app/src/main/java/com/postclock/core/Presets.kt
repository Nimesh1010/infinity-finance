package com.postclock.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

enum class Tier(val label: String, val order: Int) {
    YOUR_ANALYTICS("Your analytics", 0),
    COUNTRY_STUDY("Country study", 1),
    TIMEZONE_STUDY("Time-zone study", 2),
    LOCAL_SURVEY("Local activity survey", 3),
    REGIONAL_STUDY("Regional study", 4),
    GLOBAL_BENCHMARK("Global benchmark", 5),
    YOUR_CHOSEN_TIME("Your chosen time", 6)
}

/** A measured day + window. [end] null = single-minute appointment. end 1440 = 24:00 (exclusive). end <= start = crosses midnight. */
data class Slot(val day: DayOfWeek, val start: Int, val end: Int? = null, val app: Int? = null) {
    val isExact get() = end == null
    val crossesMidnight get() = end != null && end <= start
    /** App-selected minute: the appointment itself, else the window midpoint. */
    val appMinute: Int get() = when {
        app != null -> app
        end == null -> start
        crossesMidnight -> ((start + end + 1440) / 2) % 1440
        else -> (start + end) / 2
    }
    fun label(): String = if (end == null) "${day.short()} ${hhmm(start)}" else "${day.short()} ${hhmm(start)}–${hhmm(end)}"
    fun toJson(): JObj = mapOf("days" to listOf(day.code()), "start" to hhmm(start), "end" to end?.let { hhmm(it) })
    companion object {
        fun fromJson(o: JObj): Slot = expand(o).first()
        fun expand(o: JObj): List<Slot> {
            val s = parseHhmm(o.str("start")); val e = o.strOrNull("end")?.let { parseHhmm(it) }
            val app = o.strOrNull("app")?.let { parseHhmm(it) }
            val days = o.strs("days").flatMap { d ->
                when (d) {
                    "DAILY" -> DayOfWeek.entries
                    "WEEKDAYS" -> DayOfWeek.entries.take(5)
                    else -> listOf(DAY_CODES[d] ?: error("Bad day $d"))
                }
            }
            return days.map { Slot(it, s, e, app) }
        }
    }
}

data class ClockBasis(val type: Type, val zone: String? = null, val offset: String? = null, val label: String) {
    enum class Type { ZONE, FIXED, AUDIENCE }
    fun zoneFor(audienceZone: ZoneId): ZoneId = when (type) {
        Type.ZONE -> ZoneId.of(zone)
        Type.FIXED -> ZoneOffset.of(offset)
        Type.AUDIENCE -> audienceZone
    }
    companion object {
        fun fromJson(o: JObj) = ClockBasis(Type.valueOf(o.str("type").uppercase()), o.strOrNull("zone"), o.strOrNull("offset"), o.strOrNull("label") ?: "")
    }
}

data class PresetRecord(
    val id: String,
    val platforms: List<String>,
    val formats: Set<Format>,
    val marketType: String,          // country | region | global | account
    val marketCodes: List<String>,
    val slots: List<Slot>,
    val clock: ClockBasis,
    val tier: Tier,
    val rank: Int,
    val measured: String,
    val sourceKey: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val sourceYear: Int,
    val reviewDate: LocalDate?,
    val optIn: String? = null,
    val alternatives: List<Slot> = emptyList(),
    val highlight: Slot? = null,
    val limitation: String? = null,
    val note: String? = null
) {
    fun measuresDay(d: DayOfWeek) = slots.any { it.day == d }
    fun slotsOn(d: DayOfWeek) = slots.filter { it.day == d }
    fun sourceLine() = "$sourceTitle ($sourceYear)"
}

data class Availability(val country: String, val platform: Platform, val available: Boolean, val asOf: LocalDate, val sourceUrl: String, val note: String)

class PresetRepository(
    val version: Int,
    val reviewDate: LocalDate,
    val records: List<PresetRecord>,
    val availability: List<Availability>,
    /** Explicit region mapping listed in the brief. */
    val explicitRegions: Map<String, String>,
    /** Matched (nearest) region for other markets. */
    val matchedRegions: Map<String, String>,
    val regionLabels: Map<String, String>
) {
    fun regionOf(country: String, zoneId: String? = null): String? = explicitRegions[country] ?: matchedRegions[country] ?: inferRegion(country, zoneId)

    /** Matched region from the audience zone for markets without an explicit or listed mapping (e.g. Fiji -> Asia-Pacific). */
    fun inferRegion(country: String, zoneId: String?): String? {
        val z = zoneId ?: return null
        val mea = setOf("Asia/Riyadh", "Asia/Dubai", "Asia/Qatar", "Asia/Kuwait", "Asia/Bahrain", "Asia/Muscat", "Asia/Baghdad", "Asia/Tehran",
            "Asia/Jerusalem", "Asia/Amman", "Asia/Beirut", "Asia/Damascus", "Asia/Aden", "Asia/Gaza", "Asia/Hebron", "Asia/Tel_Aviv")
        return when {
            z in mea -> "MEA"
            z.startsWith("Asia/") || z.startsWith("Australia/") || z.startsWith("Pacific/") -> "APAC"
            z in setOf("Indian/Maldives", "Indian/Chagos", "Indian/Christmas", "Indian/Cocos") -> "APAC"
            z.startsWith("Indian/") || z.startsWith("Africa/") -> "MEA"
            z.startsWith("Europe/") || z.startsWith("Arctic/") -> "EU"
            z.startsWith("Atlantic/") -> if (z in setOf("Atlantic/Bermuda")) "NA" else if (z in setOf("Atlantic/Stanley", "Atlantic/South_Georgia")) "LATAM" else "EU"
            z.startsWith("America/") -> if (country in setOf("US", "CA", "GL", "PM", "BM", "UM")) "NA" else "LATAM"
            else -> null
        }
    }

    fun regionLabel(country: String, zoneId: String?): String? {
        val r = regionOf(country, zoneId) ?: return null
        val name = regionLabels[r] ?: r
        return if (regionIsExplicit(country)) name else "$name, matched region"
    }
    fun regionIsExplicit(country: String) = explicitRegions.containsKey(country)

    fun isAvailable(country: String, platform: Platform, overrides: Set<String>): Availability? {
        val a = availability.filter { it.country == country && it.platform == platform }.maxByOrNull { it.asOf } ?: return null
        if (a.available || "$country:${platform.name}" in overrides) return null
        return a
    }

    /**
     * Records that apply to this audience country and format, ordered by priority:
     * country/format, country/platform, time-zone, local survey (opt-in), regional, global format, global platform.
     */
    fun applicable(country: String, format: Format, optIns: Set<String>, zoneId: String? = null): List<PresetRecord> {
        val region = regionOf(country, zoneId)
        return records.filter { r ->
            format in r.formats && (r.optIn == null || r.optIn in optIns) && when (r.marketType) {
                "country" -> country in r.marketCodes
                "region" -> region != null && region in r.marketCodes
                "global" -> true
                else -> false
            }
        }.sortedBy { it.rank }
    }

    fun optInRecords(countries: Collection<String>): List<PresetRecord> =
        records.filter { it.optIn != null && it.marketCodes.any { c -> c in countries } }

    companion object {
        fun parse(text: String): PresetRepository {
            val root = Json.parseObject(text)
            val sources = root.obj("sources").orEmpty()
            val recs = root.objs("records").map { o ->
                val key = o.str("source")
                val src = sources[key] as? Map<*, *>
                @Suppress("UNCHECKED_CAST") val so = (src as? JObj).orEmpty()
                PresetRecord(
                    id = o.str("id"), platforms = o.strs("platforms"),
                    formats = o.strs("formats").map { Format.valueOf(it) }.toSet(),
                    marketType = o.obj("market")!!.str("type"), marketCodes = o.obj("market")!!.strs("codes"),
                    slots = o.objs("slots").flatMap { Slot.expand(it) },
                    clock = ClockBasis.fromJson(o.obj("clock")!!),
                    tier = Tier.valueOf(o.str("tier")), rank = o.int("rank", 100),
                    measured = o.strOrNull("measured") ?: "", sourceKey = key,
                    sourceTitle = so.strOrNull("title") ?: key, sourceUrl = so.strOrNull("url") ?: "",
                    sourceYear = so.int("year", 0),
                    reviewDate = (o.strOrNull("reviewDate") ?: root.strOrNull("reviewDate"))?.let { LocalDate.parse(it) },
                    optIn = o.strOrNull("optIn"),
                    alternatives = o.objs("alternatives").flatMap { Slot.expand(it) },
                    highlight = o.obj("highlight")?.let { Slot.fromJson(it) },
                    limitation = o.strOrNull("limitation"), note = o.strOrNull("note")
                )
            }
            val avail = root.objs("availability").map {
                Availability(it.str("country"), Platform.valueOf(it.str("platform")), it.bool("available", true),
                    LocalDate.parse(it.str("asOf")), it.strOrNull("url") ?: "", it.strOrNull("note") ?: "")
            }
            fun smap(k: String): Map<String, String> = root.obj(k).orEmpty().mapValues { it.value.toString() }
            return PresetRepository(root.int("version", 1), LocalDate.parse(root.str("reviewDate")), recs, avail,
                smap("explicitRegions"), smap("matchedRegions"), smap("regionLabels"))
        }
    }
}
