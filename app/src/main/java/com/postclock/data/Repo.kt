package com.postclock.data

import android.content.Context
import com.postclock.alarm.AndroidAlarmGateway
import com.postclock.alarm.AndroidZones
import com.postclock.alarm.Notifier
import com.postclock.core.AlarmKind
import com.postclock.core.AlarmMode
import com.postclock.core.AlarmSpec
import com.postclock.core.AltOption
import com.postclock.core.AppSettings
import com.postclock.core.Countries
import com.postclock.core.MemoryRegistry
import com.postclock.core.OccStatus
import com.postclock.core.Occurrence
import com.postclock.core.Planner
import com.postclock.core.PresetRepository
import com.postclock.core.Profile
import com.postclock.core.Reminders
import com.postclock.core.ZoneDirectory
import com.postclock.core.minuteOfDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId

/** Single source of truth. Every change re-plans, merges, persists and reconciles alarms under one lock. */
class Repo private constructor(private val ctx: Context) {
    private val dao = PostDb.get(ctx).dao()
    private val mutex = Mutex()

    val presets: PresetRepository by lazy {
        PresetRepository.parse(ctx.assets.open("presets.json").bufferedReader().use { it.readText() })
    }
    val planner: Planner by lazy { Planner(presets) }
    val zones: ZoneDirectory = AndroidZones

    private val _warnings = MutableStateFlow<List<String>>(emptyList())
    val warnings: StateFlow<List<String>> = _warnings

    val settingsFlow: Flow<AppSettings> = dao.observeKv(K_SETTINGS).map { AppSettings.fromJson(it?.json) }
    val profilesFlow: Flow<List<Profile>> = dao.observeKv(K_PROFILES).map { Profile.listFromJson(it?.json) }
    val occurrencesFlow: Flow<List<Occurrence>> = dao.observeOcc().map { l -> l.mapNotNull { runCatching { Occurrence.fromJson(it.json) }.getOrNull() } }

    suspend fun settings(): AppSettings = AppSettings.fromJson(dao.kv(K_SETTINGS)?.json)
    suspend fun profiles(): List<Profile> = Profile.listFromJson(dao.kv(K_PROFILES)?.json)
    private suspend fun occurrences(): List<Occurrence> = dao.allOcc().mapNotNull { runCatching { Occurrence.fromJson(it.json) }.getOrNull() }

    fun alarmMode(s: AppSettings): AlarmMode = Reminders.alarmMode(s.preciseMode, AndroidAlarmGateway.canScheduleExact(ctx))

    // ------------------------------------------------------------------ writes

    suspend fun completeOnboarding(settings: AppSettings, profile: Profile) = mutex.withLock {
        writeSettings(settings.copy(onboarded = true))
        writeProfiles(upsert(profiles(), profile))
        regenerateLocked(setOf(profile.id))
        reconcileLocked(full = false)
    }

    suspend fun saveSettings(s: AppSettings) = mutex.withLock {
        val old = settings()
        writeSettings(s)
        val full = old.preciseMode != s.preciseMode || old.homeZone != s.homeZone || old.remindersEnabled != s.remindersEnabled
        regenerateLocked(profiles().map { it.id }.toSet())
        reconcileLocked(full)
    }

    suspend fun saveProfile(p: Profile, settings: AppSettings? = null) = mutex.withLock {
        settings?.let { writeSettings(it) }
        writeProfiles(upsert(profiles(), p))
        regenerateLocked(setOf(p.id))
        reconcileLocked(false)
    }

    suspend fun deleteProfile(id: String) = mutex.withLock {
        val list = profiles()
        if (list.size <= 1) return@withLock Unit
        writeProfiles(list.filterNot { it.id == id })
        val keep = occurrences().filter { it.profileId != id || it.status.isFinal }
        saveOccurrences(keep)
        reconcileLocked(false)
    }

    /** App launch, worker refill, reboot, time or time-zone change. */
    suspend fun refresh(full: Boolean) = mutex.withLock {
        regenerateLocked(profiles().map { it.id }.toSet())
        reconcileLocked(full)
    }

    suspend fun onSystemEvent(action: String?) {
        if (action == "android.intent.action.TIMEZONE_CHANGED") mutex.withLock {
            val s = settings()
            if (s.followPhone && s.homeZone != ZoneId.systemDefault().id) writeSettings(s.copy(homeZone = ZoneId.systemDefault().id))
            Unit
        }
        refresh(full = true)
    }

    suspend fun snooze(id: String) = update(id) { Reminders.snooze(it, Instant.now()) }
    suspend fun markPosted(id: String) = update(id) { Reminders.markPosted(it, Instant.now()) }
    suspend fun skip(id: String) = update(id) { Reminders.skip(it) }
    suspend fun delete(id: String) = update(id) { it.copy(status = OccStatus.CANCELLED, snoozeUntil = null) }
    suspend fun reopen(id: String) = update(id) { it.copy(status = OccStatus.PENDING, version = it.version + 1) }

    suspend fun editTime(id: String, at: Instant) = update(id) {
        val z = at.atZone(Countries.safeZone(it.anchorZone))
        Reminders.editTime(it, at, z.toLocalDate(), z.toLocalTime().minuteOfDay())
    }

    suspend fun useAlternative(id: String, alt: AltOption) = update(id) {
        val z = alt.instant.atZone(Countries.safeZone(it.anchorZone))
        Reminders.editTime(it, alt.instant, z.toLocalDate(), z.toLocalTime().minuteOfDay()).copy(reason = "Your chosen time · ${alt.label}")
    }

    private suspend fun update(id: String, f: (Occurrence) -> Occurrence) = mutex.withLock {
        val all = occurrences()
        val o = all.firstOrNull { it.id == id } ?: return@withLock Unit
        val n = f(o)
        saveOccurrences(all.map { if (it.id == id) n else it })
        reconcileLocked(false)
        if (n.status.isFinal || n.status == OccStatus.SNOOZED) Notifier.cancel(ctx, id)
        Unit
    }

    suspend fun occurrence(id: String): Occurrence? = dao.occ(id)?.let { runCatching { Occurrence.fromJson(it.json) }.getOrNull() }

    /** Alarm broadcast: decide, notify at most once, remember what fired. */
    suspend fun handleAlarm(spec: AlarmSpec) = mutex.withLock {
        val all = occurrences()
        val o = all.firstOrNull { it.id == spec.occurrenceId }
        val s = settings()
        val allowed = Notifier.canNotify(ctx)
        when (Reminders.onFire(o, spec, allowed, s.remindersEnabled)) {
            Reminders.FireDecision.NOTIFY -> {
                val profile = profiles().firstOrNull { it.id == o!!.profileId }
                Notifier.show(ctx, o!!, spec, profile, s)
                saveOccurrences(all.map { if (it.id == o.id) Reminders.recordFired(o, spec, blocked = false) else it })
            }
            Reminders.FireDecision.BLOCKED ->
                saveOccurrences(all.map { if (it.id == o!!.id) Reminders.recordFired(o, spec, blocked = true) else it })
            else -> Unit
        }
        if (spec.kind == AlarmKind.SNOOZE && o != null && o.status == OccStatus.SNOOZED) {
            saveOccurrences(occurrences().map { if (it.id == o.id) it.copy(status = OccStatus.PENDING, snoozeUntil = null) else it })
        }
        Unit
    }

    // ------------------------------------------------------------------ internals

    private suspend fun regenerateLocked(profileIds: Set<String>) {
        val settings = settings()
        val profiles = profiles()
        val now = Instant.now()
        val warnings = ArrayList<String>()
        val planned = profiles.filter { it.id in profileIds }.flatMap { p ->
            val r = planner.plan(p, settings, now)
            warnings.addAll(r.warnings)
            r.occurrences
        }
        val livePlans = profiles.flatMap { p -> p.plans.map { p.id to it.id } }.toSet()
        val merged = Reminders.merge(occurrences(), planned, profileIds, now)
            .filter { it.status.isFinal || (it.profileId to it.planId) in livePlans }
            // keep a bounded history
            .filter { it.status != OccStatus.CANCELLED || it.publishAt.isAfter(now.minusSeconds(90L * 86400)) }
        saveOccurrences(merged)
        _warnings.value = warnings.distinct()
    }

    private suspend fun reconcileLocked(full: Boolean) {
        val s = settings()
        val desired = Reminders.desiredAlarms(occurrences(), profiles(), s, Instant.now())
        val reg = MemoryRegistry()
        dao.alarms().forEach {
            reg.put(AlarmSpec(it.alarmKey, it.occurrenceId, AlarmKind.valueOf(it.kind), Instant.ofEpochMilli(it.atMs), it.version, it.minutesBefore))
        }
        val gateway = AndroidAlarmGateway(ctx, alarmMode(s) == AlarmMode.EXACT)
        Reminders.reconcile(desired, reg, gateway, full)
        dao.replaceAlarms(reg.all().values.map {
            AlarmEntity(it.key, it.occurrenceId, it.kind.name, it.at.toEpochMilli(), it.version, it.minutesBefore)
        })
    }

    private suspend fun saveOccurrences(list: List<Occurrence>) =
        dao.replaceOccurrences(list.map { OccEntity(it.id, it.profileId, it.publishAt.toEpochMilli(), it.status.name, it.toJson()) })

    private suspend fun writeSettings(s: AppSettings) = dao.putKv(KvEntity(K_SETTINGS, s.toJson()))
    private suspend fun writeProfiles(l: List<Profile>) = dao.putKv(KvEntity(K_PROFILES, Profile.listToJson(l)))
    private fun upsert(list: List<Profile>, p: Profile) = if (list.any { it.id == p.id }) list.map { if (it.id == p.id) p else it } else list + p

    companion object {
        private const val K_SETTINGS = "settings"
        private const val K_PROFILES = "profiles"
        @Volatile private var instance: Repo? = null
        fun get(ctx: Context): Repo = instance ?: synchronized(this) { instance ?: Repo(ctx.applicationContext).also { instance = it } }
    }
}
