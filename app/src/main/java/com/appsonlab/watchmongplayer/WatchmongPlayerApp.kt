package com.appsonlab.watchmongplayer

import android.app.Application
import com.appsonlab.watchmongplayer.data.metadata.WatchmongFeedRepository

class WatchmongPlayerApp : Application() {
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        com.appsonlab.watchmongplayer.i18n.AppLanguage.refresh(this)
    }

    override fun onCreate() {
        super.onCreate()
        com.appsonlab.watchmongplayer.i18n.AppLanguage.initialize(this)
        WatchmongFeedRepository.enablePublicBrowser(this)
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val name = thread.name.orEmpty()
            val stackText = throwable.stackTraceToString()
            if (name.contains("Packet Reader", true) || stackText.contains("com.hierynomus.smbj")) {
                android.util.Log.e("WatchmongSMB", "Caught SMBJ background thread error", throwable)
            } else {
                prevHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
