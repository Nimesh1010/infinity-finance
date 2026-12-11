package com.postclock.core

import com.postclock.core.TestSupport.at
import com.postclock.core.TestSupport.audience
import com.postclock.core.TestSupport.onDate
import com.postclock.core.TestSupport.plan
import com.postclock.core.TestSupport.planner
import com.postclock.core.TestSupport.profile
import com.postclock.core.TestSupport.settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** The acceptance cases listed in the brief. */
class AcceptanceTest {
    private val colombo = ZoneId.of("Asia/Colombo")
    private val london = ZoneId.of("Europe/London")
    private val newYork = ZoneId.of("America/New_York")

    @Test fun colomboTrialAndUkFacebookShareOneQuoteImageReminder() {
        val p = profile("LK", listOf(audience("LK", "Asia/Colombo"), audience("GB", "Europe/London")),
            listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY, prep = setOf(15))), optIns = setOf("lk_trial"))
        val now = at("2026-12-14T09:00", "Asia/Colombo")
        val r = planner.plan(p, settings(), now)
        val occ = onDate(r, "2026-12-17").single()
        assertEquals(at("2026-12-17T21:00", "Asia/Colombo"), occ.publishAt)
        assertEquals("Thu 15:30", "${Fmt.dayName(occ.publishAt.atZone(london).dayOfWeek)} ${Fmt.time(occ.publishAt, london)}")
        assertEquals(listOf("LK", "GB"), occ.matched)
        assertEquals(1.0, occ.coverage, 1e-9)
        assertEquals(Tier.LOCAL_SURVEY, occ.tier)
        assertEquals("GMT", Fmt.abbreviation(occ.publishAt, london))
        assertEquals("Time to post your Facebook quote image", occ.format.reminderText(p.topics))
        assertEquals("Time to post your Facebook quote image for Sri Lanka and the United Kingdom", occ.format.reminderText(p.topics, occ.markets))

        val alarms = Reminders.desiredAlarms(listOf(occ), listOf(p), settings(), now)
        val prep = alarms.single { it.kind == AlarmKind.PREP }
        assertEquals("20:45", Fmt.time(prep.at, colombo))
        assertEquals("21:00", Fmt.time(alarms.single { it.kind == AlarmKind.PUBLISH }.at, colombo))
    }

    @Test fun newYorkShortKeepsFridayLabelAcrossSeasons() {
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(FormatPlan("s", Format.YT_SHORT, ScheduleMode.RECOMMENDED, perWeek = 1)))
        assertEquals(listOf(DayOfWeek.FRIDAY), planner.recommendedDays(p, p.plans[0]))

        val dec = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-18").single()
        assertEquals(at("2026-12-18T16:00", "America/New_York"), dec.publishAt)
        assertEquals("Sat 19 Dec, 02:30", Fmt.dayTime(dec.publishAt, colombo))
        assertEquals(DayOfWeek.FRIDAY, dec.anchorDate.dayOfWeek)
        assertEquals("America/New_York", dec.anchorZone)
        assertEquals(16 * 60, dec.anchorMinute)
        assertTrue(dec.alternatives.any { it.label.contains("18:00") } && dec.alternatives.any { it.label.contains("19:00") })

        val jul = onDate(planner.plan(p, settings(), at("2026-06-29T00:00", "UTC")), "2026-07-03").single()
        assertEquals("Sat 4 Jul, 01:30", Fmt.dayTime(jul.publishAt, colombo))
        assertEquals(DayOfWeek.FRIDAY, jul.anchorDate.dayOfWeek)
        assertTrue(Fmt.weekdayDiffers(jul.publishAt, colombo, newYork))
    }

    @Test fun nationalAestSlotShowsInSydneyAndPerth() {
        val t = planner.toInstant(LocalDate.of(2026, 12, 17), 17 * 60, ZoneOffset.of("+10:00"))
        assertEquals("18:00", Fmt.time(t, ZoneId.of("Australia/Sydney")))
        assertEquals("15:00", Fmt.time(t, ZoneId.of("Australia/Perth")))
        assertEquals("AEDT", Fmt.abbreviation(t, ZoneId.of("Australia/Sydney")))

        val p = profile("AU", listOf(audience("AU", "Australia/Sydney", "Australia/Perth")), listOf(plan(Format.IG_PHOTO, DayOfWeek.THURSDAY)))
        val srcs = planner.sources(p, Format.IG_PHOTO)
        assertEquals(2, srcs.size)
        srcs.forEach { assertEquals("au-ig", planner.covers(it, t)?.id) }
        srcs.forEach { assertNull(planner.covers(it, t.minusSeconds(15 * 60))) }
        val occ = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-17").single()
        assertEquals(planner.toInstant(LocalDate.of(2026, 12, 17), 19 * 60 + 30, ZoneOffset.of("+10:00")), occ.publishAt)
        assertEquals(1.0, occ.coverage, 1e-9)
    }
}
