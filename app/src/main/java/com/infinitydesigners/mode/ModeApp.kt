package com.infinitydesigners.mode

import android.app.Application
import com.infinitydesigners.mode.data.ModeDatabase
import com.infinitydesigners.mode.data.Repository
import com.infinitydesigners.mode.notify.Notifier
import com.infinitydesigners.mode.notify.Scheduler
import com.infinitydesigners.mode.security.SecureStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class ModeApp : Application() {
    val secure by lazy { SecureStore(this) }
    val db by lazy { ModeDatabase.open(this, secure) }
    val repo by lazy { Repository(db) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        Scheduler.schedule(this)
        scope.launch {
            try { repo.prune() } catch (_: Exception) { }
        }
    }
}
