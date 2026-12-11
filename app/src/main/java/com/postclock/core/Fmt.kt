package com.postclock.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

object Fmt {
    /** Follows the phone's 12/24-hour preference in the UI; data and tests stay 24-hour. */
    @Volatile var h24: Boolean = true
    private val t24 = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH)
    private val t12 = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)
    private val dateF = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
    private val dayF = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH)

    fun dayTime(t: Instant, zone: ZoneId): String = "${dateF.format(t.atZone(zone))}, ${time(t, zone)}"
    fun time(t: Instant, zone: ZoneId): String =
        if (h24) t24.format(t.atZone(zone)) else t12.format(t.atZone(zone)).replace("AM", "am").replace("PM", "pm")
    fun date(t: Instant, zone: ZoneId): String = dateF.format(t.atZone(zone))

    /** "7:30 am · Mon 14 Dec" */
    fun timeDate(t: Instant, zone: ZoneId): String = "${time(t, zone)} · ${date(t, zone)}"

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
