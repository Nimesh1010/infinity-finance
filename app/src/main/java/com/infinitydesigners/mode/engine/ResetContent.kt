package com.infinitydesigners.mode.engine

/** One breathing phase: label shown, seconds, and target circle scale (0 = small, 1 = full). */
data class BreathPhase(val label: String, val seconds: Int, val scale: Float)

data class BreathPattern(val id: String, val title: String, val description: String, val phases: List<BreathPhase>, val note: String = "")

object Breathing {
    val patterns = listOf(
        BreathPattern("box", "Box breathing", "Even 4-second inhale, hold, exhale, hold. Steadying and simple.",
            listOf(BreathPhase("Breathe in", 4, 1f), BreathPhase("Hold", 4, 1f), BreathPhase("Breathe out", 4, 0f), BreathPhase("Hold", 4, 0f))),
        BreathPattern("coherent", "Slow breathing", "Inhale 5, exhale 5 — about six breaths a minute. Calming and balanced.",
            listOf(BreathPhase("Breathe in", 5, 1f), BreathPhase("Breathe out", 5, 0f))),
        BreathPattern("478", "4-7-8 breathing", "Inhale 4, hold 7, exhale 8. Helpful before sleep.",
            listOf(BreathPhase("Breathe in", 4, 1f), BreathPhase("Hold", 7, 1f), BreathPhase("Breathe out", 8, 0f)),
            "If you feel light-headed, return to normal breathing."),
        BreathPattern("sigh", "Extended exhale", "Two short inhales, then a long slow exhale. Quick relief when stressed or craving.",
            listOf(BreathPhase("Breathe in", 2, 0.7f), BreathPhase("In a little more", 1, 1f), BreathPhase("Long breath out", 6, 0f))),
    )

    fun byId(id: String) = patterns.firstOrNull { it.id == id } ?: patterns[0]
}

data class GuidedStep(val text: String, val seconds: Int, val detail: String = "")

/** A timed sequence of instructions, scaled to the chosen duration (1, 3, 5 or 10 minutes). */
data class GuidedScript(val id: String, val title: String, val description: String, val steps: List<GuidedStep>)

object Guided {
    val durations = listOf(1, 3, 5, 10)

    private val muscleGroups = listOf(
        "feet and toes" to "Curl your toes downwards.",
        "calves" to "Point your toes up towards you.",
        "thighs" to "Press your knees together and tighten your thighs.",
        "glutes" to "Squeeze your buttocks.",
        "stomach" to "Tighten your stomach muscles.",
        "hands" to "Make tight fists.",
        "arms" to "Bend your elbows and tense your upper arms.",
        "shoulders" to "Lift your shoulders towards your ears.",
        "neck" to "Gently press your head back.",
        "face" to "Scrunch your face — eyes, nose and mouth.",
    )

    fun pmr(minutes: Int): GuidedScript {
        val groups = when (minutes) { 1 -> listOf(5, 7, 9).map { muscleGroups[it] }; 3 -> muscleGroups.filterIndexed { i, _ -> i % 2 == 0 } + muscleGroups[7]; else -> muscleGroups }
        val per = (minutes * 60 - 10) / groups.size
        val tense = 5
        val release = (per - tense).coerceAtLeast(6)
        val steps = mutableListOf(GuidedStep("Get comfortable", 10, "Sit or lie down. Let your eyes close if that feels okay."))
        for ((name, cue) in groups) {
            steps += GuidedStep("Tense your $name", tense, cue)
            steps += GuidedStep("Release", release, "Let the $name go loose. Notice the difference between tension and relaxation.")
        }
        return GuidedScript("pmr", "Muscle relaxation", "Tense and release muscle groups to let go of physical tension.", steps)
    }

    fun mindfulness(minutes: Int): GuidedScript {
        val prompts = listOf(
            "Settle in" to "Sit comfortably. Let your shoulders drop.",
            "Notice your breath" to "Feel the air moving in and out. No need to change it.",
            "Feel your body" to "Notice the points where your body touches the chair or floor.",
            "Thoughts will come" to "When you notice a thought, label it ‘thinking’ and return to the breath.",
            "Listen" to "Notice the sounds around you, near and far, without judging them.",
            "Back to the breath" to "Follow one full breath in and one full breath out.",
            "Notice how you feel" to "Without trying to change anything, notice your overall state.",
            "Kindness" to "Wish yourself well: ‘May I be steady. May I be kind to myself.’",
            "Widen your attention" to "Be aware of your whole body breathing.",
            "Return" to "Slowly open your eyes and bring this calm into your next activity.",
        )
        val count = when (minutes) { 1 -> 3; 3 -> 6; 5 -> 8; else -> 10 }
        val chosen = prompts.take(count - 1) + prompts.last()
        val each = minutes * 60 / chosen.size
        return GuidedScript("mindful", "Mindfulness", "Gentle guided attention to breath, body and sounds.", chosen.map { GuidedStep(it.first, each, it.second) })
    }

    fun sleepPrep(minutes: Int): GuidedScript {
        val all = listOf(
            GuidedStep("Dim the lights", 30, "Switch to soft, warm lighting. Put your phone on charge away from the bed."),
            GuidedStep("Set tomorrow aside", 60, "Think of one thing you'll do first tomorrow. It will be there when you wake."),
            GuidedStep("Slow your breath", 60, "Breathe in for 4, out for 6. Let each exhale be longer than the inhale."),
            GuidedStep("Relax your face", 30, "Soften your forehead, jaw and tongue."),
            GuidedStep("Drop your shoulders", 30, "Let your shoulders sink. Unclench your hands."),
            GuidedStep("Scan your body", 90, "Move your attention slowly from head to toes, letting each part feel heavy."),
            GuidedStep("Three good things", 60, "Recall three small good moments from today."),
            GuidedStep("Breathe and let go", 120, "Keep breathing slowly. If thoughts come, let them pass like clouds."),
            GuidedStep("Rest", 120, "There is nothing to do now. Let sleep come when it comes."),
        )
        val target = minutes * 60
        val steps = mutableListOf<GuidedStep>()
        var t = 0
        for (s in all) { if (t + s.seconds > target && steps.size >= 3) break; steps += s; t += s.seconds }
        val scale = target.toFloat() / steps.sumOf { it.seconds }
        return GuidedScript("sleep", "Sleep preparation", "A calm wind-down to help your body and mind prepare for sleep.",
            steps.map { it.copy(seconds = (it.seconds * scale).toInt().coerceAtLeast(10)) })
    }

    fun attention(minutes: Int): GuidedScript {
        val each = 30
        val n = (minutes * 60 / each).coerceAtLeast(2)
        val cues = listOf("Follow the dot", "Keep your attention on it", "Mind wandered? Gently return", "Soften your gaze", "Stay with the movement", "Notice the urge to look away")
        return GuidedScript("attention", "Attention training", "Hold your attention on a moving point. Each return strengthens focus.",
            (0 until n).map { GuidedStep(cues[it % cues.size], each) })
    }

    val restorative = listOf(
        "Take a warm shower or bath", "Listen to calm music with your eyes closed", "Step outside and look at the sky or trees",
        "Make a cup of tea and drink it slowly", "Do a hobby with your hands: drawing, cooking, fixing something", "Stretch gently on the floor",
        "Lie down and rest without your phone", "Tidy one small space slowly and mindfully", "Spend time with a pet or plant", "Read something light and enjoyable",
    )

    val screenFreeIdeas = listOf(
        "Look out of a window at something far away", "Refill your water and drink it slowly", "Do 10 slow shoulder rolls",
        "Walk around the building or room", "Breathe slowly for a minute", "Tidy your desk", "Stretch your back and hips",
    )
}

/** Gentle replacement ideas for common unwanted habits. Matched by keywords in the habit name. */
object Substitutions {
    private val map = listOf(
        listOf("smok", "cigar", "vape", "nicotine") to listOf("Drink a glass of cold water", "Take a 5-minute walk", "Chew sugar-free gum", "Do the extended-exhale breathing", "Keep your hands busy (stress ball, pen)", "Text a friend instead"),
        listOf("scroll", "social", "phone", "instagram", "tiktok", "facebook", "youtube") to listOf("Read two pages of a book", "Step outside for 5 minutes", "Write down what you were looking for", "Use a 10-minute timer for intentional use", "Move the app off your home screen"),
        listOf("junk", "sugar", "snack", "fast food", "sweet") to listOf("Eat a piece of fruit", "Drink water first and wait 10 minutes", "Have nuts or yoghurt ready", "Brush your teeth after dinner"),
        listOf("alcohol", "drink", "beer", "wine") to listOf("Sparkling water with lime", "Herbal tea", "An evening walk", "Plan an alcohol-free activity with friends"),
        listOf("gaming", "game") to listOf("Set a fixed game window with a timer", "Physical activity first, game later", "Play with friends rather than alone"),
        listOf("caffeine", "coffee", "energy drink") to listOf("Switch to decaf after noon", "Green or herbal tea", "A short walk for energy"),
        listOf("late", "bed", "sleep") to listOf("Start your wind-down 30 minutes earlier", "Charge the phone outside the bedroom", "Read a paper book in bed"),
        listOf("procrastinat", "delay") to listOf("Two-minute start rule", "Break the task into tiny steps", "Work in a 15-minute focus block"),
        listOf("nail", "bite") to listOf("Keep a stress ball nearby", "Keep nails short", "Notice the trigger and breathe"),
    )

    fun suggest(name: String): List<String> {
        val n = name.lowercase()
        return map.firstOrNull { (keys, _) -> keys.any { n.contains(it) } }?.second
            ?: listOf("Take three slow breaths", "Drink water", "Take a short walk", "Write down what you're feeling")
    }

    val triggers = listOf("Stress", "Boredom", "Tiredness", "After meals", "With friends", "Notifications", "Morning routine", "Late night", "Loneliness", "Other")
}
