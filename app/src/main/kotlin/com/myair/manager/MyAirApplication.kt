package com.myair.manager

import android.app.Application
import com.myair.manager.di.AppContainer

class MyAirApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
