package com.spendwise.companion

import android.app.Application
import com.spendwise.companion.data.local.PreferencesManager

class SpendWiseApp : Application() {

    lateinit var preferencesManager: PreferencesManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        preferencesManager = PreferencesManager(this)
    }

    companion object {
        lateinit var instance: SpendWiseApp
            private set
    }
}
