package com.postclock.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

enum class OccStatus(val label: String) {
    PENDING("Pending"), SNOOZED("Snoozed"), POSTED("Posted"), SKIPPED("Skipped"), CANCELLED("Cancelled");
    val isFinal get() = this == POSTED || this == SKIPPED || this == CANCELLED
}

data class AltOption(val label: String, val instant: Instant, val matched: List<String>) {
    fun toJson(): JObj = mapOf("label" to label, "at" to instant.epochSecond, "matched" to matched)
    companion object { fun fromJson(o: JObj) = AltOption(o.str("label"), Instant.ofEpochSecond(o.long("at") ?: 0), o.strs("matched")) }
}

/** One planned post. The audience anchor (zone, date, minute) is kept so labels and recurrences use the audience's day. */
data class Occurrence(
    val id: String,
    val profileId: String,
    val planId: String,
    val format: Format,
    val title: String,
    val publishAt: Instant,
    val anchorZone: String,
    val anchorDate: LocalDate,
    val anchorMinute: Int,
    val marketKey: String,
    val coverage: Double,
    val matched: List<String>,
    val tier: Tier,
    val reason: String,
    val why: String,
    val limitations: List<String> = emptyList(),
    val sourceUrls: List<String> = emptyList(),
    val alternatives: List<AltOption> = emptyList(),
    val notifyAt: Instant? = null,
    val quietNote: String? = null,
    val status: OccStatus = OccStatus.PENDING,
    val snoozeUntil: Instant? = null,
    val version: Int = 1,
    val userEdited: Boolean = false,
    val postedAt: Instant? = null,
    val firedKeys: Set<String> = emptySet(),
    val notificationBlocked: Boolean = false,
    /** Target markets this opportunity is for (only selected markets ever appear). */
    val markets: List<String> = emptyList(),
    /** Per-opportunity reminder switch. */
    val reminderOn: Boolean = true,
    /** Ring at the target peak even inside quiet hours. */
    val allowNight: Boolean = false
) {
    fun sameTiming(o: Occurrence) = publishAt == o.publishAt && notifyAt == o.notifyAt

    fun toJson(): String = Json.stringify(mapOf(
        "id" to id, "profileId" to profileId, "planId" to planId, "format" to format.name, "title" to title,
        "publishAt" to publishAt.epochSecond, "anchorZone" to anchorZone, "anchorDate" to anchorDate.toString(), "anchorMinute" to anchorMinute,
        "marketKey" to marketKey, "coverage" to coverage, "matched" to matched, "tier" to tier.name, "reason" to reason, "why" to why,
        "limitations" to limitations, "sourceUrls" to sourceUrls, "alternatives" to alternatives.map { it.toJson() },
        "notifyAt" to notifyAt?.epochSecond, "quietNote" to quietNote, "status" to status.name, "snoozeUntil" to snoozeUntil?.epochSecond,
        "version" to version, "userEdited" to userEdited, "postedAt" to postedAt?.epochSecond, "firedKeys" to firedKeys.toList(),
        "notificationBlocked" to notificationBlocked, "markets" to markets, "reminderOn" to reminderOn, "allowNight" to allowNight
    ))

    companion object {
        fun fromJson(s: String): Occurrence {
            val o = Json.parseObject(s)
            return Occurrence(
                id = o.str("id"), profileId = o.str("profileId"), planId = o.str("planId"), format = Format.valueOf(o.str("format")),
                title = o.strOrNull("title") ?: "", publishAt = Instant.ofEpochSecond(o.long("publishAt")!!), anchorZone = o.str("anchorZone"),
                anchorDate = LocalDate.parse(o.str("anchorDate")), anchorMinute = o.int("anchorMinute"), marketKey = o.strOrNull("marketKey") ?: "all",
                coverage = o.dbl("coverage") ?: 0.0, matched = o.strs("matched"), tier = Tier.valueOf(o.str("tier")),
                reason = o.strOrNull("reason") ?: "", why = o.strOrNull("why") ?: "", limitations = o.strs("limitations"),
                sourceUrls = o.strs("sourceUrls"), alternatives = o.objs("alternatives").map { AltOption.fromJson(it) },
                notifyAt = o.long("notifyAt")?.let { Instant.ofEpochSecond(it) }, quietNote = o.strOrNull("quietNote"),
                status = OccStatus.valueOf(o.strOrNull("status") ?: "PENDING"), snoozeUntil = o.long("snoozeUntil")?.let { Instant.ofEpochSecond(it) },
                version = o.int("version", 1), userEdited = o.bool("userEdited"), postedAt = o.long("postedAt")?.let { Instant.ofEpochSecond(it) },
                firedKeys = o.strs("firedKeys").toSet(), notificationBlocked = o.bool("notificationBlocked"),
                markets = o.strs("markets"), reminderOn = o.bool("reminderOn", true), allowNight = o.bool("allowNight")
            )
        }
    }
}

enum class AlarmKind { PREP, UPLOAD, PUBLISH, SNOOZE }

/** A one-shot alarm. [key] is stable per occurrence + kind (+ minutes), so rescheduling replaces rather than duplicates. */
data class AlarmSpec(val key: String, val occurrenceId: String, val kind: AlarmKind, val at: Instant, val version: Int, val minutesBefore: Int = 0) {
    val firedKey get() = "$key@${at.epochSecond}"
}

interface AlarmGateway {
    fun schedule(spec: AlarmSpec)
    fun cancel(key: String)
}

/** Persistent record of what was handed to the OS, so reconciliation is idempotent. */
interface AlarmRegistry {
    fun all(): Map<String, AlarmSpec>
    fun put(spec: AlarmSpec)
    fun remove(key: String)
    fun clear()
}

class MemoryRegistry : AlarmRegistry {
    val map = LinkedHashMap<String, AlarmSpec>()
    override fun all() = map.toMap()
    override fun put(spec: AlarmSpec) { map[spec.key] = spec }
    override fun remove(key: String) { map.remove(key) }
    override fun clear() = map.clear()
}

enum class AlarmMode { EXACT, INEXACT }

object Reminders {
    val SNOOZE: Duration = Duration.ofMinutes(15)

    fun alarmMode(preciseRequested: Boolean, canScheduleExact: Boolean): AlarmMode =
        if (preciseRequested && canScheduleExact) AlarmMode.EXACT else AlarmMode.INEXACT

    /** True when the UI must warn that delivery may be delayed. */
    fun mayBeDelayed(preciseRequested: Boolean, canScheduleExact: Boolean) = alarmMode(preciseRequested, canScheduleExact) == AlarmMode.INEXACT

    private fun quietAdjusted(t: Instant, s: AppSettings, o: Occurrence? = null): Instant =
        if (o?.allowNight != true && s.quietHours != null && s.quietPolicy == QuietPolicy.BEFORE_QUIET && QuietHours.isQuiet(t, s)) QuietHours.headsUp(t, s) else t

    /** All alarms that should exist now. Final, paused or disabled items get none. */
    fun desiredAlarms(
        occurrences: List<Occurrence>, profiles: List<Profile>, settings: AppSettings, now: Instant,
        horizon: Duration = Duration.ofDays(8)
    ): List<AlarmSpec> {
        if (!settings.remindersEnabled) return emptyList()
        val plans = profiles.flatMap { p -> p.plans.map { (p.id to it.id) to (p to it) } }.toMap()
        val limit = now.plus(horizon)
        val out = ArrayList<AlarmSpec>()
        for (o in occurrences) {
            if (o.status.isFinal || !o.reminderOn) continue
            val (profile, plan) = plans[o.profileId to o.planId] ?: continue
            if (profile.paused || !plan.enabled) continue
            if (o.status == OccStatus.SNOOZED) {
                val s = o.snoozeUntil
                if (s != null && s.isAfter(now)) out.add(AlarmSpec("${o.id}#SNOOZE", o.id, AlarmKind.SNOOZE, s, o.version))
                // A snoozed preparation alert must not swallow a later publish alert.
                val pub = (if (o.allowNight) null else o.notifyAt) ?: quietAdjusted(o.publishAt, settings, o)
                if (plan.publishAlert && pub.isAfter(s ?: now) && pub.isAfter(now) && !pub.isAfter(limit))
                    out.add(AlarmSpec("${o.id}#PUBLISH", o.id, AlarmKind.PUBLISH, pub, o.version))
                continue
            }
            val specs = ArrayList<AlarmSpec>()
            if (plan.publishAlert) specs.add(AlarmSpec("${o.id}#PUBLISH", o.id, AlarmKind.PUBLISH, (if (o.allowNight) null else o.notifyAt) ?: quietAdjusted(o.publishAt, settings, o), o.version))
            for (m in plan.prepMinutes.sorted()) {
                val t = quietAdjusted(o.publishAt.minus(Duration.ofMinutes(m.toLong())), settings, o)
                specs.add(AlarmSpec("${o.id}#PREP$m", o.id, AlarmKind.PREP, t, o.version, m))
            }
            plan.uploadLeadMinutes?.takeIf { it > 0 && o.format.isLongVideo }?.let { m ->
                val t = quietAdjusted(o.publishAt.minus(Duration.ofMinutes(m.toLong())), settings, o)
                specs.add(AlarmSpec("${o.id}#UPLOAD", o.id, AlarmKind.UPLOAD, t, o.version, m))
            }
            // Alerts moved to the same heads-up moment collapse into one.
            specs.filter { it.at.isAfter(now) && !it.at.isAfter(limit) }
                .distinctBy { it.at }
                .forEach { out.add(it) }
        }
        return out
    }

    /** Make the OS state match [desired]. Returns number of schedule calls. [fullRebuild] after reboot, time change or permission change. */
    fun reconcile(desired: List<AlarmSpec>, registry: AlarmRegistry, gateway: AlarmGateway, fullRebuild: Boolean): Int {
        if (fullRebuild) {
            registry.all().keys.forEach { gateway.cancel(it) }
            registry.clear()
        }
        val want = desired.associateBy { it.key }
        for ((k, _) in registry.all()) if (k !in want) { gateway.cancel(k); registry.remove(k) }
        var n = 0
        val have = registry.all()
        for (spec in desired) {
            val e = have[spec.key]
            if (e == null || e.at != spec.at || e.version != spec.version) {
                gateway.schedule(spec); registry.put(spec); n++
            }
        }
        return n
    }

    enum class FireDecision { NOTIFY, BLOCKED, IGNORE_MISSING, IGNORE_DONE, IGNORE_STALE, IGNORE_DUPLICATE }

    /** Guards against late, stale or duplicate broadcasts re-notifying completed posts. */
    fun onFire(o: Occurrence?, spec: AlarmSpec, notificationsAllowed: Boolean, remindersEnabled: Boolean = true): FireDecision = when {
        o == null -> FireDecision.IGNORE_MISSING
        o.status.isFinal -> FireDecision.IGNORE_DONE
        !remindersEnabled -> FireDecision.IGNORE_DONE
        spec.version != o.version -> FireDecision.IGNORE_STALE
        spec.kind == AlarmKind.SNOOZE && o.status != OccStatus.SNOOZED -> FireDecision.IGNORE_STALE
        spec.firedKey in o.firedKeys -> FireDecision.IGNORE_DUPLICATE
        !notificationsAllowed -> FireDecision.BLOCKED
        else -> FireDecision.NOTIFY
    }

    fun recordFired(o: Occurrence, spec: AlarmSpec, blocked: Boolean) =
        o.copy(firedKeys = o.firedKeys + spec.firedKey, notificationBlocked = blocked)

    fun snooze(o: Occurrence, now: Instant) =
        if (o.status.isFinal) o else o.copy(status = OccStatus.SNOOZED, snoozeUntil = now.plus(SNOOZE))

    fun markPosted(o: Occurrence, now: Instant) = o.copy(status = OccStatus.POSTED, postedAt = now, snoozeUntil = null)
    fun skip(o: Occurrence) = o.copy(status = OccStatus.SKIPPED, snoozeUntil = null)

    fun editTime(o: Occurrence, at: Instant, anchorDate: LocalDate, anchorMinute: Int) = o.copy(
        publishAt = at, anchorDate = anchorDate, anchorMinute = anchorMinute, notifyAt = null, quietNote = null,
        userEdited = true, version = o.version + 1, status = if (o.status.isFinal) o.status else OccStatus.PENDING, snoozeUntil = null,
        tier = Tier.YOUR_CHOSEN_TIME, reason = "Your chosen time"
    )

    /**
     * Merge a fresh plan into stored occurrences for the regenerated profiles.
     * Final posts keep their history; user edits stand; changed timing bumps the version (stale alarms are then ignored);
     * future pending items no longer planned are removed (their alarms are cancelled by reconcile).
     */
    fun merge(existing: List<Occurrence>, planned: List<Occurrence>, regeneratedProfiles: Set<String>, now: Instant): List<Occurrence> {
        val ex = existing.associateBy { it.id }
        val out = LinkedHashMap<String, Occurrence>()
        for (p in planned) {
            val e = ex[p.id]
            out[p.id] = when {
                e == null -> p
                e.status.isFinal || e.userEdited -> e
                e.sameTiming(p) -> p.copy(status = e.status, snoozeUntil = e.snoozeUntil, version = e.version, firedKeys = e.firedKeys,
                    notificationBlocked = e.notificationBlocked, reminderOn = e.reminderOn, allowNight = e.allowNight)
                else -> p.copy(version = e.version + 1, reminderOn = e.reminderOn, allowNight = e.allowNight)
            }
        }
        for (e in existing) {
            if (e.id in out) continue
            val regenerated = e.profileId in regeneratedProfiles
            val keep = !regenerated || e.status.isFinal || e.userEdited || !e.publishAt.isAfter(now)
            if (keep) out[e.id] = e
        }
        return out.values.sortedBy { it.publishAt }
    }
}
