package com.clockapp

import android.app.Application
import android.content.Context
import com.clockapp.adhan.AdhanAlarmScheduler
import com.clockapp.adhan.AdhanTriggerGuard
import com.clockapp.audio.ClockAudioEngine
import com.clockapp.audio.Media3PlatformAudioAdapter
import com.clockapp.data.ClockSettingsRepository
import com.clockapp.data.DuaTextRepository
import com.clockapp.data.StreamCatalogRepository

class AppContainer(appContext: Context) {
    @Volatile
    var isForegroundActivityVisible: Boolean = false

    val settingsRepository = ClockSettingsRepository(appContext)
    val streamCatalogRepository = StreamCatalogRepository(appContext)
    val duaTextRepository = DuaTextRepository(appContext)
    val audioEngine = ClockAudioEngine(
        platform = Media3PlatformAudioAdapter(appContext),
        settings = settingsRepository.settingsFlow,
        catalog = streamCatalogRepository.catalog
    )
    val adhanAlarmScheduler = AdhanAlarmScheduler(appContext)
    val adhanTriggerGuard = AdhanTriggerGuard()
}

class ClockApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}
