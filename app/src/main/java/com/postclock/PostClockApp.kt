package com.postclock

import android.app.Application
import com.postclock.alarm.Notifier
import com.postclock.alarm.RefillWorker

class PostClockApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        RefillWorker.schedulePeriodic(this)
    }
}
