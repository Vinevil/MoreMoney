package com.moremoney.app

import android.app.Application
import com.moremoney.app.platform.RecurringPostingWorker
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MoreMoneyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        RecurringPostingWorker.schedule(this)
    }
}
