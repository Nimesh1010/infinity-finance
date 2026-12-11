package com.postclock.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.postclock.core.AlarmGateway
import com.postclock.core.AlarmKind
import com.postclock.core.AlarmSpec
import com.postclock.core.CuratedZones
import com.postclock.core.ZoneDirectory
import java.time.Instant
import java.util.Locale

/** One-shot AlarmManager alarms. Each alarm has its own data URI, so the same key always replaces rather than duplicates. */
class AndroidAlarmGateway(private val ctx: Context, private val exact: Boolean) : AlarmGateway {
    private val am = ctx.getSystemService(AlarmManager::class.java)

    override fun schedule(spec: AlarmSpec) {
        val pi = PendingIntent.getBroadcast(ctx, 0, intentFor(ctx, spec), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val at = spec.at.toEpochMilli()
        try {
            if (exact && canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    override fun cancel(key: String) {
        val i = Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE).setData(uriFor(key))
        PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            am.cancel(it); it.cancel()
        }
    }

    companion object {
        const val ACTION_FIRE = "com.postclock.FIRE"

        fun canScheduleExact(ctx: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

        fun uriFor(key: String): Uri = Uri.parse("postclock://alarm/" + Uri.encode(key))

        fun intentFor(ctx: Context, spec: AlarmSpec): Intent =
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_FIRE).setData(uriFor(spec.key))
                .putExtra("key", spec.key).putExtra("occ", spec.occurrenceId).putExtra("kind", spec.kind.name)
                .putExtra("at", spec.at.toEpochMilli()).putExtra("version", spec.version).putExtra("min", spec.minutesBefore)

        fun specFrom(i: Intent): AlarmSpec? {
            val key = i.getStringExtra("key") ?: return null
            val occ = i.getStringExtra("occ") ?: return null
            val kind = runCatching { AlarmKind.valueOf(i.getStringExtra("kind") ?: "") }.getOrNull() ?: return null
            return AlarmSpec(key, occ, kind, Instant.ofEpochMilli(i.getLongExtra("at", 0)), i.getIntExtra("version", 0), i.getIntExtra("min", 0))
        }
    }
}

/** Curated friendly zones first; ICU fills in every other country so any market can be chosen. */
object AndroidZones : ZoneDirectory {
    override fun zonesFor(code: String): List<String> {
        CuratedZones.zonesFor(code).takeIf { it.isNotEmpty() }?.let { return it }
        return try {
            android.icu.util.TimeZone.getAvailableIDs(android.icu.util.TimeZone.SystemTimeZoneType.CANONICAL_LOCATION, code, null)
                .filter { runCatching { java.time.ZoneId.of(it) }.isSuccess }
                .sorted()
        } catch (e: Exception) { emptyList() }
    }

    override fun allCountryCodes(): List<String> = (Locale.getISOCountries().toList() + CuratedZones.allCountryCodes()).distinct()
}
