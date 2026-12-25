package com.appsonlab.watchmongplayer.i18n

import android.app.Activity
import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import android.os.LocaleList
import androidx.annotation.StringRes
import java.util.Locale

internal object AppLanguage {
    private const val PREFS = "interface_language"
    private const val KEY = "language_tag"

    @Volatile private var current: Resources? = null
    val locale: Locale get() = current?.configuration?.locales?.get(0) ?: Locale.KOREAN
    val isEnglish: Boolean get() = locale.language == "en"

    private fun storedTag(context: Context): String? {
        if (Build.VERSION.SDK_INT >= 33) {
            val locales = context.getSystemService(LocaleManager::class.java).applicationLocales
            return if (locales.isEmpty) null else locales[0].language
        }
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
    }

    private fun configured(base: Context, tag: String?): Context {
        val config = base.resources.configuration
        val language = tag ?: config.locales[0].language
        val supported = if (language == "en") "en" else "ko"
        if (config.locales[0].language == supported) return base
        return base.createConfigurationContext(Configuration(config).apply {
            setLocales(LocaleList.forLanguageTags(supported))
        })
    }

    fun attach(base: Context): Context = configured(base, storedTag(base))

    fun initialize(app: Context) {
        if (Build.VERSION.SDK_INT >= 33) {
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            prefs.getString(KEY, null)?.let { previous ->
                val manager = app.getSystemService(LocaleManager::class.java)
                if (manager.applicationLocales.isEmpty) {
                    manager.applicationLocales = LocaleList.forLanguageTags(previous)
                }
                prefs.edit().remove(KEY).apply()
            }
        }
        refresh(app)
    }

    fun refresh(app: Context) {
        current = attach(app).resources
    }

    fun select(activity: Activity, tag: String) {
        require(tag == "ko" || tag == "en")
        val app = activity.applicationContext
        if (storedTag(app) == tag) return
        if (Build.VERSION.SDK_INT >= 33) {
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
            // Android recreates activities for the new locale.
        } else {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).apply()
            activity.recreate()
        }
        current = configured(app, tag).resources
    }

    fun text(@StringRes id: Int, vararg arguments: Any?): String {
        val res = checkNotNull(current) { "App language resources are not initialized" }
        return if (arguments.isEmpty()) res.getString(id) else res.getString(id, *arguments)
    }
}

internal fun appText(@StringRes id: Int, vararg arguments: Any?): String =
    AppLanguage.text(id, *arguments)
