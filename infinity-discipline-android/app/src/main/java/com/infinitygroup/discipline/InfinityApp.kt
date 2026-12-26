package com.infinitygroup.discipline

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.infinitygroup.discipline.data.BackupManager
import com.infinitygroup.discipline.data.InfinityDatabase
import com.infinitygroup.discipline.data.InfinityRepository
import com.infinitygroup.discipline.data.SettingsStore
import com.infinitygroup.discipline.data.Snapshot
import com.infinitygroup.discipline.notify.DailyWorker
import com.infinitygroup.discipline.notify.Notifier
import com.infinitygroup.discipline.notify.ReminderScheduler
import com.infinitygroup.discipline.security.AppLock
import com.infinitygroup.discipline.security.KeyVault
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.launch

/** Hand-wired dependencies: one instance of each, created on first use. */
class AppContainer(private val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings = SettingsStore(app)
    val vault = KeyVault(app)
    val lock = AppLock(settings, vault)

    /** Holds the failure when the encrypted database cannot be opened, so the UI can explain it. */
    private val opened = lazy { runCatching { InfinityDatabase.open(app).also { it.openHelper.writableDatabase } } }
    val openError: Throwable? get() = opened.value.exceptionOrNull()
    val db: InfinityDatabase get() = opened.value.getOrThrow()
    val repository by lazy { InfinityRepository(db) }
    val snapshot by lazy { Snapshot.flow(repository).shareIn(scope, SharingStarted.WhileSubscribed(5_000), replay = 1) }
    val backup by lazy { BackupManager(app, db, settings) }
    val reminders by lazy { ReminderScheduler(app, repository, settings) }

    /** Removes every record, setting, reminder and key from the device. */
    suspend fun eraseEverything() {
        if (opened.value.isSuccess) {
            reminders.cancelAll()
            db.close()
        }
        app.deleteDatabase(InfinityDatabase.FILE)
        vault.destroy()
        settings.clear()
    }
}

class InfinityApp : Application() {
    val container by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        DailyWorker.enqueue(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                container.scope.launch {
                    container.lock.onForeground()
                    if (container.openError == null && container.settings.now().onboarded) {
                        container.repository.catchUp()
                        container.reminders.scheduleAll()
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) = container.lock.onBackground()
        })
    }
}
