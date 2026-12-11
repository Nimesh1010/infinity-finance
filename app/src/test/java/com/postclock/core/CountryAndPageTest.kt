package com.postclock.core

import com.postclock.core.TestSupport.at
import com.postclock.core.TestSupport.audience
import com.postclock.core.TestSupport.catalog
import com.postclock.core.TestSupport.onDate
import com.postclock.core.TestSupport.plan
import com.postclock.core.TestSupport.planner
import com.postclock.core.TestSupport.presets
import com.postclock.core.TestSupport.profile
import com.postclock.core.TestSupport.settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId

class CountryAndPageTest {

    @Test fun catalogueHas249UniqueCodes() {
        assertEquals(249, catalog.all.size)
        assertEquals(249, catalog.all.map { it.iso2 }.toSet().size)
        assertEquals(249, catalog.alphabetical.map { it.iso2 }.toSet().size)
        listOf("US", "LK", "GB", "FJ").forEach { assertTrue(it, catalog.get(it) != null) }
        assertEquals(listOf("US", "LK", "GB", "CA", "AU", "IN"), catalog.popular.map { it.iso2 })
    }

    @Test fun searchAliasesCodesAndPunctuation() {
        for (q in listOf("US", "us", "U.S.", "USA", "U.S.A.", "America", "United States", "  united   states ", "usa ")) {
            assertEquals(q, "US", catalog.search(q).first().iso2)
        }
        assertEquals("GB", catalog.search("UK").first().iso2)
        assertEquals("AE", catalog.search("UAE").first().iso2)
        assertEquals("LK", catalog.search("lka").first().iso2)
        assertEquals("CI", catalog.search("cote d'ivoire").first().iso2)
        assertEquals("AX", catalog.search("aland").first().iso2)
        assertEquals("TR", catalog.search("Turkey").first().iso2)
        assertEquals(249, catalog.search("").size)
    }

    @Test fun pageCountryNeverAddsWindowsAndOnlyTargetsAppear() {
        // Page in Sri Lanka, only the United States targeted, phone in Colombo.
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(FormatPlan("tt", Format.TT_VIDEO, ScheduleMode.RECOMMENDED, perWeek = 1))).copy(pageCountry = "LK")
        val now = at("2026-12-12T10:00", "Asia/Colombo")
        val occ = onDate(planner.plan(p, settings(), now), "2026-12-13").single()
        assertEquals(at("2026-12-13T21:00", "America/New_York"), occ.publishAt)
        assertEquals("07:30", Fmt.time(occ.publishAt, ZoneId.of("Asia/Colombo")))
        assertEquals("Mon 14 Dec", Fmt.date(occ.publishAt, ZoneId.of("Asia/Colombo")))
        assertEquals("Sun 13 Dec", Fmt.date(occ.publishAt, ZoneId.of("America/New_York")))
        assertEquals(listOf("US"), occ.markets)
        assertEquals("Time to upload your TikTok video for the United States", occ.format.reminderText(emptySet(), occ.markets))
        val alarms = Reminders.desiredAlarms(listOf(occ), listOf(p), settings(), now)
        assertEquals(1, alarms.size)
        assertEquals(at("2026-12-14T07:30", "Asia/Colombo"), alarms.single().at)

        // Changing only the page country keeps the instant.
        val ca = onDate(planner.plan(p.copy(pageCountry = "CA"), settings(), now), "2026-12-13").single()
        assertEquals(occ.publishAt, ca.publishAt)
        // Changing only the phone zone changes the display, not the instant.
        val tokyo = onDate(planner.plan(p, settings(home = "Asia/Tokyo"), now), "2026-12-13").single()
        assertEquals(occ.publishAt, tokyo.publishAt)
        assertEquals("11:00", Fmt.time(tokyo.publishAt, ZoneId.of("Asia/Tokyo")))
        assertEquals(DayOfWeek.MONDAY, tokyo.publishAt.atZone(ZoneId.of("Asia/Tokyo")).dayOfWeek)
        // Changing the target produces new recommendations.
        val gb = planner.plan(p.copy(audiences = listOf(audience("GB", "Europe/London")), primaryCode = "GB"), settings(), now).occurrences
        assertTrue(gb.none { it.publishAt == occ.publishAt })
        assertTrue(gb.all { it.markets == listOf("GB") })
        // The page country never appears unless targeted.
        assertTrue(planner.plan(p, settings(), now).occurrences.none { "LK" in it.markets || "LK" in it.matched })
    }

    @Test fun twelveHourDisplayFollowsPhonePreference() {
        val t = at("2026-12-14T07:30", "Asia/Colombo")
        try {
            Fmt.h24 = false
            assertEquals("7:30 am · Mon 14 Dec", Fmt.timeDate(t, ZoneId.of("Asia/Colombo")))
            assertEquals("9:00 pm · Sun 13 Dec", Fmt.timeDate(t, ZoneId.of("America/New_York")))
        } finally { Fmt.h24 = true }
    }

    @Test fun fijiUsesLabelledRegionalOrGlobalFallback() {
        assertEquals("APAC", presets.regionOf("FJ", "Pacific/Fiji"))
        assertTrue(presets.regionLabel("FJ", "Pacific/Fiji")!!.contains("matched"))
        val p = profile("FJ", listOf(audience("FJ", "Pacific/Fiji")), listOf(plan(Format.FB_PHOTO, DayOfWeek.SATURDAY, DayOfWeek.THURSDAY)))
        val r = planner.plan(p, settings(), at("2026-12-14T00:00", "UTC"))
        val sat = onDate(r, "2026-12-19").single()
        assertEquals(Tier.REGIONAL_STUDY, sat.tier)
        assertTrue(sat.reason, sat.reason.contains("Asia-Pacific, matched region"))
        val thu = onDate(r, "2026-12-17").single()
        assertEquals(Tier.GLOBAL_BENCHMARK, thu.tier)
        assertTrue(thu.reason.contains("applied in Fiji time"))
    }

    @Test fun legacyProfileKeepsAudiencesAndAsksToConfirmPageCountry() {
        val legacy = """{"id":"old","name":"Business Quotes","audiences":[{"code":"LK","zones":[{"zone":"Asia/Colombo"}]},{"code":"GB","zones":[{"zone":"Europe/London"}]}],"primary":"LK","plans":[{"id":"p","format":"FB_PHOTO","mode":"RECOMMENDED","marketMode":"COMBINED"}]}"""
        val p = Profile.fromJson(Json.parseObject(legacy))
        assertEquals(listOf("LK", "GB"), p.audiences.map { it.code })
        assertFalse(p.pageCountryConfirmed)
        assertEquals("", p.pageCountry)
        assertEquals(MarketMode.COMBINED, p.plans[0].marketMode)
        val fresh = Profile.fromJson(Json.parseObject(Profile.listToJson(listOf(p.copy(pageCountry = "LK", pageCountryConfirmed = true))).removePrefix("[").removeSuffix("]")))
        assertTrue(fresh.pageCountryConfirmed)
    }

    @Test fun removedCountryCancelsItsAlertsAndSeparatePostsKeepOwnStatus() {
        val reg = MemoryRegistry(); val gw = FakeGateway()
        val now = at("2026-12-14T00:00", "UTC")
        val p = profile("LK", listOf(audience("LK", "Asia/Colombo"), audience("AU", "Australia/Sydney")),
            listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY)), optIns = setOf("lk_trial"))
        var stored = Reminders.merge(emptyList(), planner.plan(p, settings(), now).occurrences, setOf(p.id), now)
        Reminders.reconcile(Reminders.desiredAlarms(stored, listOf(p), settings(), now), reg, gw, false)
        assertEquals(2, gw.active.size)
        val lk = stored.first { it.marketKey == "LK" }
        stored = stored.map { if (it.id == lk.id) Reminders.markPosted(it, now) else it }
        assertEquals(OccStatus.PENDING, stored.first { it.marketKey == "AU" }.status)
        Reminders.reconcile(Reminders.desiredAlarms(stored, listOf(p), settings(), now), reg, gw, false)
        assertTrue(gw.active.keys.none { it.startsWith(lk.id) })

        val withoutAu = p.copy(audiences = listOf(audience("LK", "Asia/Colombo")))
        stored = Reminders.merge(stored, planner.plan(withoutAu, settings(), now).occurrences, setOf(p.id), now)
        Reminders.reconcile(Reminders.desiredAlarms(stored, listOf(withoutAu), settings(), now), reg, gw, false)
        assertTrue(gw.active.values.none { it.occurrenceId.endsWith("|AU") })
        assertEquals(OccStatus.POSTED, stored.single { it.id == lk.id }.status)
    }

    @Test fun nightAlertAndPerOpportunitySwitch() {
        val s = settings(quiet = MinuteRange(22 * 60, 7 * 60))
        val p = profile("US", listOf(audience("US", "America/New_York")),
            listOf(FormatPlan("s", Format.YT_SHORT, ScheduleMode.RECOMMENDED, perWeek = 1)))
        val now = at("2026-12-14T00:00", "UTC")
        val occ = onDate(planner.plan(p, s, now), "2026-12-18").single()
        val night = occ.copy(allowNight = true)
        assertEquals(occ.publishAt, Reminders.desiredAlarms(listOf(night), listOf(p), s, now).single().at)
        assertTrue(Reminders.desiredAlarms(listOf(occ.copy(reminderOn = false)), listOf(p), s, now).isEmpty())
        val n = onDate(planner.plan(p, s.copy(quietPolicy = QuietPolicy.NIGHT_ALERT), now), "2026-12-18").single()
        assertEquals(null, n.notifyAt)
        assertEquals(n.publishAt, Reminders.desiredAlarms(listOf(n), listOf(p), s.copy(quietPolicy = QuietPolicy.NIGHT_ALERT), now).single().at)
    }
}
