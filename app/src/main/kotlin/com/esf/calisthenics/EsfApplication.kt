package com.esf.calisthenics

import android.app.Application

class EsfApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        com.esf.calisthenics.core.domain.OpenEdition.on = BuildConfig.OPEN_EDITION
        container = AppContainer(this)
        container.outside.start()
    }
}
