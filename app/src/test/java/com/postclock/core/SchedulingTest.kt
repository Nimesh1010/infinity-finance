package com.postclock.core

import com.postclock.core.TestSupport.at
import com.postclock.core.TestSupport.audience
import com.postclock.core.TestSupport.onDate
import com.postclock.core.TestSupport.plan
import com.postclock.core.TestSupport.planner
import com.postclock.core.TestSupport.presets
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

class SchedulingTest {
    private val colombo = ZoneId.of("Asia/Colombo")

    @Test fun disjointAudiencesGetOneOpportunityPerMarket() {
        val p = profile("LK", listOf(audience("LK", "Asia/Colombo"), audience("AU", "Australia/Sydney")),
            listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY)), optIns = setOf("lk_trial"))
        val occs = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-17")
        assertEquals(2, occs.size)
        val lk = occs.single { it.marketKey == "LK" }
        val au = occs.single { it.marketKey == "AU" }
        assertEquals(at("2026-12-17T21:00", "Asia/Colombo"), lk.publishAt)
        assertEquals(Instant.parse("2026-12-17T08:30:00Z"), au.publishAt) // 18:30 AEST midpoint
        assertEquals(listOf("AU"), au.markets)
        // Forcing one shared upload keeps the primary peak and offers a labelled second option.
        val shared = p.copy(plans = listOf(p.plans[0].copy(marketMode = MarketMode.COMBINED)))
        val occ = onDate(planner.plan(shared, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-17").single()
        assertEquals(0.5, occ.coverage, 1e-9)
        assertEquals(Instant.parse("2026-12-17T08:30:00Z"), occ.alternatives.single { it.label.contains("Australia") }.instant)
    }

    @Test fun quarterHourAndHalfHourZones() {
        val p = profile("NP", listOf(audience("NP", "Asia/Kathmandu"), audience("GB", "Europe/London")),
            listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY)))
        val occs = onDate(planner.plan(p, settings(home = "Asia/Kathmandu"), at("2026-12-14T00:00", "UTC")), "2026-12-17")
        val occ = occs.single { it.marketKey == "NP" }
        assertEquals(Instant.parse("2026-12-17T03:15:00Z"), occ.publishAt) // 09:00 Kathmandu (+05:45)
        assertEquals(Tier.GLOBAL_BENCHMARK, occ.tier)
        val uk = occs.single { it.marketKey == "GB" }
        assertEquals(Instant.parse("2026-12-17T18:00:00Z"), uk.publishAt)
        assertEquals("23:45", Fmt.time(uk.publishAt, ZoneId.of("Asia/Kathmandu")))
        // A Kathmandu quarter-hour grid point lands exactly on London's 15:00 window start.
        val gb = planner.sources(p, Format.FB_PHOTO).single { it.country == "GB" }
        assertNotNull(planner.covers(gb, at("2026-12-17T20:45", "Asia/Kathmandu")))
        assertNull(planner.covers(gb, at("2026-12-17T20:30", "Asia/Kathmandu")))
        // Half-hour zones: Colombo and Kolkata share +05:30.
        assertEquals(Fmt.time(occ.publishAt, colombo), Fmt.time(occ.publishAt, ZoneId.of("Asia/Kolkata")))
        assertEquals("08:45", Fmt.time(occ.publishAt, colombo))
    }

    @Test fun daylightSavingGapShiftsForwardOnce() {
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(plan(Format.YT_SHORT, userTime = "02:30", mode = ScheduleMode.EVERY_DAY)))
        val r = planner.plan(p, settings(), at("2026-03-07T00:00", "UTC"))
        val occ = onDate(r, "2026-03-08").single()
        assertEquals(Instant.parse("2026-03-08T07:30:00Z"), occ.publishAt) // 03:30 EDT
        assertEquals(Tier.YOUR_CHOSEN_TIME, occ.tier)
        assertEquals(r.occurrences.size, r.occurrences.map { it.id }.toSet().size)
    }

    @Test fun repeatedHourUsesEarlierOffsetOnce() {
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(plan(Format.YT_SHORT, userTime = "01:30", mode = ScheduleMode.EVERY_DAY)))
        val r = planner.plan(p, settings(), at("2026-10-30T00:00", "UTC"))
        val occ = onDate(r, "2026-11-01").single()
        assertEquals(Instant.parse("2026-11-01T05:30:00Z"), occ.publishAt) // 01:30 EDT, first occurrence
        val desired = Reminders.desiredAlarms(r.occurrences, listOf(p), settings(), at("2026-10-31T12:00", "UTC"))
        assertEquals(desired.size, desired.map { it.key }.toSet().size)
    }

    @Test fun overnightQuietHoursGiveAdvanceNotice() {
        val quiet = MinuteRange(22 * 60, 7 * 60)
        assertTrue(quiet.crossesMidnight)
        val s = settings(quiet = quiet)
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(FormatPlan("s", Format.YT_SHORT, ScheduleMode.RECOMMENDED, perWeek = 1, prepMinutes = setOf(30))))
        val occ = onDate(planner.plan(p, s, at("2026-12-14T00:00", "UTC")), "2026-12-18").single()
        assertEquals(at("2026-12-19T02:30", "Asia/Colombo"), occ.publishAt) // original publish time kept
        assertEquals(at("2026-12-18T21:45", "Asia/Colombo"), occ.notifyAt)
        assertNotNull(occ.quietNote)
        val alarms = Reminders.desiredAlarms(listOf(occ), listOf(p), s, at("2026-12-18T12:00", "Asia/Colombo"))
        // Prep (02:00) and publish (02:30) both fall in quiet hours and collapse to the single heads-up.
        assertEquals(1, alarms.size)
        assertEquals(at("2026-12-18T21:45", "Asia/Colombo"), alarms.single().at)
    }

    @Test fun quietHoursNextViableSlot() {
        val s = settings(quiet = MinuteRange(21 * 60, 9 * 60 + 15), policy = QuietPolicy.NEXT_SLOT)
        val p = profile("US", listOf(audience("US", "America/New_York")), listOf(plan(Format.TT_VIDEO, DayOfWeek.THURSDAY)))
        val occ = onDate(planner.plan(p, s, at("2026-12-14T00:00", "UTC")), "2026-12-17").single()
        assertEquals(at("2026-12-18T09:15", "Asia/Colombo"), occ.publishAt) // 22:45 NY, inside 21:00–24:00
        assertEquals(DayOfWeek.THURSDAY, occ.anchorDate.dayOfWeek)
        assertNull(occ.notifyAt)

        val before = settings(quiet = MinuteRange(21 * 60, 9 * 60 + 15))
        val o2 = onDate(planner.plan(p, before, at("2026-12-14T00:00", "UTC")), "2026-12-17").single()
        assertEquals(at("2026-12-18T07:30", "Asia/Colombo"), o2.publishAt) // 21:00 NY app-selected start
        assertEquals(at("2026-12-17T20:45", "Asia/Colombo"), o2.notifyAt)
    }

    @Test fun crossMidnightWindowEndsExclusiveAndExactHourMatchesMinute() {
        val rec = PresetRecord("x", listOf("X"), setOf(Format.X_TEXT), "global", emptyList(),
            listOf(Slot(DayOfWeek.MONDAY, 22 * 60, 60), Slot(DayOfWeek.TUESDAY, 9 * 60)),
            ClockBasis(ClockBasis.Type.AUDIENCE, label = "local"), Tier.YOUR_ANALYTICS, 0, "", "T", "T", "", 2026, null)
        val a = AudienceSource("GB", ZoneId.of("Europe/London"), 1.0, listOf(rec))
        assertNotNull(planner.covers(a, at("2026-12-14T23:45", "Europe/London")))
        assertNotNull(planner.covers(a, at("2026-12-15T00:45", "Europe/London")))
        assertNull(planner.covers(a, at("2026-12-15T01:00", "Europe/London")))
        assertNotNull(planner.covers(a, at("2026-12-15T09:00", "Europe/London")))
        assertNull(planner.covers(a, at("2026-12-15T09:15", "Europe/London")))
        // 24:00 is the following day's 00:00 and is excluded.
        val tt = presets.records.single { it.id == "uk-tt" }
        val gb = AudienceSource("GB", ZoneId.of("Europe/London"), 1.0, listOf(tt))
        assertNotNull(planner.covers(gb, at("2026-12-17T23:45", "Europe/London")))
        assertNull(planner.covers(gb, at("2026-12-18T00:00", "Europe/London")))
        assertEquals(at("2026-12-18T00:00", "Europe/London"), planner.toInstant(LocalDate.of(2026, 12, 17), 1440, ZoneId.of("Europe/London")))
    }

    @Test fun ukSeasonalAbbreviation() {
        val london = ZoneId.of("Europe/London")
        assertEquals("GMT", Fmt.abbreviation(at("2026-12-17T15:00", "Europe/London"), london))
        assertEquals("BST", Fmt.abbreviation(at("2026-07-02T15:00", "Europe/London"), london))
        val p = profile("GB", listOf(audience("GB", "Europe/London")), listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY)))
        val occ = onDate(planner.plan(p, settings(home = "Europe/London"), at("2026-06-29T00:00", "UTC")), "2026-07-02").single()
        assertEquals("18:00", Fmt.time(occ.publishAt, london)) // midpoint of 15:00–21:00 London wall time in BST
    }

    @Test fun sriLankaTrialIsOptInAndKeepsFormatSpecificRules() {
        val base = profile("LK", listOf(audience("LK", "Asia/Colombo")), listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY)))
        val noTrial = onDate(planner.plan(base, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-17").single()
        assertEquals(Tier.GLOBAL_BENCHMARK, noTrial.tier) // Thu 09:00 global row, no invented local peak
        assertEquals(at("2026-12-17T09:00", "Asia/Colombo"), noTrial.publishAt)
        val withTrial = base.copy(optIns = setOf("lk_trial"))
        assertTrue(presets.applicable("LK", Format.FB_TEXT, withTrial.optIns).none { it.id == "lk-trial-2023" })
        assertTrue(presets.applicable("LK", Format.YT_SHORT, withTrial.optIns).none { it.id == "lk-trial-2023" })
        assertTrue(presets.applicable("LK", Format.LI_TEXT, withTrial.optIns).none { it.id == "lk-trial-2023" })
        assertEquals("lk-trial-2023", presets.applicable("LK", Format.TT_VIDEO, withTrial.optIns).first().id)
    }

    @Test fun recommendedDaysFollowResearch() {
        val lk = profile("LK", listOf(audience("LK", "Asia/Colombo")),
            listOf(FormatPlan("a", Format.FB_PHOTO, ScheduleMode.RECOMMENDED, perWeek = 3)), optIns = setOf("lk_trial"))
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), planner.recommendedDays(lk, lk.plans[0]))
        val uk = profile("GB", listOf(audience("GB", "Europe/London")), listOf(FormatPlan("a", Format.FB_PHOTO, ScheduleMode.RECOMMENDED, perWeek = 3)))
        assertEquals(listOf(DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY), planner.recommendedDays(uk, uk.plans[0]))
        val yt = profile("GB", listOf(audience("GB", "Europe/London")), listOf(FormatPlan("a", Format.YT_LONG, ScheduleMode.RECOMMENDED, perWeek = 2)))
        assertEquals(listOf(DayOfWeek.FRIDAY, DayOfWeek.SUNDAY), planner.recommendedDays(yt, yt.plans[0]))
    }

    @Test fun facebookRegionalAndFormatTablesOfferLabelledAlternative() {
        val p = profile("US", listOf(audience("US", "America/New_York")), listOf(plan(Format.FB_PHOTO, DayOfWeek.SATURDAY)))
        val occ = onDate(planner.plan(p, settings(home = "America/New_York"), at("2026-12-14T00:00", "UTC")), "2026-12-19").single()
        assertEquals(Tier.REGIONAL_STUDY, occ.tier)
        assertEquals(at("2026-12-19T18:30", "America/New_York"), occ.publishAt)
        assertTrue(occ.alternatives.any { it.label.startsWith("Global benchmark") && it.instant == at("2026-12-19T21:30", "America/New_York") })
    }

    @Test fun indiaTikTokOffByDefaultButOverridable() {
        val p = profile("IN", listOf(audience("IN", "Asia/Kolkata"), audience("AE", "Asia/Dubai")), listOf(plan(Format.TT_VIDEO, DayOfWeek.SUNDAY)))
        val w = ArrayList<String>()
        assertEquals(listOf("AE"), planner.sources(p, Format.TT_VIDEO, null, w).map { it.country })
        assertTrue(w.single().contains("2025-08-23"))
        val o = p.copy(availabilityOverrides = setOf("IN:TIKTOK"))
        assertEquals(listOf("IN", "AE"), planner.sources(o, Format.TT_VIDEO).map { it.country })
        assertEquals(listOf("IN", "AE"), planner.sources(p, Format.IG_REEL).map { it.country })
    }

    @Test fun timeZoneBenchmarkForSaudiNotUae() {
        assertEquals("ast-ig", presets.applicable("SA", Format.IG_PHOTO, emptySet()).first().id)
        assertEquals(Tier.TIMEZONE_STUDY, presets.applicable("QA", Format.IG_PHOTO, emptySet()).first().tier)
        assertTrue(presets.applicable("AE", Format.IG_PHOTO, emptySet()).none { it.id == "ast-ig" })
        assertEquals("MEA", presets.regionOf("AE"))
        assertTrue(presets.regionIsExplicit("SG") && presets.regionOf("BR") == "LATAM" && presets.regionOf("JP") == "APAC")
    }

    @Test fun storiesUseLabelledFeedEstimate() {
        val p = profile("GB", listOf(audience("GB", "Europe/London")), listOf(plan(Format.IG_STORY, DayOfWeek.MONDAY)))
        val occ = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-21").single()
        assertTrue(occ.limitations.any { it.contains("Feed-based estimate") })
        val manual = p.copy(plans = listOf(p.plans[0].copy(storyTiming = StoryTiming.MANUAL)))
        val w = ArrayList<String>()
        planner.planFormat(manual, manual.plans[0], settings(), at("2026-12-14T00:00", "UTC"), 30, w)
        assertTrue(w.any { it.contains("set your own time") })
    }

    @Test fun yourAnalyticsComeFirstAsOneAccountInput() {
        val p = profile("LK", listOf(audience("LK", "Asia/Colombo"), audience("GB", "Europe/London")), listOf(plan(Format.YT_LONG, DayOfWeek.SUNDAY)))
            .copy(analytics = listOf(PersonalAnalytics(Platform.YOUTUBE, emptySet(), listOf(Slot(DayOfWeek.SUNDAY, 19 * 60, 21 * 60)), "Asia/Colombo")))
        val occ = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-20").single()
        assertEquals(Tier.YOUR_ANALYTICS, occ.tier)
        assertEquals(at("2026-12-20T20:00", "Asia/Colombo"), occ.publishAt)
        assertEquals(listOf("ACCOUNT"), occ.matched)
    }

    @Test fun weightsSplitAndCap() {
        val eq = Weights.countryWeights(listOf(audience("LK", "Asia/Colombo"), audience("GB", "Europe/London")))
        assertEquals(0.5, eq["LK"]!!, 1e-9)
        val pc = Weights.countryWeights(listOf(audience("LK", "Asia/Colombo", percent = 60.0), audience("GB", "Europe/London"), audience("AU", "Australia/Sydney")))
        assertEquals(0.6, pc["LK"]!!, 1e-9); assertEquals(0.2, pc["GB"]!!, 1e-9)
        val zones = Weights.zoneWeights(listOf(audience("US", "America/New_York", "America/Los_Angeles"), audience("GB", "Europe/London")))
        assertEquals(0.25, zones.single { it.zoneId == "America/Los_Angeles" }.weight, 1e-9)
        val shares = Weights.zoneWeights(listOf(AudienceCountry("US", listOf(AudienceZone("America/New_York", 80.0), AudienceZone("America/Los_Angeles")))))
        assertEquals(0.8, shares[0].weight, 1e-9); assertEquals(0.2, shares[1].weight, 1e-9)
        // Two zones of one country covering the same instant never exceed the country's weight.
        val p = profile("US", listOf(audience("US", "America/New_York", "America/Chicago")), listOf(plan(Format.X_TEXT, DayOfWeek.WEDNESDAY)))
        val occ = onDate(planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")), "2026-12-16").single()
        assertTrue(occ.coverage <= 1.0 + 1e-9)
    }

    @Test fun presetsFileIsVersionedAndComplete() {
        assertEquals(1, presets.version)
        assertEquals(LocalDate.of(2026, 12, 11), presets.reviewDate)
        presets.records.forEach {
            assertTrue(it.id, it.sourceUrl.startsWith("https://"))
            assertTrue(it.id, it.sourceYear in 2021..2026)
            assertEquals(it.id, LocalDate.of(2026, 12, 11), it.reviewDate)
            assertTrue(it.id, it.slots.isNotEmpty() && it.formats.isNotEmpty() && it.clock.label.isNotBlank())
        }
        val uk = presets.records.single { it.id == "uk-fb" }
        assertTrue(uk.clock.label.contains("GMT") && uk.clock.label.contains("BST"))
        assertEquals("+10:00", presets.records.single { it.id == "au-fb" }.clock.offset)
        assertEquals("-05:00", presets.records.single { it.id == "ca-tt" }.clock.offset)
        val tt = presets.records.single { it.id == "daily-tt" }
        assertEquals(DayOfWeek.SUNDAY, tt.highlight!!.day)
    }

    @Test fun serialisationRoundTrips() {
        val p = profile("LK", listOf(audience("LK", "Asia/Colombo", percent = 70.0), audience("US", "America/New_York", "America/Los_Angeles")),
            listOf(plan(Format.YT_LONG, DayOfWeek.SUNDAY, prep = setOf(15, 60)).copy(uploadLeadMinutes = 120, postingHours = MinuteRange(360, 1380))),
            optIns = setOf("lk_trial"))
        assertEquals(listOf(p), Profile.listFromJson(Profile.listToJson(listOf(p))))
        val s = settings(quiet = MinuteRange(1320, 420)).copy(followPhone = true, preciseMode = true)
        assertEquals(s, AppSettings.fromJson(s.toJson()))
        val occ = planner.plan(p, settings(), at("2026-12-14T00:00", "UTC")).occurrences.first()
        assertEquals(occ, Occurrence.fromJson(occ.toJson()))
    }
}
