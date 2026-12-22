package com.ipomanager.app

import android.app.Application
import com.ipomanager.app.platform.AppContainer

class IpoManagerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
