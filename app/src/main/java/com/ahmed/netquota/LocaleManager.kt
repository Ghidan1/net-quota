package com.ahmed.netquota

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** In-app language: "ar" or "en", persisted. Fresh installs follow device language. */
object LocaleManager {
    private const val PREFS = "netquota_prefs"
    private const val KEY_LANGUAGE = "language"

    fun currentLanguage(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.getString(KEY_LANGUAGE, null)?.let { return it }
        val resolved = if (Locale.getDefault().language == "ar") "ar" else "en"
        prefs.edit().putString(KEY_LANGUAGE, resolved).apply()
        return resolved
    }

    fun setLanguage(context: Context, language: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_LANGUAGE, language).apply()
    }

    fun wrap(context: Context): Context {
        val locale = Locale(currentLanguage(context))
        Locale.setDefault(locale)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLayoutDirection(locale)
        return context.createConfigurationContext(config)
    }
}
