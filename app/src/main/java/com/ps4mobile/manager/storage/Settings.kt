package com.ps4mobile.manager.storage

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

object Settings {
    fun setLanguage(tag: String) {
        require(tag in setOf("", "ar", "en"))
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
    }
}
