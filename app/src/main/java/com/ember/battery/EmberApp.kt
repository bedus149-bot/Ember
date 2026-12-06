package com.ember.battery

import android.app.Application
import com.ember.battery.service.Notifier

class EmberApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
    }
}
