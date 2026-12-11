package com.postclock.core

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** One audience time zone with its weight and the research records that apply to it, best first. */
data class AudienceSource(
    val country: String,
    val zoneId: ZoneId,
    val weight: Double,
    val records: List<PresetRecord>,
    val feedEstimate: Boolean = false
)

data class Candidate(
    val instant: Instant,
    val coverage: Double,
    val matched: List<String>,
    val primaryCovered: Boolean,
    val distanceMin: Long
)

data class PlanResult(val occurrences: List<Occurrence>, val warnings: List<String>)

object QuietHours {
    fun isQuiet(t: Instant, s: AppSettings): Boolean {
        val q = s.quietHours ?: return false
        return q.contains(t.atZone(Countries.safeZone(s.homeZone)).toLocalTime().minuteOfDay())
    }

    /** Start instant of the quiet period that contains [t]. */
    fun periodStart(t: Instant, s: AppSettings): Instant {
        val q = s.quietHours!!
        val z = t.atZone(Countries.safeZone(s.homeZone))
        val m = z.toLocalTime().minuteOfDay()
        val date = if (q.crossesMidnight && m < q.end) z.toLocalDate().minusDays(1) else z.toLocalDate()
        return ZonedDateTime.of(date, minuteToTime(q.start), z.zone).toInstant()
    }

    /** Where an alert inside quiet hours is delivered under the "advance notice" policy: 15 minutes before quiet hours begin. */
    fun headsUp(t: Instant, s: AppSettings): Instant = periodStart(t, s).minus(Duration.ofMinutes(15))
}

class Planner(private val presets: PresetRepository) {

    // ---------------------------------------------------------------- sources

    fun sources(profile: Profile, format: Format, onlyCountry: String? = null, warnings: MutableList<String>? = null): List<AudienceSource> {
        val personal = profile.analytics.firstOrNull { it.platform == format.platform && (it.formats.isEmpty() || format in it.formats) }
        if (personal != null && onlyCountry == null) {
            val rec = PresetRecord(
                id = "personal-${format.name}", platforms = listOf(format.platform.name), formats = setOf(format), marketType = "account",
                marketCodes = listOf("ACCOUNT"), slots = personal.slots,
                clock = ClockBasis(ClockBasis.Type.ZONE, personal.zoneId, null, "Clock shown in your analytics (${Countries.city(personal.zoneId)})"),
                tier = Tier.YOUR_ANALYTICS, rank = 0, measured = personal.note.ifBlank { "Times you entered from your own analytics (account-level)." },
                sourceKey = "PERSONAL", sourceTitle = "Your analytics", sourceUrl = if (format.platform == Platform.YOUTUBE) "https://support.google.com/youtube/answer/9314416" else "",
                sourceYear = 0, reviewDate = null, limitation = "Account-wide heatmap used as one account-level input."
            )
            return listOf(AudienceSource("ACCOUNT", Countries.safeZone(personal.zoneId), 1.0, listOf(rec)))
        }
        val feedEstimate = format.isStory
        val effective = if (format.isStory) format.feedProxy() else format
        val manualStory = format.isStory && profile.plans.any { it.format == format && it.storyTiming == StoryTiming.MANUAL }
        val audiences = profile.audiences.filter { onlyCountry == null || it.code == onlyCountry }
        val zw = Weights.zoneWeights(profile.audiences)
        return audiences.flatMap { a ->
            val blocked = presets.isAvailable(a.code, format.platform, profile.availabilityOverrides)
            if (blocked != null) {
                warnings?.add("${Countries.name(a.code)} excluded for ${format.platform.label}: availability entry dated ${blocked.asOf}.")
                return@flatMap emptyList()
            }
            zw.filter { it.country == a.code }.map {
                val recs = if (effective == null || manualStory) emptyList() else presets.applicable(a.code, effective, profile.optIns, it.zoneId)
                AudienceSource(a.code, Countries.safeZone(it.zoneId), it.weight, recs, feedEstimate)
            }
        }
    }

    // ---------------------------------------------------------------- window logic

    /** The record that governs [t] for this audience: the best-ranked record that measured that day (research applies to its measured days). */
    fun governing(a: AudienceSource, t: Instant): Pair<PresetRecord, ZonedDateTime>? {
        for (r in a.records) {
            val z = t.atZone(r.clock.zoneFor(a.zoneId))
            val d = z.dayOfWeek
            if (r.measuresDay(d) || r.slots.any { it.crossesMidnight && it.day == d.minus(1) }) return r to z
        }
        return null
    }

    fun contains(r: PresetRecord, z: ZonedDateTime): Boolean {
        val m = z.toLocalTime().minuteOfDay()
        val d = z.dayOfWeek
        return r.slots.any { s -> slotContains(s, z, m, d) }
    }

    private fun slotContains(s: Slot, z: ZonedDateTime, m: Int, d: DayOfWeek): Boolean = when {
        s.end == null -> s.day == d && ZonedDateTime.of(z.toLocalDate(), minuteToTime(s.start), z.zone).toInstant() == z.toInstant()
        !s.crossesMidnight -> s.day == d && m >= s.start && m < s.end
        else -> (s.day == d && m >= s.start) || (s.day == d.minus(1) && m < s.end)
    }

    fun covers(a: AudienceSource, t: Instant): PresetRecord? {
        val (r, z) = governing(a, t) ?: return null
        return if (contains(r, z)) r else null
    }

    /** Converts a source-clock date/minute to an instant (DST gaps shift forward; overlaps take the earlier offset). */
    fun toInstant(date: LocalDate, minute: Int, zone: ZoneId): Instant =
        if (minute >= 1440) ZonedDateTime.of(date.plusDays(1), minuteToTime(minute - 1440), zone).toInstant()
        else ZonedDateTime.of(date, minuteToTime(minute), zone).toInstant()

    private fun governingForDate(a: AudienceSource, date: LocalDate): PresetRecord? =
        a.records.firstOrNull { it.measuresDay(date.dayOfWeek) }

    /** Candidate instants from an audience's windows on basis dates around [anchor]: every 15 minutes plus exact and app-selected minutes. */
    fun candidatePoints(a: AudienceSource, anchor: LocalDate): Set<Instant> {
        val out = HashSet<Instant>()
        for (offset in -2L..2L) {
            val date = anchor.plusDays(offset)
            val r = governingForDate(a, date) ?: continue
            val zone = r.clock.zoneFor(a.zoneId)
            for (s in r.slotsOn(date.dayOfWeek)) {
                out.add(toInstant(date, s.start, zone))
                val end = s.end ?: continue
                val stop = if (s.crossesMidnight) end + 1440 else end
                var m = s.start
                while (m < stop) { out.add(toInstant(date, m, zone)); m += 15 }
                val app = if (s.crossesMidnight && s.appMinute < s.start) s.appMinute + 1440 else s.appMinute
                out.add(toInstant(date, app, zone))
            }
        }
        return out
    }

    fun preferredInstants(a: AudienceSource, date: LocalDate): List<Instant> {
        val r = governingForDate(a, date) ?: return emptyList()
        val zone = r.clock.zoneFor(a.zoneId)
        return r.slotsOn(date.dayOfWeek).map { s ->
            val app = if (s.crossesMidnight && s.appMinute < s.start) s.appMinute + 1440 else s.appMinute
            toInstant(date, app, zone)
        }
    }

    fun score(t: Instant, sources: List<AudienceSource>, primaryCountry: String, countryWeights: Map<String, Double>, prefs: List<Instant>): Candidate {
        val byCountry = LinkedHashMap<String, Double>()
        for (a in sources) if (covers(a, t) != null) byCountry[a.country] = (byCountry[a.country] ?: 0.0) + a.weight
        val coverage = byCountry.entries.sumOf { (c, w) -> minOf(w, countryWeights[c] ?: w) }
        val dist = prefs.minOfOrNull { Math.abs(Duration.between(it, t).toMinutes()) } ?: 0L
        return Candidate(t, coverage, byCountry.keys.toList(), primaryCountry in byCountry, dist)
    }

    private val candidateOrder = Comparator<Candidate> { a, b ->
        val c = Math.round(b.coverage * 1e6).compareTo(Math.round(a.coverage * 1e6))
        if (c != 0) return@Comparator c
        val p = b.primaryCovered.compareTo(a.primaryCovered)
        if (p != 0) return@Comparator p
        val d = a.distanceMin.compareTo(b.distanceMin)
        if (d != 0) return@Comparator d
        a.instant.compareTo(b.instant)
    }

    // ---------------------------------------------------------------- days

    fun recommendedDays(profile: Profile, plan: FormatPlan): List<DayOfWeek> {
        val src = sources(profile, plan.format, null).firstOrNull { it.country == profile.primaryCode || it.country == "ACCOUNT" }
            ?: sources(profile, plan.format, null).firstOrNull()
        val n = plan.perWeek.coerceIn(1, 7)
        val days = LinkedHashSet<DayOfWeek>()
        if (src != null) for (r in src.records) {
            val rd = r.slots.map { it.day }.distinct()
            r.highlight?.let { days.add(it.day) }
            if (rd.size >= 7) {
                spread(n).forEach { if (days.size < n) days.add(it) }
            } else rd.forEach { if (days.size < n) days.add(it) }
            r.alternatives.map { it.day }.forEach { if (days.size < n) days.add(it) }
            if (days.size >= n) break
        }
        spread(n).forEach { if (days.size < n) days.add(it) }
        DayOfWeek.entries.forEach { if (days.size < n) days.add(it) }
        return days.take(n).sorted()
    }

    private fun spread(n: Int): List<DayOfWeek> = (0 until n).map { DayOfWeek.entries[(it * 7) / n] }

    fun targetDates(profile: Profile, plan: FormatPlan, from: LocalDate, days: Int): List<LocalDate> {
        if (plan.mode == ScheduleMode.ONE_OFF) return listOfNotNull(plan.oneOffDate?.takeIf { !it.isBefore(from.minusDays(1)) })
        val dows: Set<DayOfWeek> = when (plan.mode) {
            ScheduleMode.EVERY_DAY -> DayOfWeek.entries.toSet()
            ScheduleMode.WEEKDAYS -> plan.weekdays
            else -> recommendedDays(profile, plan).toSet()
        }
        return (0..days).map { from.plusDays(it.toLong()) }.filter { it.dayOfWeek in dows }
    }

    // ---------------------------------------------------------------- planning

    fun plan(profile: Profile, settings: AppSettings, now: Instant, horizonDays: Int = 30): PlanResult {
        val out = ArrayList<Occurrence>()
        val warnings = ArrayList<String>()
        for (plan in profile.plans) {
            val r = planFormat(profile, plan, settings, now, horizonDays, warnings)
            out.addAll(r)
        }
        return PlanResult(out.sortedBy { it.publishAt }, warnings.distinct())
    }

    fun planFormat(profile: Profile, plan: FormatPlan, settings: AppSettings, now: Instant, horizonDays: Int, warnings: MutableList<String>): List<Occurrence> {
        val all = sources(profile, plan.format, null, warnings)
        if (all.isEmpty()) { warnings.add("${plan.format.noun}: no eligible audience."); return emptyList() }
        val markets = all.map { it.country }.distinct()
        val primary = if (profile.primaryCode in markets) profile.primaryCode else markets.first()
        val primaryZone = all.first { it.country == primary }.zoneId
        val from = now.atZone(primaryZone).toLocalDate()
        val dates = targetDates(profile, plan, from, horizonDays)
        val out = ArrayList<Occurrence>()
        for (date in dates) {
            when (plan.marketMode) {
                MarketMode.COMBINED -> build(profile, plan, settings, now, date, all, primary, "all", warnings)?.let { out.add(it) }
                MarketMode.AUTO -> {
                    // One shared reminder only when the target windows genuinely overlap; otherwise one opportunity per market.
                    val shared = if (markets.size == 1) build(profile, plan, settings, now, date, all, primary, "all", warnings)
                        else build(profile, plan, settings, now, date, all, primary, "all", ArrayList())
                    if (shared != null && (markets.size == 1 || shared.matched.toSet().containsAll(markets))) out.add(shared.copy(alternatives = shared.alternatives.filterNot { it.label.startsWith("Second option") }))
                    else if (markets.size > 1) for (m in markets) {
                        build(profile, plan, settings, now, date, all.filter { it.country == m }, m, m, warnings)?.let { out.add(it) }
                    }
                }
                MarketMode.ONE_MARKET -> {
                    val m = plan.marketCode?.takeIf { it in markets } ?: primary
                    build(profile, plan, settings, now, date, all.filter { it.country == m }, m, m, warnings)?.let { out.add(it) }
                }
                MarketMode.ROTATE -> {
                    val k = rotationIndex(profile, plan, date)
                    val m = markets[k % markets.size]
                    val src = all.filter { it.country == m }
                    build(profile, plan, settings, now, date, src, m, m, warnings)?.let { out.add(it) }
                }
                MarketMode.SEPARATE -> for (m in markets) {
                    val src = all.filter { it.country == m }
                    build(profile, plan, settings, now, date, src, m, m, warnings)?.let { out.add(it) }
                }
            }
        }
        return out
    }

    private fun rotationIndex(profile: Profile, plan: FormatPlan, date: LocalDate): Int {
        val dows: Set<DayOfWeek> = when (plan.mode) {
            ScheduleMode.EVERY_DAY, ScheduleMode.ONE_OFF -> DayOfWeek.entries.toSet()
            ScheduleMode.WEEKDAYS -> plan.weekdays
            ScheduleMode.RECOMMENDED -> recommendedDays(profile, plan).toSet()
        }
        var d = plan.createdOn
        var k = 0
        if (date.isBefore(d)) return 0
        while (d.isBefore(date)) { if (d.dayOfWeek in dows) k++; d = d.plusDays(1) }
        return k
    }

    private fun build(
        profile: Profile, plan: FormatPlan, settings: AppSettings, now: Instant, date: LocalDate,
        sources: List<AudienceSource>, primary: String, marketKey: String, warnings: MutableList<String>
    ): Occurrence? {
        val anchor = sources.first { it.country == primary }
        val anchorZone = anchor.zoneId
        val cw = Weights.countryWeights(profile.audiences).let { m -> if (sources.any { it.country == "ACCOUNT" }) mapOf("ACCOUNT" to 1.0) else m }
        val primarySources = sources.filter { it.country == primary }
        val prefs = primarySources.flatMap { preferredInstants(it, date) }
        val home = Countries.safeZone(settings.homeZone)

        val userTime = plan.userTime
        val raw: Set<Instant> = if (userTime != null) setOf(toInstant(date, userTime, anchorZone))
        else sources.flatMap { candidatePoints(it, date) }.toSet()

        var cands = raw.filter { it.atZone(anchorZone).toLocalDate() == date && it.isAfter(now) }
            .filter { t -> userTime != null || plan.postingHours?.contains(t.atZone(home).toLocalTime().minuteOfDay()) ?: true }
            .map { score(it, sources, primary, cw, prefs) }
            .sortedWith(candidateOrder)

        if (cands.isEmpty()) {
            if (raw.isEmpty() && date.isAfter(now.atZone(anchorZone).toLocalDate().minusDays(1))) {
                warnings.add("${plan.format.noun}: no research window on ${date.dayOfWeek.short()} for ${Countries.name(primary)} — set your own time.")
            }
            return null
        }
        if (userTime == null && cands.first().coverage <= 0.0) {
            // Windows exist but none can be reached within posting hours on this date.
            warnings.add("${plan.format.noun} ${date}: no suggested window fits your posting hours.")
            return null
        }

        var quietNote: String? = null
        var best = cands.first()
        var notifyAt: Instant? = null
        if (settings.quietHours != null && QuietHours.isQuiet(best.instant, settings) && settings.quietPolicy == QuietPolicy.NIGHT_ALERT) {
            quietNote = "Target peak ${Fmt.dayTime(best.instant, home)} is in your quiet hours. Night-time alert is on."
        } else if (settings.quietHours != null && QuietHours.isQuiet(best.instant, settings)) {
            val original = best.instant
            if (settings.quietPolicy == QuietPolicy.NEXT_SLOT) {
                val outside = cands.filter { !QuietHours.isQuiet(it.instant, settings) && it.instant.isAfter(original) && it.coverage > 0 }
                    .sortedBy { it.instant }
                if (outside.isNotEmpty()) {
                    best = outside.first()
                    quietNote = "Best time ${Fmt.dayTime(original, home)} falls in your quiet hours; moved to the next viable slot."
                }
            }
            if (quietNote == null) {
                notifyAt = QuietHours.headsUp(original, settings)
                quietNote = "Target peak ${Fmt.dayTime(original, home)} is in your quiet hours. Earlier alert at ${Fmt.dayTime(notifyAt, home)}; you can turn on a night-time alert or pick another slot."
            }
        }

        val t = best.instant
        val primaryRec = primarySources.firstNotNullOfOrNull { covers(it, t) }
            ?: primarySources.firstNotNullOfOrNull { governing(it, t)?.first }
        val tier = when {
            userTime != null -> Tier.YOUR_CHOSEN_TIME
            primaryRec != null -> primaryRec.tier
            else -> sources.firstNotNullOfOrNull { covers(it, t) }?.tier ?: Tier.GLOBAL_BENCHMARK
        }

        val why = StringBuilder()
        val urls = LinkedHashSet<String>()
        val limitations = LinkedHashSet<String>()
        if (anchor.feedEstimate) limitations.add("Feed-based estimate: Stories were not measured.")
        if (plan.format.isLive && userTime == null) limitations.add("Set your event time or enter your own viewer activity.")
        for (c in sources.map { it.country }.distinct()) {
            val cs = sources.filter { it.country == c }
            for (a in cs) {
                val g = governing(a, t)
                val city = if (a.country == "ACCOUNT") "" else " (${Countries.city(a.zoneId.id)})"
                if (g == null) { why.append("• ${Countries.name(c)}$city: no research window for this day.\n"); continue }
                val (r, z) = g
                val inside = contains(r, z)
                val slots = r.slotsOn(z.dayOfWeek).ifEmpty { r.slotsOn(z.dayOfWeek.minus(1)).filter { it.crossesMidnight } }
                val slotText = slots.joinToString(", ") { s -> if (s.end == null) "${s.day.short()} ${hhmm(s.start)}" else "${s.day.short()} ${hhmm(s.start)}–${hhmm(s.end)} (app-selected ${hhmm(s.appMinute)})" }
                why.append("• ${Countries.name(c)}$city — ${r.tier.label}: ${if (inside) "inside" else "outside"} $slotText on ${r.clock.label}. ")
                why.append("Source: ${r.sourceLine()}. ${r.measured}")
                r.limitation?.let { limitations.add(it) }
                if (r.sourceUrl.isNotBlank()) urls.add(r.sourceUrl)
                why.append("\n")
            }
        }

        val alts = ArrayList<AltOption>()
        // Labelled alternative from a separate lower-tier observation that differs for the primary market.
        primarySources.firstOrNull()?.let { a ->
            val r1 = governingForDate(a, date)
            if (r1 != null) {
                r1.alternatives.filter { it.day == date.dayOfWeek }.forEach { s ->
                    val i = toInstant(date, s.start, r1.clock.zoneFor(a.zoneId))
                    if (i.isAfter(now)) alts.add(AltOption("Alternative ${hhmm(s.start)} (${r1.sourceTitle})", i, listOf(a.country)))
                }
                val r2 = a.records.firstOrNull { it.rank > r1.rank && it.measuresDay(date.dayOfWeek) && it.slotsOn(date.dayOfWeek).map { s -> s.start to s.end } != r1.slotsOn(date.dayOfWeek).map { s -> s.start to s.end } }
                if (r2 != null) {
                    val s = r2.slotsOn(date.dayOfWeek).first()
                    val i = toInstant(date, s.appMinute, r2.clock.zoneFor(a.zoneId))
                    why.append("• Labelled alternative — ${r2.tier.label} (${r2.sourceLine()}): ${s.label()} ${r2.clock.label}.\n")
                    if (i.isAfter(now) && i != t) alts.add(AltOption("${r2.tier.label}: ${s.label()}", i, listOf(a.country)))
                    if (r2.sourceUrl.isNotBlank()) urls.add(r2.sourceUrl)
                }
            }
        }
        // Disjoint audiences: a second option for each uncovered market.
        if (userTime == null) {
            val uncovered = sources.map { it.country }.distinct().filter { it !in best.matched && it != "ACCOUNT" }
                .sortedByDescending { cw[it] ?: 0.0 }
            for (m in uncovered.take(2)) {
                val mPrefs = sources.filter { it.country == m }.flatMap { preferredInstants(it, date) }
                val alt = cands.filter { m in it.matched }
                    .map { score(it.instant, sources, m, cw, mPrefs) }
                    .sortedWith(candidateOrder).firstOrNull() ?: continue
                alts.add(AltOption("Second option for ${Countries.name(m)}", alt.instant, alt.matched))
            }
        }
        if (userTime != null) why.insert(0, "• You chose ${hhmm(userTime)} on ${Countries.city(anchorZone.id)} time.\n")

        val matchedNames = best.matched.joinToString(", ") { Countries.name(it) }
        val pct = Math.round(best.coverage * 100)
        val reason = buildString {
            append(tier.label)
            primaryRec?.let {
                if (tier != Tier.YOUR_CHOSEN_TIME) {
                    if (it.tier == Tier.REGIONAL_STUDY) presets.regionLabel(primary, anchorZone.id)?.let { r -> append(" ($r)") }
                    if (it.tier == Tier.GLOBAL_BENCHMARK) append(" (applied in ${Countries.city(anchorZone.id)} time)")
                    append(" · ${it.sourceTitle}")
                }
            }
            if (best.matched.isNotEmpty()) append(" · covers $matchedNames ($pct%)") else append(" · outside all suggested windows")
        }
        val local = t.atZone(anchorZone)
        val id = "${profile.id}|${plan.id}|$date|$marketKey"
        return Occurrence(
            id = id, profileId = profile.id, planId = plan.id, format = plan.format, title = plan.title,
            publishAt = t, anchorZone = anchorZone.id, anchorDate = date, anchorMinute = local.toLocalTime().minuteOfDay(),
            marketKey = marketKey, coverage = best.coverage, matched = best.matched, tier = tier, reason = reason,
            why = why.toString().trim(), limitations = limitations.toList(), sourceUrls = urls.toList(), alternatives = alts.distinctBy { it.instant },
            notifyAt = notifyAt, quietNote = quietNote,
            markets = if (marketKey == "all") sources.map { it.country }.distinct() else listOf(marketKey)
        )
    }
}
