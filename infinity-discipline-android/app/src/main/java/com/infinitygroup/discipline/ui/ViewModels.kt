package com.infinitygroup.discipline.ui

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.infinitygroup.discipline.AppContainer
import com.infinitygroup.discipline.InfinityApp
import com.infinitygroup.discipline.core.GoalMath
import com.infinitygroup.discipline.core.TrackerType
import com.infinitygroup.discipline.core.Trigger
import com.infinitygroup.discipline.core.UrgeActivity
import com.infinitygroup.discipline.core.UrgeOutcome
import com.infinitygroup.discipline.data.Goal
import com.infinitygroup.discipline.data.Habit
import com.infinitygroup.discipline.data.HabitLog
import com.infinitygroup.discipline.data.HabitRuleVersion
import com.infinitygroup.discipline.data.NotificationPreference
import com.infinitygroup.discipline.data.RecoveryEvent
import com.infinitygroup.discipline.data.RecoveryTracker
import com.infinitygroup.discipline.data.RestoreError
import com.infinitygroup.discipline.data.RestoreException
import com.infinitygroup.discipline.data.Seed
import com.infinitygroup.discipline.data.Task
import com.infinitygroup.discipline.data.ThemeMode
import com.infinitygroup.discipline.data.UrgeSession
import com.infinitygroup.discipline.data.UserProfile
import com.infinitygroup.discipline.data.activateTracker
import com.infinitygroup.discipline.data.addDefaultHabit
import com.infinitygroup.discipline.data.pauseTracker
import com.infinitygroup.discipline.notify.Prompt
import com.infinitygroup.discipline.security.PinResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

/** Shared base: every screen reads the same live snapshot and writes through the repository. */
abstract class InfinityViewModel(protected val app: AppContainer) : ViewModel() {
    protected val repo = app.repository
    val snapshot = app.snapshot.state()

    protected fun <T> Flow<T>.state() = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    protected fun run(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}

@Composable
inline fun <reified T : ViewModel> infinityViewModel(crossinline create: (AppContainer) -> T): T {
    val container = (LocalContext.current.applicationContext as InfinityApp).container
    return viewModel(factory = viewModelFactory { initializer { create(container) } })
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModel(app: AppContainer) : InfinityViewModel(app) {
    /** Null follows today, so the screen moves on by itself at midnight. */
    val chosenDate = MutableStateFlow<LocalDate?>(null)
    val tasks = combine(repo.today, chosenDate) { today, chosen -> chosen ?: today }.flatMapLatest(repo.dao::tasks).state()

    fun choose(date: LocalDate, today: LocalDate) { chosenDate.value = date.takeIf { it != today } }

    fun record(habit: Habit, date: LocalDate, log: HabitLog?) = run { repo.record(habit.id, date, log) }

    fun addTask(title: String, date: LocalDate) = run {
        val count = repo.dao.taskCount(date)
        if (count < MAX_PRIORITIES && title.isNotBlank()) repo.dao.insertTask(Task(title = title.trim(), date = date, position = count))
    }

    fun toggle(task: Task) = run { repo.dao.updateTask(task.copy(completedAt = if (task.completedAt == null) Instant.now() else null)) }
    fun rename(task: Task, title: String) = run { if (title.isNotBlank()) repo.dao.updateTask(task.copy(title = title.trim())) }
    fun delete(task: Task) = run { repo.dao.deleteTask(task.id) }

    companion object { const val MAX_PRIORITIES = 3 }
}

class HabitsViewModel(app: AppContainer) : InfinityViewModel(app) {
    fun save(habit: Habit, rule: HabitRuleVersion, done: () -> Unit) = run {
        if (habit.id == 0L) repo.createHabit(habit, rule) else repo.updateHabit(habit, rule)
        app.reminders.scheduleAll()
        done()
    }

    fun archive(id: Long) = run { repo.archiveHabit(id); app.reminders.scheduleAll() }
    fun restore(id: Long) = run { repo.restoreHabit(id); app.reminders.scheduleAll() }
    fun delete(id: Long, done: () -> Unit) = run { app.reminders.cancelHabit(id); repo.deleteHabit(id); done() }
    fun move(ids: List<Long>, from: Int, to: Int) = run {
        if (to in ids.indices) repo.reorder(ids.toMutableList().apply { add(to, removeAt(from)) })
    }
    fun setWeights(weights: Map<Long, Int>, done: () -> Unit) = run { repo.setWeights(weights); done() }
}

class RecoveryViewModel(app: AppContainer) : InfinityViewModel(app) {
    fun activate(ctx: Context, type: TrackerType, name: String?, done: (Long) -> Unit) = run {
        done(repo.activateTracker(ctx, type, name ?: Seed.trackerName(ctx, type)))
    }

    fun pause(tracker: RecoveryTracker) = run { repo.pauseTracker(tracker) }
    fun save(tracker: RecoveryTracker, done: () -> Unit) = run { repo.dao.updateTracker(tracker); repo.awardBadges(); done() }
    fun delete(tracker: RecoveryTracker, done: () -> Unit) = run {
        tracker.linkedHabitId?.let { repo.archiveHabit(it) }
        repo.dao.deleteTracker(tracker.id)
        done()
    }

    fun confirm(tracker: RecoveryTracker, date: LocalDate, confirmed: Boolean) = run { repo.confirmTrackerDay(tracker, date, confirmed) }
    fun setback(event: RecoveryEvent, done: () -> Unit) = run { repo.recordSetback(event); done() }
    fun deleteEvent(event: RecoveryEvent) = run { repo.deleteEvent(event) }
}

class UrgeViewModel(app: AppContainer) : InfinityViewModel(app) {
    val open = repo.dao.openUrge().state()

    fun start(tracker: RecoveryTracker?, label: String, intensity: Int, trigger: Trigger?, timer: Boolean) = run {
        val now = Instant.now()
        val end = if (timer) now.plusSeconds(TIMER_SECONDS) else null
        repo.dao.insertUrge(
            UrgeSession(trackerId = tracker?.id, label = label, startedAt = now, initialIntensity = intensity, trigger = trigger, timerEndsAt = end)
        )
        end?.let(app.reminders::scheduleUrgeEnd)
    }

    fun choose(session: UrgeSession, activity: UrgeActivity) = run { repo.dao.updateUrge(session.copy(activity = activity)) }

    fun finish(session: UrgeSession, final: Int, managed: Boolean, done: () -> Unit) = run {
        app.reminders.cancelUrgeEnd()
        repo.dao.updateUrge(session.copy(finalIntensity = final, outcome = if (managed) UrgeOutcome.MANAGED else UrgeOutcome.NOT_MANAGED))
        done()
    }

    fun discard(session: UrgeSession, done: () -> Unit) = run {
        app.reminders.cancelUrgeEnd()
        repo.dao.deleteUrge(session.id)
        done()
    }

    companion object { const val TIMER_SECONDS = 600L }
}

data class GoalView(val goal: Goal, val value: Long, val progress: Float, val milestones: List<Long>)

@OptIn(ExperimentalCoroutinesApi::class)
class GoalsViewModel(app: AppContainer) : InfinityViewModel(app) {
    val goals = combine(repo.dao.goals(), repo.dao.milestones(), app.snapshot) { goals, milestones, _ ->
        val data = repo.goalData()
        goals.map { goal ->
            val value = repo.goalValue(goal, data)
            val progress = if (goal.completedAt != null) 1f else GoalMath.progress(goal.startValue, value, goal.targetValue)
            GoalView(goal, value, progress, milestones.filter { it.goalId == goal.id }.map { it.value })
        }
    }.state()

    fun save(goal: Goal, milestones: List<Long>, done: () -> Unit = {}) = run { repo.saveGoal(goal, milestones); done() }
    fun delete(id: Long, done: () -> Unit) = run { repo.dao.deleteGoal(id); done() }
}

class ProgressViewModel(app: AppContainer) : InfinityViewModel(app)

class SettingsViewModel(app: AppContainer) : InfinityViewModel(app) {
    val settings = app.settings.settings.state()
    val prompts = repo.dao.notificationPreferences().state()
    val message = MutableStateFlow<BackupMessage?>(null)

    enum class BackupMessage { WORKING, SAVED, SAVE_FAILED, NOT_A_BACKUP, WRONG_PASSWORD, NEWER_VERSION, UNREADABLE }

    fun setTheme(mode: ThemeMode) = run { app.settings.setTheme(mode) }
    fun setBiometric(on: Boolean) = run { app.settings.setBiometric(on) }
    fun setAutoLock(minutes: Int) = run { app.settings.setAutoLock(minutes) }
    fun setBlockScreenshots(on: Boolean) = run { app.settings.setBlockScreenshots(on) }
    fun setPin(pin: String, done: () -> Unit) = run { app.lock.setPin(pin); done() }
    fun removePin() = run { app.lock.removePin() }
    fun checkPin(pin: String, result: (PinResult) -> Unit) = run { result(app.lock.check(pin)) }
    fun expectReturn() = app.lock.expectReturn()

    fun saveProfile(profile: UserProfile, done: () -> Unit) = run { repo.dao.saveProfile(profile); app.reminders.scheduleAll(); done() }
    fun savePrompt(pref: NotificationPreference) = run { repo.dao.saveNotificationPreferences(listOf(pref)); app.reminders.scheduleAll() }

    fun export(uri: Uri, password: String) = run {
        message.value = BackupMessage.WORKING
        message.value = runCatching { app.backup.export(uri, password) }.fold({ BackupMessage.SAVED }, { BackupMessage.SAVE_FAILED })
    }

    fun restore(uri: Uri, password: String, done: () -> Unit) = run {
        message.value = BackupMessage.WORKING
        runCatching { app.reminders.cancelAll(); app.backup.restore(uri, password) }.fold({ done() }) { error ->
            app.reminders.scheduleAll()
            message.value = when ((error as? RestoreException)?.reason) {
                RestoreError.NOT_A_BACKUP -> BackupMessage.NOT_A_BACKUP
                RestoreError.WRONG_PASSWORD -> BackupMessage.WRONG_PASSWORD
                RestoreError.NEWER_VERSION -> BackupMessage.NEWER_VERSION
                else -> BackupMessage.UNREADABLE
            }
        }
    }

    fun eraseEverything(done: () -> Unit) = run { app.eraseEverything(); done() }
}

class OnboardingViewModel(app: AppContainer) : InfinityViewModel(app) {
    val settings = app.settings.settings.state()

    fun expectReturn() = app.lock.expectReturn()

    fun finish(
        ctx: Context, profile: UserProfile, habitKeys: Set<String>, trackers: Set<TrackerType>,
        cigarettes: String, cigaretteCostMinor: Long?, reminders: Boolean,
    ) = run {
        if (app.settings.now().onboarded) return@run
        val today = LocalDate.now()
        val saved = profile.copy(createdOn = today)
        repo.dao.saveProfile(saved)
        val withHabits = trackers.mapNotNull(Seed::habitKey)
        for (habit in Seed.habits(ctx, saved)) {
            if (habit.key in habitKeys && habit.key !in listOf("smoking", "pornography") || habit.key in withHabits) {
                if (repo.dao.habitsNow().none { it.systemKey == habit.key }) repo.addDefaultHabit(habit, today)
            }
        }
        for (type in trackers) {
            val id = repo.activateTracker(ctx, type)
            if (type == TrackerType.SMOKING) {
                val tracker = repo.dao.trackersNow().first { it.id == id }
                repo.dao.updateTracker(tracker.copy(baselinePerDay = cigarettes.toBigDecimalOrNull(), unitCostMinor = cigaretteCostMinor))
            }
        }
        repo.dao.saveNotificationPreferences(Prompt.defaults(saved, reminders))
        app.settings.setOnboarded(true)
        app.lock.unlock()
        app.reminders.scheduleAll()
    }
}
