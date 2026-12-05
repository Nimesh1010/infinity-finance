package com.infinitydesigners.mode.data

import androidx.room.withTransaction
import com.infinitydesigners.mode.engine.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

object Clock {
    fun zone(): ZoneId = ZoneId.systemDefault()
    fun today(): LocalDate = LocalDate.now(zone())
    fun todayEpoch(): Long = today().toEpochDay()
    fun nowMinutes(): Int = LocalTime.now(zone()).let { it.hour * 60 + it.minute }
    fun now(): Long = System.currentTimeMillis()
    fun weekStart(day: Long): Long = LocalDate.ofEpochDay(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay()
}

data class ProgramState(
    val program: ProgramEntity,
    val mix: ModeMix,
    val dayIndex: Int,
    val stage: Stage,
) {
    val dayNumber get() = dayIndex + 1
    val complete get() = dayIndex >= program.durationDays
    val progress get() = (dayIndex.toFloat() / program.durationDays).coerceIn(0f, 1f)
}

data class HabitDay(val done: Int, val slips: Int, val urges: Int, val resisted: Int)

data class HabitStats(
    val habit: HabitEntity,
    val today: HabitDay,
    val metToday: Boolean,
    val last7Met: Int,
    val weekMet: Int,
    val consistency30: Int,
    val days: Map<Long, Boolean>,
)

class Repository(val db: ModeDatabase) {
    val dao = db.dao()

    // ---------------- Settings ----------------
    val settingsFlow: Flow<Settings> = dao.settingsFlow().map { l -> Settings(l.associate { it.key to it.value }) }
    suspend fun settings(): Settings = Settings(dao.settings().associate { it.key to it.value })
    suspend fun put(key: String, value: String) = dao.putSetting(SettingEntity(key, value))
    suspend fun put(key: String, value: Boolean) = put(key, if (value) "1" else "0")
    suspend fun put(key: String, value: Int) = put(key, value.toString())
    suspend fun putAll(m: Map<String, String>) = dao.putSettings(m.map { SettingEntity(it.key, it.value) })

    // ---------------- Assessment & profile ----------------
    suspend fun saveAssessment(answers: Answers, kind: String): Profile {
        val p = Assessment.profile(answers)
        dao.insertAssessment(
            AssessmentEntity(
                createdAt = Clock.now(), kind = kind, answersJson = answers.toJson(),
                scores = TraitCodec.encode(p.scores), tags = p.tags.joinToString(","),
            )
        )
        putAll(
            mapOf(
                Settings.K.TAGS to p.tags.joinToString(","),
                Settings.K.PRIORITIES to p.priorities.joinToString(",") { it.name },
                Settings.K.WEAKNESS to answers.text("weakness"),
            )
        )
        return p
    }

    /** Current profile: latest assessment scores with the latest tags/priorities. */
    suspend fun profile(): Profile? {
        val a = dao.assessments().lastOrNull() ?: return null
        val s = settings()
        return Assessment.build(TraitCodec.decode(a.scores), s.tags, s.priorities.mapNotNull { Trait.of(it) }.toSet())
    }

    // ---------------- Programmes ----------------
    fun stateOf(p: ProgramEntity, today: Long = Clock.todayEpoch()): ProgramState {
        val idx = (p.accumulatedDays + (today - p.resumedEpochDay)).toInt().coerceAtLeast(0)
        return ProgramState(p, ModeMix.decode(p.modes), idx, Program.stageFor(idx, p.durationDays))
    }

    val programStateFlow: Flow<ProgramState?> = dao.activeProgramFlow().map { it?.let { p -> stateOf(p) } }

    suspend fun programState(): ProgramState? = dao.activeProgram()?.let { stateOf(it) }

    /**
     * Switches direction without losing history. The current programme is paused (its day count kept),
     * and a previously paused programme with the same modes is resumed if one exists.
     */
    suspend fun startProgram(mix: ModeMix, intensity: Int, duration: Int, resumeIfPossible: Boolean = true) {
        val today = Clock.todayEpoch()
        db.withTransaction {
            dao.activeProgram()?.let { cur ->
                val days = (cur.accumulatedDays + (today - cur.resumedEpochDay)).toInt().coerceAtLeast(0)
                dao.updateProgram(cur.copy(status = "PAUSED", accumulatedDays = days, resumedEpochDay = today))
            }
            val key = mix.encode()
            val previous = if (resumeIfPossible) dao.programs().firstOrNull { it.status == "PAUSED" && ModeMix.decode(it.modes).weights.keys == mix.weights.keys } else null
            if (previous != null) {
                dao.updateProgram(previous.copy(status = "ACTIVE", modes = key, intensity = intensity, durationDays = duration, resumedEpochDay = today))
            } else {
                dao.insertProgram(ProgramEntity(modes = key, intensity = intensity, durationDays = duration, createdAt = Clock.now(), status = "ACTIVE", resumedEpochDay = today))
            }
        }
        regenerate(today)
    }

    suspend fun updateProgramSettings(intensity: Int, duration: Int) {
        val p = dao.activeProgram() ?: return
        dao.updateProgram(p.copy(intensity = intensity, durationDays = duration))
        regenerate(Clock.todayEpoch())
    }

    /** Starts the same direction again from day 1 (history is kept). */
    suspend fun restartProgram() {
        val p = dao.activeProgram() ?: return
        dao.updateProgram(p.copy(status = "ENDED"))
        dao.insertProgram(p.copy(id = 0, createdAt = Clock.now(), status = "ACTIVE", accumulatedDays = 0, resumedEpochDay = Clock.todayEpoch()))
        regenerate(Clock.todayEpoch())
    }

    // ---------------- Routine generation ----------------
    private fun genKey(day: Long) = "gen_$day"

    suspend fun avoidSet(): Set<String> = settings().get(Settings.K.AVOID)?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: emptySet()

    private suspend fun addAvoid(id: String) {
        val list = (avoidSet().toList() + id).takeLast(12)
        put(Settings.K.AVOID, list.joinToString(","))
    }

    suspend fun genInput(day: Long, state: ProgramState, s: Settings, insight: Insight?): GenInput {
        val profile = profile()
        val dow = LocalDate.ofEpochDay(day).dayOfWeek.value
        val existing = dao.tasksForDay(day).map { it.templateId }.toSet()
        return GenInput(
            scores = profile?.scores ?: Trait.entries.associateWith { 50 },
            tags = s.tags,
            priorities = s.priorities.mapNotNull { Trait.of(it) }.toSet(),
            mix = state.mix,
            intensity = state.program.intensity,
            stage = state.stage,
            availableMinutes = s.available,
            wake = s.wake, sleep = if (s.sleep < s.wake) s.sleep + 1440 else s.sleep,
            workStart = s.workStart, workEnd = s.workEnd,
            isWorkDay = dow in s.workDays,
            epochDay = day,
            adaptation = insight?.adaptation ?: Adaptation.STEADY,
            avoid = avoidSet(),
            existing = existing,
        )
    }

    private val genLock = Mutex()

    /** Creates the day's routine once. Safe to call repeatedly and concurrently. */
    suspend fun ensureRoutine(day: Long = Clock.todayEpoch()) = genLock.withLock {
        val s = settings()
        if (!s.onboarded) return@withLock
        val state = programState() ?: return@withLock
        if (s.get(genKey(day)) == state.program.id.toString()) return@withLock
        generateInto(day, state, s)
    }

    /** Replaces pending generated tasks (completed and custom tasks are kept). */
    suspend fun regenerate(day: Long = Clock.todayEpoch()) = genLock.withLock {
        val s = settings()
        val state = programState() ?: return@withLock
        dao.deletePendingGenerated(day)
        generateInto(day, state, s)
    }

    private suspend fun generateInto(day: Long, state: ProgramState, s: Settings) {
        val insight = insight(day)
        val input = genInput(day, state, s, insight)
        val plan = RoutineGenerator.generate(input)
        dao.insertTasks(plan.map { p ->
            TaskEntity(
                epochDay = day, slot = p.slot.name, timeMinutes = p.time % 1440, templateId = p.template.id,
                title = p.template.title, what = p.template.what, why = p.template.why, how = p.template.how,
                minutes = p.minutes, trait = p.template.trait.name, category = p.template.category.name,
                tool = p.template.tool, programId = state.program.id,
            )
        })
        put(genKey(day), state.program.id.toString())
        put("adapt_$day", insight.adaptation.kind.name)
    }

    // ---------------- Insight / adaptation ----------------
    suspend fun insight(today: Long = Clock.todayEpoch()): Insight {
        val s = settings()
        val checks = dao.checkInsSince(today - 14)
        val signals = checks.groupBy { it.epochDay }.map { (d, l) ->
            Signal(
                d, l.map { it.mood }.average().toInt(), l.map { it.energy }.average().toInt(),
                l.map { it.sleep }.filter { it > 0 }.maxOrNull() ?: 0, l.map { it.stress }.average().toInt(),
                l.map { it.focus }.average().toInt(), l.map { it.motivation }.average().toInt(),
            )
        }.sortedBy { it.day }
        val tasks = dao.tasksBetween(today - 14, today)
        val completion = tasks.groupBy { it.epochDay }.map { (d, l) -> DayCompletion(d, l.count { it.status == "DONE" }, l.size) }
        val emotions = dao.emotionsSince(today - 7).flatMap { e ->
            Emotions.decode(e.emotions).map { (name, intensity) -> EmotionSignal(e.epochDay, Emotions.primaryOf(name)?.name ?: e.primaryEmotion, intensity) }
        }
        val state = programState()
        val reviewDue = run {
            val dow = LocalDate.ofEpochDay(today).dayOfWeek.value
            val last = dao.reviews().firstOrNull()
            val recent = last != null && last.timestamp > Clock.now() - 5L * 24 * 3600 * 1000
            !recent && (dow == s.weeklyDay || (last == null && (state?.dayIndex ?: 0) >= 6) || (last != null && last.timestamp < Clock.now() - 8L * 24 * 3600 * 1000))
        }
        return Recommender.engine.analyse(
            RecContext(signals, completion, emotions, today, state?.mix, state?.stage, s.adaptive, s.supportPrompts, reviewDue)
        )
    }

    // ---------------- Tasks ----------------
    suspend fun setTaskStatus(id: Long, status: String) {
        val t = dao.task(id) ?: return
        dao.updateTask(t.copy(status = status, completedAt = if (status == "DONE") Clock.now() else 0))
    }

    suspend fun completeTask(id: Long?) { if (id != null && id > 0) setTaskStatus(id, "DONE") }

    suspend fun reschedule(id: Long, day: Long, slot: Slot, time: Int) {
        val t = dao.task(id) ?: return
        dao.updateTask(t.copy(epochDay = day, slot = slot.name, timeMinutes = time, status = "PENDING"))
    }

    suspend fun replaceTask(id: Long, template: TaskTemplate) {
        val t = dao.task(id) ?: return
        if (!t.custom) addAvoid(t.templateId)
        dao.updateTask(
            t.copy(
                templateId = template.id, title = template.title, what = template.what, why = template.why, how = template.how,
                minutes = template.minutes, trait = template.trait.name, category = template.category.name, tool = template.tool,
                status = "PENDING", custom = false,
            )
        )
    }

    suspend fun updateTask(t: TaskEntity) = dao.updateTask(t)

    suspend fun deleteTask(t: TaskEntity) {
        if (!t.custom) addAvoid(t.templateId)
        dao.deleteTask(t)
    }

    suspend fun addCustomTask(day: Long, title: String, notes: String, slot: Slot, time: Int, minutes: Int, trait: Trait): Long =
        dao.insertTask(
            TaskEntity(
                epochDay = day, slot = slot.name, timeMinutes = time, templateId = "custom", title = title,
                what = notes.ifBlank { title }, why = "Added by you.", how = notes, minutes = minutes, trait = trait.name,
                category = Category.HABIT.name, tool = "", custom = true, programId = dao.activeProgram()?.id ?: 0,
            )
        )

    suspend fun alternativesFor(task: TaskEntity): List<TaskTemplate> {
        val state = programState() ?: return emptyList()
        val s = settings()
        val input = genInput(task.epochDay, state, s, insight(task.epochDay))
        val current = TaskLibrary.byId(task.templateId) ?: TaskLibrary.all.first { it.trait.name == task.trait }
        val exclude = dao.tasksForDay(task.epochDay).map { it.templateId }.toSet()
        return RoutineGenerator.alternatives(current, input, exclude)
    }

    // ---------------- Habits ----------------
    suspend fun saveHabit(h: HabitEntity): Long = if (h.id == 0L) dao.insertHabit(h) else { dao.updateHabit(h); h.id }

    suspend fun deleteHabit(id: Long) { dao.deleteHabitLogs(id); dao.deleteHabit(id) }

    suspend fun logHabit(habitId: Long, type: String, amount: Int = 1, trigger: String = "", note: String = "") {
        dao.insertHabitLog(HabitLogEntity(habitId = habitId, epochDay = Clock.todayEpoch(), timestamp = Clock.now(), type = type, amount = amount, trigger = trigger, note = note))
    }

    suspend fun undoLastHabitLog(habitId: Long, type: String) {
        val today = Clock.todayEpoch()
        dao.habitLogsSince(today).firstOrNull { it.habitId == habitId && it.type == type }?.let { dao.deleteHabitLog(it) }
    }

    // ---------------- Journal-type records ----------------
    suspend fun addCheckIn(c: CheckInEntity) {
        dao.insertCheckIn(c)
        // A new check-in may change today's adaptation; refresh pending tasks only on large swings.
        val i = insight(c.epochDay)
        val s = settings()
        val lastKind = s.get("adapt_${c.epochDay}")
        if (s.adaptive && lastKind != null && lastKind != i.adaptation.kind.name && i.adaptation.kind != AdaptKind.STEADY) regenerate(c.epochDay)
    }

    suspend fun addSession(tool: String, variant: String, seconds: Int) {
        if (seconds < 5) return
        dao.insertSession(SessionEntity(timestamp = Clock.now(), epochDay = Clock.todayEpoch(), tool = tool, variant = variant, seconds = seconds))
    }

    suspend fun addJournal(kind: String, prompt: String, body: String) =
        dao.insertJournal(JournalEntity(timestamp = Clock.now(), epochDay = Clock.todayEpoch(), kind = kind, prompt = prompt, body = body))

    /** Removes bookkeeping keys (sent reminders, generation markers) older than two weeks. */
    suspend fun prune() {
        val cutoff = Clock.todayEpoch() - 14
        for (e in dao.settings()) {
            val day = when {
                e.key.startsWith("sent_") -> e.key.removePrefix("sent_").substringBefore("_").toLongOrNull()
                e.key.startsWith("gen_") -> e.key.removePrefix("gen_").toLongOrNull()
                e.key.startsWith("adapt_") -> e.key.removePrefix("adapt_").toLongOrNull()
                else -> null
            } ?: continue
            if (day < cutoff) dao.deleteSetting(e.key)
        }
    }

    // ---------------- Danger zone ----------------
    suspend fun deleteAll() = withContext(Dispatchers.IO) { db.clearAllTables() }
}
