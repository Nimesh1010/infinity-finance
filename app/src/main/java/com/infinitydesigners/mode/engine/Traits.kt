package com.infinitydesigners.mode.engine

/** Self-reported development areas. Descriptive lifestyle dimensions, not clinical measures. */
enum class Trait(val label: String, val short: String) {
    DISCIPLINE("Discipline", "Discipline"),
    FOCUS("Concentration", "Focus"),
    CONFIDENCE("Self-confidence", "Confidence"),
    REGULATION("Emotional regulation", "Composure"),
    RESILIENCE("Resilience", "Resilience"),
    RECOVERY("Rest & recovery", "Recovery"),
    SOCIAL("Social confidence", "Social"),
    INDEPENDENCE("Self-reliance & boundaries", "Self-reliance"),
    PHYSICAL("Physical vitality", "Physical"),
    DIGITAL("Digital balance", "Digital"),
    CLARITY("Mental clarity & decisions", "Clarity");

    companion object {
        fun of(name: String): Trait? = entries.firstOrNull { it.name == name }
    }
}

typealias TraitScores = Map<Trait, Int>

object TraitCodec {
    fun encode(m: Map<Trait, Int>): String = m.entries.joinToString(",") { "${it.key.name}:${it.value}" }
    fun decode(s: String): Map<Trait, Int> = s.split(",").mapNotNull { p ->
        val kv = p.split(":")
        if (kv.size != 2) null else Trait.of(kv[0])?.let { t -> kv[1].toIntOrNull()?.let { t to it } }
    }.toMap()
}

enum class Level(val label: String) { GROWTH("Growth area"), DEVELOPING("Developing"), STRENGTH("Strength") }

fun levelOf(score: Int): Level = when {
    score < 40 -> Level.GROWTH
    score < 65 -> Level.DEVELOPING
    else -> Level.STRENGTH
}

/** Short descriptive text per trait and level, used by the development profile. */
object TraitText {
    fun describe(t: Trait, l: Level): String = when (t) {
        Trait.DISCIPLINE -> when (l) {
            Level.GROWTH -> "Follow-through is currently inconsistent. Small, fixed daily anchors will help more than big plans."
            Level.DEVELOPING -> "You follow through some of the time. Making routines easier to start will raise consistency."
            Level.STRENGTH -> "You generally do what you plan. The focus is protecting this without becoming rigid."
        }
        Trait.FOCUS -> when (l) {
            Level.GROWTH -> "Attention is easily pulled away. Short, protected focus blocks are the best starting point."
            Level.DEVELOPING -> "You can focus when conditions are right. Reducing interruptions will extend your sessions."
            Level.STRENGTH -> "You sustain attention well. Deep-work blocks can be used for your most meaningful work."
        }
        Trait.CONFIDENCE -> when (l) {
            Level.GROWTH -> "Self-belief seems low right now. Keeping small promises to yourself builds evidence gradually."
            Level.DEVELOPING -> "Confidence varies by situation. Recording wins and reframing self-talk will steady it."
            Level.STRENGTH -> "You generally trust your abilities. Use that to take on stretching challenges."
        }
        Trait.REGULATION -> when (l) {
            Level.GROWTH -> "Strong emotions tend to take over or get pushed down. Naming feelings and pausing before reacting will help."
            Level.DEVELOPING -> "You manage emotions some of the time. A consistent reset practice can make this more reliable."
            Level.STRENGTH -> "You usually notice and work through emotions. Keep reflecting rather than suppressing."
        }
        Trait.RESILIENCE -> when (l) {
            Level.GROWTH -> "Setbacks currently hit hard. Building recovery habits and self-compassion comes first."
            Level.DEVELOPING -> "You recover from setbacks with effort. Reflection after difficulties will speed this up."
            Level.STRENGTH -> "You adapt well after setbacks. Gradual, deliberate challenges will keep this growing."
        }
        Trait.RECOVERY -> when (l) {
            Level.GROWTH -> "Sleep and rest look insufficient. Improving them is the foundation for every other change."
            Level.DEVELOPING -> "Rest is adequate but irregular. A consistent wind-down routine should lift your energy."
            Level.STRENGTH -> "You rest reasonably well. Protect your sleep schedule as other demands grow."
        }
        Trait.SOCIAL -> when (l) {
            Level.GROWTH -> "Social situations feel uncomfortable. Small, low-pressure interactions build ease over time."
            Level.DEVELOPING -> "You are comfortable in familiar settings. Practising speaking up will widen that range."
            Level.STRENGTH -> "You engage confidently with others. Leadership and clear communication are natural next steps."
        }
        Trait.INDEPENDENCE -> when (l) {
            Level.GROWTH -> "Others' approval strongly affects you and saying no is hard. Boundary practice will help."
            Level.DEVELOPING -> "You hold your ground sometimes. Clarifying your own values makes it easier."
            Level.STRENGTH -> "You rely on your own judgement and keep healthy boundaries, while staying connected."
        }
        Trait.PHYSICAL -> when (l) {
            Level.GROWTH -> "Activity and energy are low. Gentle, regular movement is the most sustainable start."
            Level.DEVELOPING -> "You move sometimes. A steady weekly rhythm will build energy and confidence."
            Level.STRENGTH -> "You are physically active. Balance training with proper recovery."
        }
        Trait.DIGITAL -> when (l) {
            Level.GROWTH -> "Screens take a large share of your attention. Phone-free windows will free time and focus."
            Level.DEVELOPING -> "Screen use is moderate. Intentional rules (no phone in bed, first hour) will help."
            Level.STRENGTH -> "You use technology intentionally. Keep it that way as habits shift."
        }
        Trait.CLARITY -> when (l) {
            Level.GROWTH -> "Overthinking and worry seem frequent. Writing thoughts down and deciding in small steps helps."
            Level.DEVELOPING -> "Your mind is clear at times and crowded at others. Brain-dumps and structured decisions help."
            Level.STRENGTH -> "You think clearly and make decisions with reasonable confidence."
        }
    }
}
