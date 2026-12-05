package com.infinitydesigners.mode.engine

import kotlin.math.abs

/** Everything the generator needs. Times are minutes after midnight. */
data class GenInput(
    val scores: Map<Trait, Int>,
    val tags: Set<String>,
    val priorities: Set<Trait>,
    val mix: ModeMix,
    val intensity: Int,
    val stage: Stage,
    val availableMinutes: Int,
    val wake: Int,
    val sleep: Int,
    val workStart: Int,
    val workEnd: Int,
    val isWorkDay: Boolean,
    val epochDay: Long,
    val adaptation: Adaptation,
    /** Template ids the user removed or replaced recently; they are de-prioritised. */
    val avoid: Set<String> = emptySet(),
    /** Template ids already scheduled today (e.g. moved from yesterday). */
    val existing: Set<String> = emptySet(),
)

data class PlannedTask(val template: TaskTemplate, val slot: Slot, val time: Int, val minutes: Int)

/**
 * Builds a personal daily routine. Two people with the same mode get different routines because
 * scoring combines their trait gaps, tags, priorities, schedule, stage and recent check-ins.
 */
object RoutineGenerator {

    fun maxLevel(i: GenInput): Int {
        val stageCap = when (i.stage) {
            Stage.FOUNDATION -> 1
            Stage.TRANSFORMATION -> i.intensity
            Stage.MAINTENANCE -> minOf(2, i.intensity)
        }
        return minOf(stageCap + if (i.adaptation.kind == AdaptKind.PROGRESS) 1 else 0, i.adaptation.maxLevel, 3).coerceAtLeast(1)
    }

    fun budget(i: GenInput): Int {
        val stageFactor = when (i.stage) { Stage.FOUNDATION -> 0.7f; Stage.TRANSFORMATION -> 1f; Stage.MAINTENANCE -> 0.85f }
        return (i.availableMinutes * stageFactor * i.adaptation.loadFactor).toInt().coerceAtLeast(10)
    }

    fun maxTasks(i: GenInput): Int {
        val base = when (i.stage) { Stage.FOUNDATION -> 5; Stage.TRANSFORMATION -> 5 + i.intensity; Stage.MAINTENANCE -> 5 }
        return (base * i.adaptation.loadFactor).toInt().coerceIn(4, 9)
    }

    /** Deterministic per day and template, so a day's plan is stable but days vary. */
    private fun jitter(day: Long, id: String): Float {
        val h = (id.hashCode().toLong() * 31 + day * 1_000_003L)
        return (abs(h % 1000) / 1000f)
    }

    fun eligible(t: TaskTemplate, i: GenInput, maxLevel: Int): Boolean {
        if (t.level > maxLevel) return false
        if (t.requires.isNotEmpty() && t.requires.none { it in i.tags }) return false
        if (t.id in i.existing) return false
        if (i.adaptation.restorative && t.physical && t.level > 1) return false
        if (i.adaptation.restorative && t.category == Category.CHALLENGE) return false
        if (t.id == "cold_finish" && ("poor_sleep" in i.tags || "low_energy" in i.tags)) return false
        if (t.id == "intervals" && ("poor_sleep" in i.tags || i.adaptation.kind != AdaptKind.STEADY && i.adaptation.kind != AdaptKind.PROGRESS)) return false
        return true
    }

    fun score(t: TaskTemplate, i: GenInput): Float {
        val tw = i.mix.traitWeights()
        val need = (100 - (i.scores[t.trait] ?: 50)) / 100f
        var s = (tw[t.trait] ?: 0f) * 4f * (0.5f + need)
        s += need * 0.6f
        if (t.trait in i.priorities) s += 0.45f
        for ((m, w) in i.mix.weights) if (m in t.modes) s += 0.55f * w / i.mix.weights.values.sum().coerceAtLeast(0.01f)
        if (t.requires.isNotEmpty()) s += 0.6f
        when (i.stage) {
            Stage.FOUNDATION -> if (t.category in setOf(Category.SLEEP, Category.HABIT, Category.REGULATION, Category.REFLECTION)) s += 0.4f
            Stage.TRANSFORMATION -> if (t.level >= 2) s += 0.35f
            Stage.MAINTENANCE -> if (t.category in setOf(Category.REFLECTION, Category.REGULATION)) s += 0.2f
        }
        if (i.adaptation.restorative && t.category in setOf(Category.REGULATION, Category.SLEEP, Category.BREAK)) s += 0.8f
        if (i.adaptation.restorative && t.trait == Trait.RECOVERY) s += 0.5f
        if (t.id in i.avoid) s -= 1.2f
        if (!i.isWorkDay && t.category == Category.BREAK) s -= 0.3f
        s += jitter(i.epochDay, t.id) * 0.7f
        return s
    }

    fun slotStart(slot: Slot, i: GenInput): Int {
        val evening = if (i.isWorkDay) maxOf(i.workEnd + 30, 17 * 60) else 17 * 60
        return when (slot) {
            Slot.MORNING -> i.wake + 10
            Slot.AFTERNOON -> if (i.isWorkDay) maxOf(12 * 60 + 30, i.workStart + 180).coerceAtMost(i.workEnd - 30).coerceAtLeast(12 * 60) else 13 * 60
            Slot.EVENING -> evening.coerceAtMost(i.sleep - 120).coerceAtLeast(16 * 60)
            Slot.NIGHT -> (i.sleep - 45).coerceAtLeast(19 * 60)
        }
    }

    fun generate(i: GenInput): List<PlannedTask> {
        val lvl = maxLevel(i)
        var remaining = budget(i)
        val limit = maxTasks(i)
        val candidates = TaskLibrary.all.filter { eligible(it, i, lvl) }
            .map { it to score(it, i) }
            .sortedByDescending { it.second }
            .map { it.first }

        val chosen = mutableListOf<Pair<TaskTemplate, Slot>>()
        val perSlot = mutableMapOf<Slot, Int>()
        val perCategory = mutableMapOf<Category, Int>()

        fun fits(t: TaskTemplate, slot: Slot): Boolean {
            if (chosen.any { it.first.id == t.id }) return false
            if ((perSlot[slot] ?: 0) >= 3) return false
            if ((perCategory[t.category] ?: 0) >= 2) return false
            if (t.physical && chosen.count { it.first.physical } >= 1) return false
            // Long work-hour tasks only when the user isn't working, except focus blocks that fit work.
            if (i.isWorkDay && slot == Slot.AFTERNOON && t.minutes > 15 && t.category != Category.FOCUS && t.category != Category.BREAK) return false
            return true
        }

        fun add(t: TaskTemplate, slot: Slot) {
            chosen += t to slot
            perSlot[slot] = (perSlot[slot] ?: 0) + 1
            perCategory[t.category] = (perCategory[t.category] ?: 0) + 1
            remaining -= t.minutes
        }

        // 1) Guarantee one task in each part of the day, starting with sleep (the foundation).
        for (slot in listOf(Slot.NIGHT, Slot.MORNING, Slot.EVENING, Slot.AFTERNOON)) {
            val pick = candidates.firstOrNull { slot in it.slots && fits(it, slot) && it.minutes <= remaining.coerceAtLeast(15) }
            if (pick != null) add(pick, slot)
        }
        // 2) Fill by score within the time budget.
        for (t in candidates) {
            if (chosen.size >= limit) break
            if (t.minutes > remaining) continue
            val slot = t.slots.sortedBy { perSlot[it] ?: 0 }.firstOrNull { fits(t, it) } ?: continue
            add(t, slot)
        }

        // 3) Assign clock times inside each slot.
        val out = mutableListOf<PlannedTask>()
        for (slot in Slot.entries) {
            var time = slotStart(slot, i)
            for ((t, _) in chosen.filter { it.second == slot }.sortedBy { it.first.category.ordinal }) {
                out += PlannedTask(t, slot, time, t.minutes)
                time += t.minutes.coerceAtLeast(5) + 5
            }
        }
        return out
    }

    /** Alternatives offered when the user taps Replace. */
    fun alternatives(current: TaskTemplate, i: GenInput, exclude: Set<String>): List<TaskTemplate> {
        val lvl = maxLevel(i).coerceAtLeast(current.level)
        return TaskLibrary.all
            .filter { it.id != current.id && it.id !in exclude && eligible(it, i.copy(existing = emptySet()), lvl) }
            .filter { it.trait == current.trait || it.category == current.category || current.slots.any { s -> s in it.slots } }
            .sortedByDescending { score(it, i) + (if (it.trait == current.trait) 0.8f else 0f) }
            .take(6)
    }
}
