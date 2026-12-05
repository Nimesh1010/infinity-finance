package com.infinitydesigners.mode.engine

import org.json.JSONArray
import org.json.JSONObject

enum class QType { SINGLE, MULTI, SCALE, TEXT }

/** value: 0..4 where higher is healthier. tag: optional marker used to personalise routines. */
data class Opt(val label: String, val value: Int = -1, val tag: String? = null)

data class Question(
    val id: String,
    val section: String,
    val text: String,
    val type: QType,
    val options: List<Opt> = emptyList(),
    val traits: List<Trait> = emptyList(),
    val scaleLow: String = "",
    val scaleHigh: String = "",
    /** For SCALE: true when a high answer is less healthy (e.g. "how often do you procrastinate"). */
    val reverse: Boolean = false,
    val hint: String = "",
    /** Only shown when this returns true for the answers so far. */
    val showIf: ((Answers) -> Boolean)? = null,
)

/** Answer values: SINGLE -> option index, MULTI -> indices, SCALE -> 1..5, TEXT -> text. */
class Answers(val map: Map<String, List<String>>) {
    fun single(id: String): Int? = map[id]?.firstOrNull()?.toIntOrNull()
    fun multi(id: String): List<Int> = map[id]?.mapNotNull { it.toIntOrNull() } ?: emptyList()
    fun text(id: String): String = map[id]?.firstOrNull() ?: ""
    fun has(id: String) = map[id]?.isNotEmpty() == true

    fun toJson(): String {
        val o = JSONObject()
        for ((k, v) in map) o.put(k, JSONArray(v))
        return o.toString()
    }

    companion object {
        fun fromJson(s: String?): Answers {
            if (s.isNullOrBlank()) return Answers(emptyMap())
            return try {
                val o = JSONObject(s)
                val m = mutableMapOf<String, List<String>>()
                for (k in o.keys()) {
                    val a = o.getJSONArray(k)
                    m[k] = (0 until a.length()).map { a.getString(it) }
                }
                Answers(m)
            } catch (e: Exception) {
                Answers(emptyMap())
            }
        }
    }
}

data class Profile(
    val scores: Map<Trait, Int>,
    val tags: Set<String>,
    val priorities: Set<Trait>,
    val strengths: List<Trait>,
    val growth: List<Trait>,
    val summary: String,
    val suggestedModes: List<ModeType>,
    val notes: List<String>,
)

object Assessment {
    private val freq = listOf("Rarely", "Sometimes", "Often", "Usually", "Almost always")

    val questions: List<Question> = listOf(
        Question(
            "mood", "Emotional wellbeing", "Over the past two weeks, how has your general mood been?", QType.SINGLE,
            listOf(Opt("Mostly low", 0, "low_mood"), Opt("Up and down", 1), Opt("Neutral", 2), Opt("Mostly good", 3), Opt("Consistently good", 4)),
            listOf(Trait.REGULATION, Trait.RESILIENCE),
        ),
        Question(
            "confidence", "Self-confidence", "How confident do you feel in your own abilities?", QType.SCALE,
            traits = listOf(Trait.CONFIDENCE), scaleLow = "Not at all", scaleHigh = "Very confident",
        ),
        Question(
            "selftalk", "Self-esteem", "After a mistake, how kindly do you speak to yourself?", QType.SCALE,
            traits = listOf(Trait.CONFIDENCE, Trait.RESILIENCE), scaleLow = "Very harshly", scaleHigh = "Kindly and fairly",
        ),
        Question(
            "followthrough", "Discipline", "When you plan to do something, how often do you follow through?", QType.SINGLE,
            freq.mapIndexed { i, s -> Opt(s, i) }, listOf(Trait.DISCIPLINE),
        ),
        Question(
            "consistency", "Consistency", "How consistent is your daily rhythm (waking, meals, work)?", QType.SCALE,
            traits = listOf(Trait.DISCIPLINE, Trait.RECOVERY), scaleLow = "Very irregular", scaleHigh = "Very consistent",
        ),
        Question(
            "procrastination", "Procrastination", "How often do you delay important tasks?", QType.SCALE,
            traits = listOf(Trait.DISCIPLINE, Trait.FOCUS), scaleLow = "Rarely", scaleHigh = "Constantly", reverse = true,
        ),
        Question(
            "procrastination_why", "Procrastination", "What usually triggers the delay?", QType.MULTI,
            listOf(
                Opt("The task feels too big", tag = "big_tasks"), Opt("Fear of doing it badly", tag = "perfectionism"),
                Opt("Distractions (phone, people)", tag = "distraction"), Opt("Low energy", tag = "low_energy"),
                Opt("Unclear next step", tag = "unclear_steps"),
            ),
            hint = "Select all that apply.", showIf = { (it.single("procrastination") ?: 0) >= 4 },
        ),
        Question(
            "focus", "Concentration", "How long can you usually focus on one task before getting distracted?", QType.SINGLE,
            listOf(Opt("Under 10 minutes", 0, "short_focus"), Opt("10–25 minutes", 1, "short_focus"), Opt("25–45 minutes", 2), Opt("45–90 minutes", 3), Opt("Over 90 minutes", 4)),
            listOf(Trait.FOCUS),
        ),
        Question(
            "clarity", "Mental clarity", "How clear and calm does your mind usually feel?", QType.SCALE,
            traits = listOf(Trait.CLARITY), scaleLow = "Foggy, crowded", scaleHigh = "Clear, calm",
        ),
        Question(
            "overthinking", "Overthinking", "How often do you replay conversations or worry about what might go wrong?", QType.SCALE,
            traits = listOf(Trait.CLARITY, Trait.REGULATION), scaleLow = "Rarely", scaleHigh = "Constantly", reverse = true,
        ),
        Question(
            "overthinking_when", "Overthinking", "When does overthinking hit hardest?", QType.SINGLE,
            listOf(Opt("Mornings", tag = "worry_morning"), Opt("While working", tag = "worry_work"), Opt("Evenings", tag = "worry_evening"), Opt("In bed at night", tag = "worry_night")),
            showIf = { (it.single("overthinking") ?: 0) >= 4 },
        ),
        Question(
            "regulation", "Emotional regulation", "When something upsets you, what usually happens?", QType.SINGLE,
            listOf(
                Opt("I react immediately and often regret it", 0, "reactive"), Opt("I bottle it up", 1, "suppresses"),
                Opt("It stays with me for a long time", 1, "ruminates"), Opt("I notice it, then respond calmly", 3), Opt("I can usually work it through", 4),
            ),
            listOf(Trait.REGULATION),
        ),
        Question(
            "decisions", "Decision-making", "How comfortable are you making important decisions?", QType.SCALE,
            traits = listOf(Trait.CLARITY, Trait.INDEPENDENCE), scaleLow = "I avoid them", scaleHigh = "Comfortable",
        ),
        Question(
            "sleep_hours", "Sleep", "How many hours do you usually sleep?", QType.SINGLE,
            listOf(Opt("Under 5", 0, "short_sleep"), Opt("5–6", 1, "short_sleep"), Opt("6–7", 2), Opt("7–8", 4), Opt("8–9", 4), Opt("Over 9", 2)),
            listOf(Trait.RECOVERY),
        ),
        Question(
            "sleep_quality", "Sleep", "How rested do you feel when you wake up?", QType.SCALE,
            traits = listOf(Trait.RECOVERY), scaleLow = "Exhausted", scaleHigh = "Fully rested",
        ),
        Question(
            "sleep_issues", "Sleep", "What tends to affect your sleep?", QType.MULTI,
            listOf(
                Opt("Phone in bed", tag = "phone_bed"), Opt("Racing thoughts", tag = "worry_night"), Opt("Irregular schedule", tag = "irregular_sleep"),
                Opt("Caffeine late in the day", tag = "caffeine"), Opt("Noise or light", tag = "environment"), Opt("Work or shift timing", tag = "shift_work"),
            ),
            hint = "Select all that apply.", showIf = { (it.single("sleep_quality") ?: 5) <= 2 || (it.single("sleep_hours") ?: 3) <= 1 },
        ),
        Question(
            "screen", "Screen time", "How much recreational screen and social media time do you have per day?", QType.SINGLE,
            listOf(Opt("Under 1 hour", 4), Opt("1–2 hours", 3), Opt("2–4 hours", 2, "high_screen"), Opt("4–6 hours", 1, "high_screen"), Opt("Over 6 hours", 0, "high_screen")),
            listOf(Trait.DIGITAL, Trait.FOCUS),
        ),
        Question(
            "phone_first", "Screen time", "How soon after waking do you check your phone?", QType.SINGLE,
            listOf(Opt("Immediately", 0, "phone_morning"), Opt("Within 15 minutes", 1, "phone_morning"), Opt("Within an hour", 3), Opt("Later than that", 4)),
            listOf(Trait.DIGITAL),
        ),
        Question(
            "exercise", "Physical activity", "On how many days a week are you active for 30+ minutes?", QType.SINGLE,
            listOf(Opt("None", 0, "inactive"), Opt("1–2 days", 1), Opt("3–4 days", 3, "active"), Opt("5 or more", 4, "active")),
            listOf(Trait.PHYSICAL, Trait.DISCIPLINE),
        ),
        Question(
            "energy", "Energy", "What is your typical energy level during the day?", QType.SCALE,
            traits = listOf(Trait.PHYSICAL, Trait.RECOVERY), scaleLow = "Drained", scaleHigh = "Energetic",
        ),
        Question(
            "unwanted", "Unwanted habits", "Are there habits you would like to reduce?", QType.MULTI,
            listOf(
                Opt("Smoking or vaping", tag = "smoker"), Opt("Alcohol", tag = "alcohol"), Opt("Junk food", tag = "junk_food"),
                Opt("Too much caffeine", tag = "caffeine"), Opt("Excessive gaming", tag = "gaming"), Opt("Endless scrolling", tag = "scrolling"),
                Opt("Staying up too late", tag = "late_nights"), Opt("None of these", tag = null),
            ),
            hint = "Select all that apply.",
        ),
        Question(
            "smoking_amount", "Unwanted habits", "Roughly how many cigarettes or vape sessions per day?", QType.SINGLE,
            listOf(Opt("1–5", tag = "smoke_light"), Opt("6–10", tag = "smoke_moderate"), Opt("11–20", tag = "smoke_heavy"), Opt("More than 20", tag = "smoke_heavy")),
            showIf = { it.multi("unwanted").contains(0) },
        ),
        Question(
            "validation", "External validation", "How much does other people's approval affect how you feel about yourself?", QType.SCALE,
            traits = listOf(Trait.INDEPENDENCE, Trait.CONFIDENCE), scaleLow = "Very little", scaleHigh = "Very strongly", reverse = true,
        ),
        Question(
            "social", "Social confidence", "How comfortable are you speaking up in groups or meeting new people?", QType.SCALE,
            traits = listOf(Trait.SOCIAL), scaleLow = "Very uncomfortable", scaleHigh = "Very comfortable",
        ),
        Question(
            "boundaries", "Personal boundaries", "How easy is it for you to say no when you need to?", QType.SCALE,
            traits = listOf(Trait.INDEPENDENCE, Trait.SOCIAL), scaleLow = "Very hard", scaleHigh = "Easy",
        ),
        Question(
            "responsibilities", "Responsibilities", "Which describe your current responsibilities?", QType.MULTI,
            listOf(
                Opt("Full-time work", tag = "full_time"), Opt("Part-time work", tag = "part_time"), Opt("Study", tag = "student"),
                Opt("Freelance / self-employed", tag = "freelance"), Opt("Caring for family", tag = "carer"), Opt("Running a business", tag = "business"),
            ),
            hint = "Select all that apply.",
        ),
        Question(
            "motivation", "Motivation", "How motivated do you feel towards your goals right now?", QType.SCALE,
            traits = listOf(Trait.DISCIPLINE, Trait.RESILIENCE), scaleLow = "Not at all", scaleHigh = "Highly motivated",
        ),
        Question(
            "productivity", "Productivity", "How productive do your days usually feel?", QType.SCALE,
            traits = listOf(Trait.FOCUS, Trait.DISCIPLINE), scaleLow = "Unproductive", scaleHigh = "Very productive",
        ),
        Question(
            "setbacks", "Resilience", "When things go wrong, you usually…", QType.SINGLE,
            listOf(Opt("Give up quickly", 0), Opt("Get stuck for days", 1), Opt("Push through but feel drained", 2), Opt("Adjust and keep going", 4)),
            listOf(Trait.RESILIENCE),
        ),
        Question(
            "priorities", "Goals", "Which areas matter most to you right now?", QType.MULTI,
            Trait.entries.map { Opt(it.label) }, hint = "Choose up to three.",
        ),
        Question(
            "weakness", "Goals", "In your own words, what is holding you back right now?", QType.TEXT,
            hint = "Optional. This stays on your device.",
        ),
    )

    fun visible(a: Answers): List<Question> = questions.filter { it.showIf?.invoke(a) ?: true }

    /** Normalised 0..1 for a scored answer, or null when unanswered or unscored. */
    private fun normalised(q: Question, a: Answers): Float? = when (q.type) {
        QType.SCALE -> a.single(q.id)?.let { v -> val x = (v - 1) / 4f; if (q.reverse) 1f - x else x }
        QType.SINGLE -> a.single(q.id)?.let { q.options.getOrNull(it)?.value }?.takeIf { it >= 0 }?.let { it / 4f }
        else -> null
    }

    fun profile(a: Answers): Profile {
        val sums = mutableMapOf<Trait, Float>()
        val counts = mutableMapOf<Trait, Int>()
        val tags = mutableSetOf<String>()
        for (q in visible(a)) {
            normalised(q, a)?.let { n -> for (t in q.traits) { sums[t] = (sums[t] ?: 0f) + n; counts[t] = (counts[t] ?: 0) + 1 } }
            when (q.type) {
                QType.SINGLE -> a.single(q.id)?.let { q.options.getOrNull(it)?.tag }?.let { tags += it }
                QType.MULTI -> a.multi(q.id).forEach { i -> q.options.getOrNull(i)?.tag?.let { tags += it } }
                else -> {}
            }
        }
        if ((a.single("sleep_quality") ?: 5) <= 2) tags += "poor_sleep"
        if ((a.single("energy") ?: 5) <= 2) tags += "low_energy"
        if ((a.single("overthinking") ?: 0) >= 4) tags += "overthinker"
        if ((a.single("validation") ?: 0) >= 4) tags += "approval_seeking"
        if ((a.single("selftalk") ?: 5) <= 2) tags += "harsh_selftalk"

        val scores = Trait.entries.associateWith { t ->
            val c = counts[t] ?: 0
            if (c == 0) 50 else ((sums[t] ?: 0f) / c * 100).toInt().coerceIn(0, 100)
        }
        val priorities = a.multi("priorities").mapNotNull { Trait.entries.getOrNull(it) }.take(3).toSet()
        return build(scores, tags, priorities)
    }

    fun build(scores: Map<Trait, Int>, tags: Set<String>, priorities: Set<Trait>): Profile {
        val sorted = scores.entries.sortedByDescending { it.value }
        val strengths = sorted.filter { it.value >= 55 }.take(3).map { it.key }
        val growth = scores.entries.sortedBy { it.value }.take(3).map { it.key }
        val avg = scores.values.average()
        val tone = when {
            avg < 40 -> "Right now a lot feels effortful. That is a starting point, not a verdict."
            avg < 60 -> "You have a solid base with clear room to grow."
            else -> "You already have many healthy patterns in place."
        }
        val strengthText = if (strengths.isEmpty()) "Your strengths are still forming" else
            "Your relative strengths are ${strengths.joinToString(", ") { it.label.lowercase() }}"
        val summary = "$tone $strengthText, and the areas with the most room to develop are " +
            growth.joinToString(", ") { it.label.lowercase() } + "."

        val notes = mutableListOf<String>()
        if ((scores[Trait.RECOVERY] ?: 50) < 40) notes += "Sleep and rest look like the most important foundation. Other changes will be easier once they improve."
        if ("smoker" in tags) notes += "Your routine will include gentle smoking-reduction steps. Reducing gradually, with support, is more sustainable than force."
        if ("high_screen" in tags || "phone_morning" in tags) notes += "Phone-free windows are likely to free up both time and attention."
        if ("overthinker" in tags) notes += "Writing thoughts down (brain-dumps) and thought records will help with overthinking."
        if ("low_mood" in tags) notes += "Your mood has been low. MODE can support everyday wellbeing, but if this persists, talking to someone you trust or a professional can really help."

        val needWeights = Trait.entries.associateWith { t ->
            val gap = (100 - (scores[t] ?: 50)) / 100f
            gap + if (t in priorities) 0.35f else 0f
        }
        val modeFit = ModeType.entries.associateWith { m -> m.traits.entries.sumOf { (t, w) -> (w * (needWeights[t] ?: 0f)).toDouble() } }
        var suggested = modeFit.entries.sortedByDescending { it.value }.map { it.key }.take(3)
        if ((scores[Trait.RECOVERY] ?: 50) < 35 || "low_mood" in tags) suggested = (listOf(ModeType.RECOVERY) + suggested).distinct().take(3)
        return Profile(scores, tags, priorities, strengths, growth, summary, suggested, notes)
    }

    /** Converts weekly self-ratings (1..5) into 0..100 so they can be compared on the radar. */
    fun ratingsToScores(r: Map<Trait, Int>): Map<Trait, Int> = r.mapValues { ((it.value - 1) / 4f * 100).toInt().coerceIn(0, 100) }
}
