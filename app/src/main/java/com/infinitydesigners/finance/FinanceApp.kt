package com.infinitydesigners.finance

import android.app.Application
import com.infinitydesigners.finance.data.AppDatabase
import com.infinitydesigners.finance.data.FinanceRepository
import com.infinitydesigners.finance.notify.Notifier
import com.infinitydesigners.finance.notify.Scheduler
import com.infinitydesigners.finance.security.SecureStore

class FinanceApp : Application() {
    lateinit var repo: FinanceRepository
        private set
    lateinit var secure: SecureStore
        private set

    override fun onCreate() {
        super.onCreate()
        repo = FinanceRepository(this, AppDatabase.get(this))
        secure = SecureStore(this)
        Notifier.createChannels(this)
        Scheduler.schedule(this)
    }
}
