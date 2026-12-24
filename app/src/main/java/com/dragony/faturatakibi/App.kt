package com.dragony.faturatakibi

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.dragony.faturatakibi.alarm.Notifier
import com.dragony.faturatakibi.alarm.Scheduler
import com.dragony.faturatakibi.data.Settings
import com.dragony.faturatakibi.ui.ThemeManager

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        // Light / dark / pure black / pure white, before any activity is created
        ThemeManager.applyNightMode(this)
        val lang = Settings.language(this)
        if (lang.isNotBlank()) {
            AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(lang))
        }
        Notifier.ensureChannels(this)
        Scheduler.schedule(this)
    }
}
