package com.infinitydesigners.mode.engine

data class ThinkingPattern(
    val id: String,
    val title: String,
    val summary: String,
    val signs: List<String>,
    val example: String,
    val questions: List<String>,
    val exercise: String,
)

object Thinking {
    val patterns = listOf(
        ThinkingPattern(
            "OVERTHINKING", "Overthinking",
            "Going over the same thoughts again and again without reaching a decision or relief.",
            listOf("Replaying conversations", "Endless ‘what if’ questions", "Difficulty switching off at night"),
            "“Did they mean something by that message? Maybe I said the wrong thing earlier…”",
            listOf("Is this thought helping me solve something, or just repeating?", "What is one action I can take now?", "What would I tell a friend who was stuck on this?", "Can I set this aside until a scheduled worry time?"),
            "Set a 10-minute worry window. Write every thought down, mark the ones you can act on, choose one action, and close the notebook.",
        ),
        ThinkingPattern(
            "CATASTROPHISING", "Catastrophic thinking",
            "Jumping to the worst possible outcome and treating it as likely.",
            listOf("“This will be a disaster”", "Small problems feel huge", "Physical tension when imagining outcomes"),
            "“If I make a mistake in this presentation, I'll lose my job.”",
            listOf("What is the worst, best and most likely outcome?", "How have similar situations actually turned out before?", "If the worst happened, how would I cope?", "What evidence suggests this is less likely than it feels?"),
            "Write the worst, best and most realistic outcome. Then write one thing you would do to cope if the worst happened.",
        ),
        ThinkingPattern(
            "NEGATIVE_SELF_TALK", "Negative self-talk",
            "A harsh inner voice that criticises, labels or belittles you.",
            listOf("“I'm so stupid”", "Labelling yourself after one mistake", "Talking to yourself in a way you never would to others"),
            "“I always mess things up. I'm useless.”",
            listOf("Would I say this to a friend in the same situation?", "Is this about one event or my whole self?", "What would a fair, balanced coach say?", "What did I do well, even partly?"),
            "Write the self-critical sentence, then rewrite it the way a respectful coach would say it. Read the new version aloud.",
        ),
        ThinkingPattern(
            "FEAR_OF_FAILURE", "Fear of failure",
            "Avoiding action because failing feels unbearable or defines your worth.",
            listOf("Not starting things", "Over-preparing", "Avoiding feedback"),
            "“If I try and fail, everyone will see I'm not good enough.”",
            listOf("What would I learn even if this didn't work?", "Is failing at a task the same as being a failure?", "What is the cost of not trying?", "What is the smallest step I could test?"),
            "Choose one small experiment where failure is cheap. Do it, then write what you learned regardless of the result.",
        ),
        ThinkingPattern(
            "APPROVAL_SEEKING", "Approval seeking",
            "Basing decisions or self-worth mainly on what others think.",
            listOf("Saying yes when you mean no", "Checking for likes or reactions", "Changing opinions to fit in"),
            "“I'd better agree, otherwise they won't like me.”",
            listOf("What do I actually think or want here?", "Whose approval am I seeking, and why does it matter so much?", "What would I choose if nobody would ever know?", "Can I respect myself even if they disagree?"),
            "Make one small decision today purely by your own standards — and don't explain or justify it to anyone.",
        ),
        ThinkingPattern(
            "PERFECTIONISM", "Perfectionism",
            "Holding standards so high that work is delayed, never finished or never feels good enough.",
            listOf("Redoing work repeatedly", "Missing deadlines due to polishing", "Feeling disappointed even after success"),
            "“If it isn't perfect, there's no point submitting it.”",
            listOf("What does ‘good enough’ look like here?", "Who benefits from the extra hours of polishing?", "What would I advise a colleague in my position?", "What is the cost of delay?"),
            "Before starting, define ‘done’ in one sentence and a time limit. Stop when you reach either.",
        ),
        ThinkingPattern(
            "IMPULSIVE", "Impulsive reactions",
            "Acting on strong feelings immediately and regretting it later.",
            listOf("Sending messages in anger", "Snapping at people", "Buying or eating on impulse"),
            "“I'll reply right now and tell them exactly what I think.”",
            listOf("How will I feel about this response tomorrow?", "What is the feeling underneath the urge?", "What would waiting ten minutes cost?", "What response matches the person I want to be?"),
            "Practise the 3-breath pause: when you feel the urge, breathe three times, name the emotion, then choose your response.",
        ),
        ThinkingPattern(
            "SELF_DOUBT", "Self-doubt",
            "Questioning your ability even when there is evidence you can do it.",
            listOf("Second-guessing decisions", "Dismissing compliments", "Feeling like an impostor"),
            "“I only got this because I was lucky. I don't really know what I'm doing.”",
            listOf("What evidence do I have that I'm capable?", "What have I handled before that was hard?", "Am I holding myself to a standard I wouldn't apply to others?", "What would I do if I trusted myself slightly more?"),
            "List five pieces of evidence that you are capable of this, including past challenges you have handled.",
        ),
        ThinkingPattern(
            "ALL_OR_NOTHING", "All-or-nothing thinking",
            "Seeing things in extremes — perfect or a failure, always or never.",
            listOf("“I missed one day, so I've ruined everything”", "Words like always, never, completely", "Giving up after small slips"),
            "“I skipped the gym today, so this whole plan is pointless.”",
            listOf("Is there a middle ground here?", "What percentage of this went well?", "Does one slip really cancel all the progress?", "What would ‘partly successful’ look like?"),
            "Rate the situation on a 0–100 scale instead of pass/fail. Write one thing that went partly well and one next step.",
        ),
    )

    fun byId(id: String) = patterns.firstOrNull { it.id == id }
}
