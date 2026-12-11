package com.postclock.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Fmt {
    private val dayTimeF = DateTimeFormatter.ofPattern("EEE d MMM, HH:mm", Locale.ENGLISH)
    private val timeF = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val dayF = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    fun dayTime(t: Instant, zone: ZoneId): String = dayTimeF.format(t.atZone(zone))
    fun time(t: Instant, zone: ZoneId): String = timeF.format(t.atZone(zone))

    /** Seasonal abbreviation for the date, e.g. GMT or BST for London; falls back to the UTC offset. */
    fun abbreviation(t: Instant, zone: ZoneId): String {
        val z = t.atZone(zone)
        val name = zone.rules.let { r ->
            val dst = r.isDaylightSavings(t)
            java.util.TimeZone.getTimeZone(zone).getDisplayName(dst, java.util.TimeZone.SHORT, Locale.UK)
        }
        return if (name.startsWith("GMT+") || name.startsWith("GMT-") || name.startsWith("UTC")) "UTC" + z.offset.id.replace("Z", "+00:00") else name
    }

    fun clockLine(t: Instant, zone: ZoneId, withAbbr: Boolean = false): String {
        val base = "${dayF.format(t.atZone(zone))} ${time(t, zone)} ${Countries.city(zone.id)}"
        return if (withAbbr) "$base (${abbreviation(t, zone)})" else base
    }

    /** "Thu 21:00 Colombo · Thu 15:30 London (GMT)": both clocks, with weekdays, when they differ. */
    fun bothClocks(t: Instant, home: ZoneId, audience: ZoneId): String {
        val h = clockLine(t, home)
        if (home.rules.getOffset(t) == audience.rules.getOffset(t) && home.id == audience.id) return h
        return "$h · ${clockLine(t, audience, withAbbr = true)}"
    }

    fun weekdayDiffers(t: Instant, a: ZoneId, b: ZoneId) = t.atZone(a).dayOfWeek != t.atZone(b).dayOfWeek

    fun dayName(d: java.time.DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
}
