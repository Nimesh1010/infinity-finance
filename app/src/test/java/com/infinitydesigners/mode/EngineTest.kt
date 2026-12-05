package com.infinitydesigners.mode

import com.infinitydesigners.mode.data.CheckInEntity
import com.infinitydesigners.mode.data.HabitEntity
import com.infinitydesigners.mode.data.Settings
import com.infinitydesigners.mode.data.TaskEntity
import com.infinitydesigners.mode.engine.*
import com.infinitydesigners.mode.notify.Reminders
import org.junit.Assert.*
import org.junit.Test

class EngineTest {

    private fun answers(vararg pairs: Pair<String, String>) = Answers(pairs.associate { it.first to listOf(it.second) })

    private val struggling = answers(
        "mood" to "0", "confidence" to "1", "selftalk" to "1", "followthrough" to "0", "consistency" to "1", "procrastination" to "5",
        "focus" to "0", "clarity" to "1", "overthinking" to "5", "regulation" to "2", "decisions" to "2", "sleep_hours" to "1",
        "sleep_quality" to "1", "screen" to "4", "phone_first" to "0", "exercise" to "0", "energy" to "1", "validation" to "5",
        "social" to "2", "boundaries" to "1", "motivation" to "2", "productivity" to "1", "setbacks" to "1",
    )
    private val thriving = answers(
        "mood" to "4", "confidence" to "5", "selftalk" to "4", "followthrough" to "4", "consistency" to "5", "procrastination" to "1",
        "focus" to "4", "clarity" to "5", "overthinking" to "1", "regulation" to "4", "decisions" to "5", "sleep_hours" to "3",
        "sleep_quality" to "5", "screen" to "0", "phone_first" to "3", "exercise" to "3", "energy" to "5", "validation" to "1",
        "social" to "5", "boundaries" to "5", "motivation" to "5", "productivity" to "5", "setbacks" to "3",
    )

    @Test fun profileScoresAndTags() {
        val p = Assessment.profile(struggling)
        val t = Assessment.profile(thriving)
        for (tr in Trait.entries) assertTrue("$tr", (p.scores[tr] ?: 0) <= (t.scores[tr] ?: 0))
        assertTrue("poor_sleep" in p.tags)
        assertTrue("high_screen" in p.tags)
        assertTrue("overthinker" in p.tags)
        assertEquals(ModeType.RECOVERY, p.suggestedModes.first())
        assertTrue(p.summary.isNotBlank())
        assertTrue(t.strengths.isNotEmpty())
    }

    @Test fun conditionalQuestionsAppear() {
        val base = Assessment.visible(Answers(emptyMap())).map { it.id }
        assertFalse("procrastination_why" in base)
        val withProc = Assessment.visible(answers("procrastination" to "5")).map { it.id }
        assertTrue("procrastination_why" in withProc)
        val smoker = Assessment.visible(Answers(mapOf("unwanted" to listOf("0")))).map { it.id }
        assertTrue("smoking_amount" in smoker)
    }

    @Test fun answersRoundTrip() {
        val a = Answers(mapOf("mood" to listOf("3"), "unwanted" to listOf("0", "5"), "weakness" to listOf("Too much \"scrolling\"")))
        val b = Answers.fromJson(a.toJson())
        assertEquals(a.map, b.map)
    }

    private fun input(profile: Profile, mix: ModeMix, stage: Stage = Stage.TRANSFORMATION, intensity: Int = 2, day: Long = 20000, adapt: Adaptation = Adaptation.STEADY, available: Int = 60) = GenInput(
        scores = profile.scores, tags = profile.tags, priorities = profile.priorities, mix = mix, intensity = intensity, stage = stage,
        availableMinutes = available, wake = 6 * 60 + 30, sleep = 22 * 60 + 30, workStart = 9 * 60, workEnd = 17 * 60, isWorkDay = true,
        epochDay = day, adaptation = adapt,
    )

    @Test fun routineCoversDayAndRespectsBudget() {
        val p = Assessment.profile(struggling)
        val i = input(p, ModeMix.single(ModeType.MONK))
        val plan = RoutineGenerator.generate(i)
        assertTrue(plan.size >= 4)
        assertTrue(plan.map { it.slot }.toSet().containsAll(Slot.entries))
        assertEquals(plan.size, plan.map { it.template.id }.toSet().size)
        assertTrue(plan.all { it.template.level <= RoutineGenerator.maxLevel(i) })
        // Generous budget (the guaranteed one-per-slot picks may exceed it slightly).
        assertTrue(plan.sumOf { it.minutes } <= RoutineGenerator.budget(i) + 60)
    }

    @Test fun samemodeDifferentPeopleGetDifferentRoutines() {
        val a = RoutineGenerator.generate(input(Assessment.profile(struggling), ModeMix.single(ModeType.FLOW))).map { it.template.id }.toSet()
        val b = RoutineGenerator.generate(input(Assessment.profile(thriving), ModeMix.single(ModeType.FLOW))).map { it.template.id }.toSet()
        assertNotEquals(a, b)
    }

    @Test fun foundationOnlyUsesLevelOne() {
        val plan = RoutineGenerator.generate(input(Assessment.profile(thriving), ModeMix.single(ModeType.BEAST), stage = Stage.FOUNDATION, intensity = 3))
        assertTrue(plan.all { it.template.level == 1 })
    }

    @Test fun recoveryAdaptationIsLighterAndRestorative() {
        val p = Assessment.profile(thriving)
        val normal = input(p, ModeMix.single(ModeType.BEAST), intensity = 3)
        val ctx = RecContext(
            signals = listOf(Signal(19998, 1, 1, 1, 5, 2, 2), Signal(19999, 1, 1, 2, 5, 2, 1), Signal(20000, 1, 2, 1, 4, 2, 2)),
            completion = emptyList(), emotions = emptyList(), today = 20000, currentMix = normal.mix, stage = Stage.TRANSFORMATION,
            adaptiveEnabled = true, supportEnabled = true, weeklyReviewDue = false,
        )
        val insight = LocalRecommendationEngine.analyse(ctx)
        assertEquals(AdaptKind.RECOVER, insight.adaptation.kind)
        assertTrue(insight.showSupport)
        assertTrue(insight.recommendations.any { it.action == RecAction.SWITCH_RECOVERY })
        val light = RoutineGenerator.generate(normal.copy(adaptation = insight.adaptation))
        val full = RoutineGenerator.generate(normal)
        assertTrue(light.sumOf { it.minutes } <= full.sumOf { it.minutes })
        assertTrue(light.none { it.template.category == Category.CHALLENGE })
        assertTrue(light.all { it.template.level == 1 })
    }

    @Test fun progressWhenThriving() {
        val ctx = RecContext(
            signals = (19994L..20000L).map { Signal(it, 4, 4, 4, 2, 4, 4) },
            completion = (19993L..19999L).map { com.infinitydesigners.mode.engine.DayCompletion(it, 5, 5) }, emotions = emptyList(), today = 20000,
            currentMix = ModeMix.single(ModeType.FLOW), stage = Stage.TRANSFORMATION, adaptiveEnabled = true, supportEnabled = true, weeklyReviewDue = false,
        )
        assertEquals(AdaptKind.PROGRESS, LocalRecommendationEngine.adaptation(ctx).kind)
        assertFalse(LocalRecommendationEngine.distress(ctx))
        assertEquals(AdaptKind.STEADY, LocalRecommendationEngine.adaptation(ctx.copy(adaptiveEnabled = false)).kind)
    }

    @Test fun stagesProgress() {
        assertEquals(Stage.FOUNDATION, Program.stageFor(0, 30))
        assertEquals(Stage.TRANSFORMATION, Program.stageFor(10, 30))
        assertEquals(Stage.MAINTENANCE, Program.stageFor(25, 30))
        assertEquals(Stage.FOUNDATION, Program.stageFor(1, 7))
        assertEquals(Stage.MAINTENANCE, Program.stageFor(6, 7))
        assertEquals(Stage.MAINTENANCE, Program.stageFor(200, 90))
    }

    @Test fun hybridMixCodec() {
        val m = ModeMix(mapOf(ModeType.STOIC to 1.5f, ModeType.FLOW to 1f))
        val d = ModeMix.decode(m.encode())
        assertEquals(m.weights, d.weights)
        assertTrue(d.isHybrid)
        assertEquals(ModeType.STOIC, d.primary)
        assertEquals(1f, d.traitWeights().values.sum(), 0.001f)
    }

    @Test fun emotionCodecAndLookup() {
        val m = mapOf("Worried" to 7, "Tense" to 3)
        assertEquals(m, Emotions.decode(Emotions.encode(m)))
        assertEquals("Anxiety", Emotions.primaryOf("Worried")?.name)
        val names = Emotions.wheel.flatMap { p -> listOf(p.name) + p.secondary.flatMap { s -> listOf(s.name) + s.children.map { it.name } } }
        assertEquals("Emotion names must be unique", names.size, names.toSet().size)
    }

    @Test fun guidedScriptsMatchDuration() {
        for (m in Guided.durations) {
            val total = Guided.mindfulness(m).steps.sumOf { it.seconds }
            assertTrue("mindful $m", total in (m * 60 - 15)..(m * 60 + 15))
            assertTrue("pmr $m", Guided.pmr(m).steps.sumOf { it.seconds } in (m * 60 - 30)..(m * 60 + 60))
            assertTrue("sleep $m", Guided.sleepPrep(m).steps.isNotEmpty())
        }
    }

    @Test fun remindersRespectSettingsAndState() {
        val s = Settings(mapOf(Settings.K.N_STYLE to "BALANCED"))
        val tasks = listOf(
            TaskEntity(1, 20000, "MORNING", 400, "x", "Water", "", "", "", 2, "PHYSICAL", "HABIT", ""),
            TaskEntity(2, 20000, "AFTERNOON", 800, "focus_25", "Focus", "", "", "", 25, "FOCUS", "FOCUS", "focus:25"),
            TaskEntity(3, 20000, "EVENING", 1100, "y", "Done", "", "", "", 5, "CLARITY", "REFLECTION", "", status = "DONE"),
        )
        val habit = HabitEntity(7, "Read", "BUILD", 1, 5, "times", reminderMinutes = 1200, trait = "FOCUS", createdAt = 0, createdEpochDay = 19990)
        val due = Reminders.plan(s, 20000, tasks, listOf(habit), emptyList(), emptyList(), reviewDoneRecently = false)
        val keys = due.map { it.key }
        assertTrue("checkin_m" in keys && "checkin_e" in keys)
        assertTrue("routine_MORNING" in keys && "routine_AFTERNOON" in keys)
        assertFalse("routine_EVENING" in keys) // all done
        assertTrue("focus_2" in keys && "habit_7" in keys && "sleep" in keys)
        assertTrue(keys.none { it.startsWith("break_") }) // breaks only in FULL

        val checked = listOf(CheckInEntity(1, 20000, 0, "MORNING", 3, 3, 3, 3, 3, 3))
        assertFalse("checkin_m" in Reminders.plan(s, 20000, tasks, emptyList(), emptyList(), checked, false).map { it.key })

        val essential = Settings(mapOf(Settings.K.N_STYLE to "ESSENTIAL"))
        assertTrue(Reminders.plan(essential, 20000, tasks, listOf(habit), emptyList(), emptyList(), false).all { it.type in setOf("checkin", "sleep", "weekly") })

        val off = Settings(mapOf(Settings.K.N_ENABLED to "0"))
        assertTrue(Reminders.plan(off, 20000, tasks, listOf(habit), emptyList(), emptyList(), false).isEmpty())
    }

    @Test fun quietHoursWrapMidnight() {
        assertTrue(Settings.inQuiet(23 * 60, 22 * 60 + 45, 6 * 60 + 30))
        assertTrue(Settings.inQuiet(3 * 60, 22 * 60 + 45, 6 * 60 + 30))
        assertFalse(Settings.inQuiet(12 * 60, 22 * 60 + 45, 6 * 60 + 30))
        assertEquals("6:30 AM", Settings.fmtTime(390))
        assertEquals("12:00 PM", Settings.fmtTime(720))
    }

    @Test fun allTaskTemplatesAreComplete() {
        val ids = TaskLibrary.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (t in TaskLibrary.all) {
            assertTrue(t.id, t.what.isNotBlank() && t.why.isNotBlank() && t.how.isNotBlank() && t.minutes > 0 && t.slots.isNotEmpty())
            if (t.tool.startsWith("thought:")) assertNotNull(t.id, Thinking.byId(t.tool.removePrefix("thought:")))
            if (t.tool.startsWith("breathing:")) assertTrue(t.id, Breathing.patterns.any { it.id == t.tool.removePrefix("breathing:") })
        }
    }
}
