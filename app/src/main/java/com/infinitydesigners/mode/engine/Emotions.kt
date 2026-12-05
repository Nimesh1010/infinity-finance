package com.infinitydesigners.mode.engine

data class EmotionNode(val name: String, val children: List<EmotionNode> = emptyList())

data class PrimaryEmotion(
    val name: String,
    val color: Long,
    val secondary: List<EmotionNode>,
    /** Possible contributors, phrased as possibilities — never as conclusions. */
    val contributors: List<String>,
    val actions: List<String>,
    val tools: List<RecAction>,
)

object Emotions {
    private fun n(name: String, vararg kids: String) = EmotionNode(name, kids.map { EmotionNode(it) })

    val wheel: List<PrimaryEmotion> = listOf(
        PrimaryEmotion(
            "Happiness", 0xFFD9B45A,
            listOf(n("Joyful", "Excited", "Delighted", "Playful"), n("Proud", "Accomplished", "Confident"), n("Content", "Satisfied", "Grateful", "Hopeful")),
            listOf("Progress on something that matters to you", "Time with people you value", "Rest or good sleep", "A sense of accomplishment"),
            listOf("Notice what created this feeling so you can repeat it", "Share it with someone", "Write it down as a win"),
            listOf(RecAction.NONE),
        ),
        PrimaryEmotion(
            "Calmness", 0xFF6FBF9A,
            listOf(n("Peaceful", "Relaxed", "Serene"), n("Centred", "Balanced", "Grounded"), n("Safe", "Secure", "Comfortable")),
            listOf("Enough rest", "Fewer demands right now", "Time in nature or quiet", "Feeling in control of your time"),
            listOf("Notice what helped you feel this way", "Use the calm for something meaningful", "Protect this state with a phone-free hour"),
            listOf(RecAction.NONE),
        ),
        PrimaryEmotion(
            "Surprise", 0xFF5BA8D6,
            listOf(n("Amazed", "Astonished", "Awed"), n("Confused", "Disoriented", "Perplexed"), n("Startled", "Shocked", "Unsettled")),
            listOf("Something unexpected happened", "New information that changes your plans", "A gap between what you expected and what happened"),
            listOf("Pause before deciding anything", "Write down what changed", "Ask for clarification if something is unclear"),
            listOf(RecAction.OPEN_BREATHING, RecAction.OPEN_BRAINDUMP),
        ),
        PrimaryEmotion(
            "Sadness", 0xFF6F8FD8,
            listOf(n("Lonely", "Isolated", "Left out", "Disconnected"), n("Disappointed", "Let down", "Discouraged"), n("Grieving", "Hurt", "Heartbroken"), n("Low", "Empty", "Tired", "Unmotivated")),
            listOf("A loss or change, recent or older", "Feeling disconnected from people", "Being tired or run down", "Unmet expectations", "Stress building up over time"),
            listOf("Reach out to one person", "Go for a short walk outside", "Allow yourself to rest without guilt", "Write about what you miss or need"),
            listOf(RecAction.OPEN_EMOTION, RecAction.OPEN_GROUNDING),
        ),
        PrimaryEmotion(
            "Anger", 0xFFC8584F,
            listOf(n("Frustrated", "Annoyed", "Irritated", "Impatient"), n("Resentful", "Bitter", "Wronged"), n("Furious", "Enraged", "Hostile"), n("Disrespected", "Ignored", "Belittled")),
            listOf("A boundary may have been crossed", "Something feels unfair", "Feeling blocked from a goal", "Tiredness or hunger lowering patience", "Built-up stress"),
            listOf("Pause before responding", "Move your body to release the energy", "Write what you would like to say, without sending it", "Later, state your need calmly with an I-statement"),
            listOf(RecAction.OPEN_BREATHING, RecAction.OPEN_PMR),
        ),
        PrimaryEmotion(
            "Fear", 0xFF9A8FD1,
            listOf(n("Scared", "Frightened", "Helpless"), n("Insecure", "Inadequate", "Inferior"), n("Rejected", "Excluded", "Unwanted"), n("Threatened", "Exposed", "Vulnerable")),
            listOf("Uncertainty about what will happen", "A situation that feels risky", "Past experiences that feel similar", "Feeling unprepared", "Current relationship circumstances"),
            listOf("Separate what is happening now from what might happen", "Take one small step you can control", "Talk it through with someone you trust"),
            listOf(RecAction.OPEN_GROUNDING, RecAction.OPEN_BREATHING),
        ),
        PrimaryEmotion(
            "Anxiety", 0xFFD6A04D,
            listOf(n("Worried", "Nervous", "Uneasy"), n("Overwhelmed", "Pressured", "Stretched thin"), n("Restless", "On edge", "Tense"), n("Distrustful", "Suspicious", "Guarded")),
            listOf("Too many open tasks", "Uncertainty about the future", "Poor sleep or too much caffeine", "Situations that resemble difficult past experiences", "Insecurity or unclear expectations"),
            listOf("Brain-dump everything on your mind", "Breathe slowly for three minutes", "Pick one next step and do only that", "Reduce caffeine and screens today"),
            listOf(RecAction.OPEN_BREATHING, RecAction.OPEN_GROUNDING, RecAction.OPEN_BRAINDUMP),
        ),
        PrimaryEmotion(
            "Shame", 0xFFB07A8C,
            listOf(n("Embarrassed", "Self-conscious", "Awkward"), n("Guilty", "Regretful", "Remorseful"), n("Worthless", "Not good enough", "Unworthy")),
            listOf("A mistake or something you regret", "Comparing yourself with others", "Harsh inner standards", "Others' judgement, real or imagined"),
            listOf("Speak to yourself as you would to a friend", "Separate what you did from who you are", "If you hurt someone, consider a sincere repair", "Write a fair, balanced view of the situation"),
            listOf(RecAction.OPEN_EMOTION, RecAction.OPEN_BREATHING),
        ),
        PrimaryEmotion(
            "Disgust", 0xFF7FA7A1,
            listOf(n("Disapproving", "Judgemental", "Critical"), n("Repelled", "Revolted", "Averse"), n("Disappointed in", "Appalled", "Uncomfortable")),
            listOf("Something conflicts with your values", "An unpleasant environment or situation", "Behaviour you find unacceptable"),
            listOf("Name the value that feels violated", "Create distance if you need to", "Decide whether to act or let it go"),
            listOf(RecAction.OPEN_GROUNDING),
        ),
    )

    val needs = listOf(
        "Rest", "Reassurance", "Connection", "Space", "Movement", "Clarity", "Food or water",
        "To express myself", "A boundary", "Encouragement", "Fun", "Quiet", "Help with something", "Time",
    )

    fun primaryOf(name: String): PrimaryEmotion? = wheel.firstOrNull { p ->
        p.name == name || p.secondary.any { s -> s.name == name || s.children.any { it.name == name } }
    }

    fun colorOf(name: String): Long = primaryOf(name)?.color ?: 0xFFC6A76B

    /** "Worried:7;Tense:4" <-> map */
    fun encode(m: Map<String, Int>) = m.entries.joinToString(";") { "${it.key}:${it.value}" }
    fun decode(s: String): Map<String, Int> = s.split(";").mapNotNull { p ->
        val i = p.lastIndexOf(':'); if (i <= 0) null else p.substring(0, i) to (p.substring(i + 1).toIntOrNull() ?: 5)
    }.toMap()

    val toolLabels = mapOf(
        RecAction.OPEN_BREATHING to "Breathing exercise",
        RecAction.OPEN_GROUNDING to "5-4-3-2-1 grounding",
        RecAction.OPEN_BRAINDUMP to "Brain dump",
        RecAction.OPEN_PMR to "Muscle relaxation",
        RecAction.OPEN_EMOTION to "Write it out",
    )
}
