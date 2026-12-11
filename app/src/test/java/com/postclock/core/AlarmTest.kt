package com.postclock.core

import com.postclock.core.TestSupport.at
import com.postclock.core.TestSupport.audience
import com.postclock.core.TestSupport.plan
import com.postclock.core.TestSupport.planner
import com.postclock.core.TestSupport.profile
import com.postclock.core.TestSupport.settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant

class AlarmTest {
    private val now = at("2026-12-14T09:00", "Asia/Colombo")
    private val p = profile("LK", listOf(audience("LK", "Asia/Colombo"), audience("GB", "Europe/London")),
        listOf(plan(Format.FB_PHOTO, DayOfWeek.THURSDAY, prep = setOf(15, 60))), optIns = setOf("lk_trial"))

    private fun planned(prof: Profile = p, t: Instant = now) = planner.plan(prof, settings(), t).occurrences

    @Test fun rebootRebuildsExactlyOnce() {
        val occ = planned()
        val reg = MemoryRegistry(); val gw = FakeGateway()
        val desired = Reminders.desiredAlarms(occ, listOf(p), settings(), now)
        assertTrue(desired.isNotEmpty())
        Reminders.reconcile(desired, reg, gw, fullRebuild = false)
        assertEquals(desired.map { it.key }.toSet(), gw.active.keys)

        gw.reboot() // OS drops alarms; the registry survives on disk
        val n = Reminders.reconcile(Reminders.desiredAlarms(occ, listOf(p), settings(), now), reg, gw, fullRebuild = true)
        assertEquals(desired.size, n)
        assertEquals(desired.map { it.key }.toSet(), gw.active.keys)

        // App launch / worker run with nothing changed schedules nothing new.
        val calls = gw.scheduleCalls
        assertEquals(0, Reminders.reconcile(Reminders.desiredAlarms(occ, listOf(p), settings(), now), reg, gw, false))
        assertEquals(calls, gw.scheduleCalls)
    }

    @Test fun deniedNotificationAccessKeepsSchedule() {
        val occ = planned().first()
        val desired = Reminders.desiredAlarms(listOf(occ), listOf(p), settings(), now)
        assertTrue("schedule retained even when notifications are denied", desired.isNotEmpty())
        val spec = desired.single { it.kind == AlarmKind.PUBLISH }
        assertEquals(Reminders.FireDecision.BLOCKED, Reminders.onFire(occ, spec, notificationsAllowed = false))
        val after = Reminders.recordFired(occ, spec, blocked = true)
        assertEquals(OccStatus.PENDING, after.status)
        assertTrue(after.notificationBlocked)
    }

    @Test fun exactAlarmsUnavailableFallsBackToInexact() {
        assertEquals(AlarmMode.INEXACT, Reminders.alarmMode(preciseRequested = true, canScheduleExact = false))
        assertTrue(Reminders.mayBeDelayed(true, false))
        assertEquals(AlarmMode.EXACT, Reminders.alarmMode(true, true))
        assertEquals(AlarmMode.INEXACT, Reminders.alarmMode(false, true))
    }

    @Test fun snoozeThenMarkPostedCancelsEverything() {
        val occ = planned().first()
        val reg = MemoryRegistry(); val gw = FakeGateway()
        Reminders.reconcile(Reminders.desiredAlarms(listOf(occ), listOf(p), settings(), now), reg, gw, false)
        assertEquals(3, gw.active.size) // prep 60, prep 15, publish

        val prepFire = occ.publishAt.minus(Duration.ofMinutes(60))
        val snoozed = Reminders.snooze(occ, prepFire)
        Reminders.reconcile(Reminders.desiredAlarms(listOf(snoozed), listOf(p), settings(), prepFire), reg, gw, false)
        assertTrue(gw.active.keys.any { it.endsWith("#SNOOZE") })
        assertTrue("publish alert survives snoozing the prep alert", gw.active.keys.any { it.endsWith("#PUBLISH") })

        val posted = Reminders.markPosted(snoozed, prepFire.plusSeconds(60))
        Reminders.reconcile(Reminders.desiredAlarms(listOf(posted), listOf(p), settings(), prepFire), reg, gw, false)
        assertTrue(gw.active.isEmpty())
        val lateSnooze = AlarmSpec("${occ.id}#SNOOZE", occ.id, AlarmKind.SNOOZE, snoozed.snoozeUntil!!, occ.version)
        assertEquals(Reminders.FireDecision.IGNORE_DONE, Reminders.onFire(posted, lateSnooze, true))
    }

    @Test fun noDuplicateAlarmAfterEditsOrRestart() {
        val reg = MemoryRegistry(); val gw = FakeGateway()
        var stored = Reminders.merge(emptyList(), planned(), setOf(p.id), now)
        Reminders.reconcile(Reminders.desiredAlarms(stored, listOf(p), settings(), now), reg, gw, false)
        val before = stored.first()
        val oldPublish = gw.active.getValue("${before.id}#PUBLISH")

        // Change the selected countries: same occurrence id, new time, version bumps, alarm replaced in place.
        val edited = p.copy(audiences = listOf(audience("GB", "Europe/London")), primaryCode = "GB")
        stored = Reminders.merge(stored, planner.plan(edited, settings(), now).occurrences, setOf(p.id), now)
        Reminders.reconcile(Reminders.desiredAlarms(stored, listOf(edited), settings(), now), reg, gw, false)
        val after = stored.single { it.id == before.id }
        assertEquals(before.version + 1, after.version)
        assertEquals(1, gw.active.keys.count { it == "${before.id}#PUBLISH" })
        assertEquals(Reminders.FireDecision.IGNORE_STALE, Reminders.onFire(after, oldPublish, true))

        // Restart: re-planning the same inputs changes nothing.
        val again = Reminders.merge(stored, planner.plan(edited, settings(), now).occurrences, setOf(p.id), now)
        assertEquals(stored, again)
        assertEquals(0, Reminders.reconcile(Reminders.desiredAlarms(again, listOf(edited), settings(), now), reg, gw, false))
        assertEquals(gw.active.size, gw.active.keys.toSet().size)

        // Manual time edit stands across later regeneration.
        val manual = Reminders.editTime(after, after.publishAt.plusSeconds(3600), after.anchorDate, after.anchorMinute + 60)
        stored = stored.map { if (it.id == manual.id) manual else it }
        val regen = Reminders.merge(stored, planner.plan(edited, settings(), now).occurrences, setOf(p.id), now)
        assertEquals(manual, regen.single { it.id == manual.id })
    }

    @Test fun duplicateBroadcastIsIgnored() {
        val occ = planned().first()
        val spec = Reminders.desiredAlarms(listOf(occ), listOf(p), settings(), now).single { it.kind == AlarmKind.PUBLISH }
        assertEquals(Reminders.FireDecision.NOTIFY, Reminders.onFire(occ, spec, true))
        val fired = Reminders.recordFired(occ, spec, false)
        assertEquals(Reminders.FireDecision.IGNORE_DUPLICATE, Reminders.onFire(fired, spec, true))
    }

    @Test fun postedHistorySurvivesCountryChange() {
        var stored = Reminders.merge(emptyList(), planned(), setOf(p.id), now)
        val first = stored.first()
        stored = stored.map { if (it.id == first.id) Reminders.markPosted(it, now) else it }
        val changed = p.copy(audiences = listOf(audience("LK", "Asia/Colombo")))
        val merged = Reminders.merge(stored, planner.plan(changed, settings(), now).occurrences, setOf(p.id), now)
        assertEquals(OccStatus.POSTED, merged.single { it.id == first.id }.status)
        assertFalse(Reminders.desiredAlarms(merged, listOf(changed), settings(), now).any { it.occurrenceId == first.id })
    }

    @Test fun pausedProfileAndUploadLead() {
        val yt = profile("US", listOf(audience("US", "America/New_York")),
            listOf(plan(Format.YT_LONG, DayOfWeek.SUNDAY, prep = setOf(30)).copy(uploadLeadMinutes = 180)))
        val occ = planner.plan(yt, settings(), now).occurrences.first()
        val alarms = Reminders.desiredAlarms(listOf(occ), listOf(yt), settings(), now)
        assertEquals(occ.publishAt.minus(Duration.ofMinutes(180)), alarms.single { it.kind == AlarmKind.UPLOAD }.at)
        assertTrue(Reminders.desiredAlarms(listOf(occ), listOf(yt.copy(paused = true)), settings(), now).isEmpty())
    }
}
