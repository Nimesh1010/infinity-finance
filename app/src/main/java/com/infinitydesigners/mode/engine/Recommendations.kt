package com.infinitydesigners.mode.engine

enum class AdaptKind { STEADY, EASE, RECOVER, PROGRESS }

data class Adaptation(
    val kind: AdaptKind,
    val loadFactor: Float,
    val maxLevel: Int,
    val restorative: Boolean,
    val headline: String,
    val reason: String,
) {
    companion object {
        val STEADY = Adaptation(AdaptKind.STEADY, 1f, 3, false, "Steady pace", "Your routine is set to your chosen intensity.")
    }
}

/** A check-in reduced to numbers (1..5; stress 5 = high). */
data class Signal(val day: Long, val mood: Int, val energy: Int, val sleep: Int, val stress: Int, val focus: Int, val motivation: Int)

data class DayCompletion(val day: Long, val done: Int, val total: Int) {
    val rate: Float get() = if (total == 0) 0f else done.toFloat() / total
}

/** An intense emotion recorded in the emotion wheel (intensity 1..10). */
data class EmotionSignal(val day: Long, val primary: String, val intensity: Int)

enum class RecAction { NONE, OPEN_BREATHING, OPEN_GROUNDING, OPEN_SLEEP, OPEN_PMR, OPEN_BRAINDUMP, OPEN_EMOTION, SWITCH_RECOVERY, OPEN_SUPPORT, OPEN_FOCUS, OPEN_REVIEW }

data class Recommendation(val title: String, val body: String, val action: RecAction = RecAction.NONE, val actionLabel: String = "")

data class Insight(
    val adaptation: Adaptation,
    val recommendations: List<Recommendation>,
    val showSupport: Boolean,
)

data class RecContext(
    val signals: List<Signal>,
    val completion: List<DayCompletion>,
    val emotions: List<EmotionSignal>,
    val today: Long,
    val currentMix: ModeMix?,
    val stage: Stage?,
    val adaptiveEnabled: Boolean,
    val supportEnabled: Boolean,
    val weeklyReviewDue: Boolean,
)

/**
 * Recommendation engine contract. The app ships with [LocalRecommendationEngine], which runs fully
 * offline. An optional AI-backed engine can implement this interface later and be swapped in
 * through [Recommender.engine] without changing the UI.
 */
interface RecommendationEngine {
    val name: String
    fun analyse(ctx: RecContext): Insight
}

object Recommender {
    @Volatile var engine: RecommendationEngine = LocalRecommendationEngine
}

object LocalRecommendationEngine : RecommendationEngine {
    override val name = "On-device rules"

    private fun avg(xs: List<Int>) = if (xs.isEmpty()) 0.0 else xs.average()

    fun adaptation(ctx: RecContext): Adaptation {
        if (!ctx.adaptiveEnabled) return Adaptation.STEADY
        val recent = ctx.signals.filter { it.day >= ctx.today - 3 }.takeLast(3)
        val week = ctx.completion.filter { it.day in (ctx.today - 7) until ctx.today && it.total > 0 }
        val weekRate = if (week.isEmpty()) -1f else week.sumOf { it.done }.toFloat() / week.sumOf { it.total }.coerceAtLeast(1)
        if (recent.isEmpty()) {
            if (week.size >= 3 && weekRate < 0.35f) return Adaptation(
                AdaptKind.EASE, 0.75f, 2, false, "Lighter routine",
                "You completed ${(weekRate * 100).toInt()}% of tasks this week, so today's routine is shorter. Consistency matters more than volume.",
            )
            return Adaptation.STEADY
        }
        val mood = avg(recent.map { it.mood })
        val energy = avg(recent.map { it.energy })
        val sleepVals = recent.map { it.sleep }.filter { it > 0 }
        val sleep = if (sleepVals.isEmpty()) 3.0 else avg(sleepVals)
        val stress = avg(recent.map { it.stress })

        if (mood <= 2.0 || sleep <= 2.0 || stress >= 4.3 || energy <= 1.7) {
            val why = buildList {
                if (sleep <= 2.0) add("poor sleep")
                if (mood <= 2.0) add("low mood")
                if (stress >= 4.3) add("high stress")
                if (energy <= 1.7) add("very low energy")
            }.joinToString(", ")
            return Adaptation(
                AdaptKind.RECOVER, 0.55f, 1, true, "Recovery day",
                "Your recent check-ins show $why. Today's routine is lighter and focuses on rest. This is part of progress, not a step back.",
            )
        }
        if ((week.size >= 3 && weekRate < 0.4f) || mood <= 2.6 || sleep <= 2.6 || stress >= 3.7) {
            return Adaptation(
                AdaptKind.EASE, 0.8f, 2, false, "Eased routine",
                if (week.size >= 3 && weekRate < 0.4f) "You've completed ${(weekRate * 100).toInt()}% of tasks recently. Fewer, easier tasks will help rebuild momentum."
                else "You've been under some strain lately, so today's routine is a little lighter.",
            )
        }
        if (week.size >= 5 && weekRate >= 0.8f && mood >= 3.4 && energy >= 3.2 && sleep >= 3.0) {
            return Adaptation(
                AdaptKind.PROGRESS, 1.1f, 3, false, "Stepping up",
                "You've completed ${(weekRate * 100).toInt()}% of tasks with good energy and sleep. One more challenging activity has been added.",
            )
        }
        return Adaptation(AdaptKind.STEADY, 1f, 3, false, "Steady pace", "Your recent check-ins look balanced. Keep a sustainable rhythm.")
    }

    fun distress(ctx: RecContext): Boolean {
        val last5 = ctx.signals.takeLast(5)
        val lowMood = last5.count { it.mood <= 1 } >= 3
        val severeStress = last5.size >= 4 && last5.count { it.stress >= 5 && it.mood <= 2 } >= 3
        val heavy = setOf("Sadness", "Fear", "Anxiety", "Shame")
        val intense = ctx.emotions.filter { it.day >= ctx.today - 7 && it.primary in heavy && it.intensity >= 8 }
        return lowMood || severeStress || intense.map { it.day }.distinct().size >= 3
    }

    override fun analyse(ctx: RecContext): Insight {
        val a = adaptation(ctx)
        val recs = mutableListOf<Recommendation>()
        val last = ctx.signals.lastOrNull()
        if (last != null && last.day >= ctx.today - 1) {
            if (last.stress >= 4) recs += Recommendation("Lower the pressure", "Your stress is high. Three minutes of slow breathing can take the edge off.", RecAction.OPEN_BREATHING, "Breathe")
            if (last.sleep in 1..2) recs += Recommendation("Protect tonight's sleep", "Last night's sleep was poor. A guided wind-down tonight can help.", RecAction.OPEN_SLEEP, "Wind down")
            if (last.focus <= 2 && last.stress < 4) recs += Recommendation("Clear your head", "Focus is low. A short brain dump often frees up mental space.", RecAction.OPEN_BRAINDUMP, "Brain dump")
            if (last.mood <= 2) recs += Recommendation("Name what you feel", "Low mood is easier to work with once it has a name.", RecAction.OPEN_EMOTION, "Emotion wheel")
            if (last.energy <= 2 && last.stress >= 3) recs += Recommendation("Release tension", "Muscle relaxation can ease physical tension from stress.", RecAction.OPEN_PMR, "Relax")
        }
        if (a.kind == AdaptKind.RECOVER && ctx.currentMix?.weights?.containsKey(ModeType.RECOVERY) != true) {
            recs.add(0, Recommendation(
                "Consider Recovery Mode", "You've been running low for a few days. Switching to Recovery Mode for a while keeps your progress and focuses on rest.",
                RecAction.SWITCH_RECOVERY, "View Recovery Mode",
            ))
        }
        if (a.kind == AdaptKind.PROGRESS && ctx.stage == Stage.TRANSFORMATION) {
            recs += Recommendation("Ready for more", "You're progressing comfortably. Try a longer focus session today.", RecAction.OPEN_FOCUS, "Start focus")
        }
        if (ctx.weeklyReviewDue) recs += Recommendation("Weekly review", "Take five minutes to look back on the week and rate your development areas.", RecAction.OPEN_REVIEW, "Start review")
        val support = ctx.supportEnabled && distress(ctx)
        return Insight(a, recs.distinctBy { it.title }.take(3), support)
    }
}
