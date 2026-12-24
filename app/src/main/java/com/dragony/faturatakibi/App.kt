package com.dragony.faturatakibi

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.alarm.Scheduler
import com.dragony.faturatakibi.data.Settings

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val lang = Settings.language(this)
        if (lang.isNotBlank()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
        Notifier.ensureChannels(this)
        Scheduler.schedule(this)
    }
}
