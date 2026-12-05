package com.infinitydesigners.mode.engine

/**
 * Lifestyle frameworks. These are development directions, not scientifically established personality types.
 * Each mode weights the traits it develops (weights add up to roughly 1).
 */
enum class ModeType(
    val title: String,
    val tagline: String,
    val description: String,
    val focus: List<String>,
    val traits: Map<Trait, Float>,
    val color: Long,
) {
    MONK(
        "Monk", "Simplicity. Discipline. Intention.",
        "Build a calm, simple and intentional life with consistent routines and fewer distractions.",
        listOf("Self-discipline", "Distraction management", "Simplicity", "Intentional living", "Consistent routines"),
        mapOf(Trait.DISCIPLINE to 0.3f, Trait.DIGITAL to 0.2f, Trait.CLARITY to 0.2f, Trait.FOCUS to 0.15f, Trait.RECOVERY to 0.15f),
        0xFF8FA3B8,
    ),
    BEAST(
        "Beast", "Drive. Strength. Output.",
        "Push towards goals with determination, physical training and productive days — sustainably, with real recovery.",
        listOf("Determination", "Goal achievement", "Physical development", "Productivity", "Sustainable performance"),
        mapOf(Trait.PHYSICAL to 0.3f, Trait.DISCIPLINE to 0.25f, Trait.FOCUS to 0.2f, Trait.RESILIENCE to 0.15f, Trait.RECOVERY to 0.1f),
        0xFFD9774B,
    ),
    SIGMA(
        "Sigma", "Independent. Grounded. Self-directed.",
        "Grow self-reliance and inner confidence, keep healthy boundaries and depend less on outside approval.",
        listOf("Independence", "Self-confidence", "Self-reliance", "Healthy boundaries", "Less need for external validation"),
        mapOf(Trait.INDEPENDENCE to 0.4f, Trait.CONFIDENCE to 0.3f, Trait.CLARITY to 0.15f, Trait.REGULATION to 0.15f),
        0xFF9A8FD1,
    ),
    ALPHA(
        "Alpha", "Lead. Speak. Decide.",
        "Develop leadership, assertive communication, social confidence and responsible decision-making.",
        listOf("Leadership", "Assertiveness", "Communication skills", "Social confidence", "Responsible decisions"),
        mapOf(Trait.SOCIAL to 0.35f, Trait.CONFIDENCE to 0.3f, Trait.CLARITY to 0.2f, Trait.INDEPENDENCE to 0.15f),
        0xFFE2C275,
    ),
    STOIC(
        "Stoic", "Composure under pressure.",
        "Practise emotional regulation, acceptance and rational thinking so events affect you less.",
        listOf("Emotional regulation", "Composure", "Acceptance", "Resilience", "Rational thinking"),
        mapOf(Trait.REGULATION to 0.4f, Trait.RESILIENCE to 0.3f, Trait.CLARITY to 0.3f),
        0xFF7FA7A1,
    ),
    FLOW(
        "Flow", "Deep work. Clear attention.",
        "Train concentration and deep work by managing attention and removing distractions.",
        listOf("Concentration", "Deep work", "Attention management", "Productivity", "Distraction reduction"),
        mapOf(Trait.FOCUS to 0.45f, Trait.DIGITAL to 0.25f, Trait.DISCIPLINE to 0.2f, Trait.CLARITY to 0.1f),
        0xFF5BA8D6,
    ),
    STRATEGIST(
        "Strategist", "Think long. Act deliberately.",
        "Strengthen critical thinking, long-term planning, problem-solving and patient decisions.",
        listOf("Critical thinking", "Long-term planning", "Problem-solving", "Patience", "Decision-making"),
        mapOf(Trait.CLARITY to 0.45f, Trait.FOCUS to 0.2f, Trait.REGULATION to 0.2f, Trait.DISCIPLINE to 0.15f),
        0xFF6F8FD8,
    ),
    GHOST(
        "Ghost", "Quiet the noise.",
        "Detox from digital noise, use solitude intentionally and reflect — while keeping healthy social connections.",
        listOf("Digital detox", "Intentional solitude", "Fewer unnecessary distractions", "Personal reflection", "Healthy social connections"),
        mapOf(Trait.DIGITAL to 0.4f, Trait.CLARITY to 0.25f, Trait.REGULATION to 0.15f, Trait.SOCIAL to 0.1f, Trait.RECOVERY to 0.1f),
        0xFFA7B0BC,
    ),
    WARRIOR(
        "Warrior", "Courage. Perseverance.",
        "Build courage and perseverance, and respond constructively when life gets hard.",
        listOf("Courage", "Perseverance", "Resilience", "Constructive responses to adversity"),
        mapOf(Trait.RESILIENCE to 0.4f, Trait.CONFIDENCE to 0.25f, Trait.DISCIPLINE to 0.2f, Trait.PHYSICAL to 0.15f),
        0xFFC8584F,
    ),
    RECOVERY(
        "Recovery", "Rest first. Then rebuild.",
        "Restore sleep, relaxation and emotional awareness, and gradually bring daily functioning back.",
        listOf("Adequate sleep", "Mental relaxation", "Emotional awareness", "Stress management", "Gradual restoration"),
        mapOf(Trait.RECOVERY to 0.45f, Trait.REGULATION to 0.3f, Trait.CLARITY to 0.15f, Trait.PHYSICAL to 0.1f),
        0xFF6FBF9A,
    );

    companion object {
        fun of(name: String): ModeType? = entries.firstOrNull { it.name == name }
    }
}

const val HYBRID_COLOR = 0xFFC6A76BL

/** A selected direction: one mode (weight 1) or a hybrid of several. */
data class ModeMix(val weights: Map<ModeType, Float>) {
    val isHybrid get() = weights.size > 1
    val primary: ModeType get() = weights.maxByOrNull { it.value }!!.key
    val title: String get() = if (isHybrid) "Hybrid" else primary.title
    val subtitle: String get() = weights.entries.sortedByDescending { it.value }.joinToString(" · ") { it.key.title }
    val color: Long get() = if (isHybrid) HYBRID_COLOR else primary.color

    /** Combined trait weights, normalised so they add up to 1. */
    fun traitWeights(): Map<Trait, Float> {
        val acc = mutableMapOf<Trait, Float>()
        val total = weights.values.sum().coerceAtLeast(0.0001f)
        for ((m, w) in weights) for ((t, tw) in m.traits) acc[t] = (acc[t] ?: 0f) + tw * w / total
        val sum = acc.values.sum().coerceAtLeast(0.0001f)
        return acc.mapValues { it.value / sum }
    }

    fun encode(): String = weights.entries.joinToString(",") { "${it.key.name}:${it.value}" }

    companion object {
        fun decode(s: String): ModeMix {
            val m = s.split(",").mapNotNull { p ->
                val kv = p.split(":")
                val mode = ModeType.of(kv.getOrNull(0) ?: "") ?: return@mapNotNull null
                mode to (kv.getOrNull(1)?.toFloatOrNull() ?: 1f)
            }.toMap()
            return ModeMix(m.ifEmpty { mapOf(ModeType.RECOVERY to 1f) })
        }
        fun single(m: ModeType) = ModeMix(mapOf(m to 1f))
    }
}

enum class Stage(val label: String, val description: String) {
    FOUNDATION("Foundation", "Establishing basic healthy habits and emotional stability."),
    TRANSFORMATION("Transformation", "Gradually developing the characteristics of your chosen mode."),
    MAINTENANCE("Maintenance", "Sustaining what you have built, without burnout."),
}

object Program {
    val DURATIONS = listOf(7, 14, 30, 60, 90)

    fun stageFor(dayIndex: Int, duration: Int): Stage {
        val foundationDays = maxOf(2, minOf(10, (duration * 0.25).toInt()))
        val maintenanceStart = (duration * 0.8).toInt().coerceAtLeast(foundationDays + 1)
        return when {
            dayIndex < foundationDays -> Stage.FOUNDATION
            dayIndex < maintenanceStart -> Stage.TRANSFORMATION
            else -> Stage.MAINTENANCE
        }
    }

    fun intensityLabel(i: Int) = when (i) { 1 -> "Gentle"; 2 -> "Balanced"; else -> "Committed" }
}
