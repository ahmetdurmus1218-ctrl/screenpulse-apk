package com.example.i18n

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.os.LocaleList
import java.util.Locale

/**
 * The app's own language choice ("" = follow the system), independent of the phone's
 * language. Applied by wrapping contexts: MainActivity (Compose stringResource) and [L10n]
 * (widgets, notifications, repository texts, which have no Activity).
 */
object AppLanguage {
    /** Offered languages: tag (resource qualifier language) to its own name. */
    val options: List<Pair<String, String>> = listOf(
        "" to "", // system default; label comes from R.string.language_system
        "tr" to "Türkçe",
        "en" to "English",
        "de" to "Deutsch",
        "fr" to "Français",
        "es" to "Español",
        "it" to "Italiano",
        "pt" to "Português",
        "ru" to "Русский",
        "uk" to "Українська",
        "pl" to "Polski",
        "nl" to "Nederlands",
        "ar" to "العربية",
        "hi" to "हिन्दी",
        "in" to "Bahasa Indonesia",
        "zh" to "中文 (简体)",
        "ja" to "日本語",
        "ko" to "한국어",
        "az" to "Azərbaycanca"
    )

    private const val PREFS = "app_language"
    private const val KEY = "tag"
    private val systemLocale: Locale = Locale.getDefault()

    fun get(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()

    fun set(context: Context, tag: String) {
        // commit(): the activity is recreated right after and reads it in attachBaseContext.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit()
        L10n.init(context.applicationContext)
    }

    fun locale(context: Context): Locale = when (val tag = get(context)) {
        "" -> systemLocale
        "zh" -> Locale.SIMPLIFIED_CHINESE
        else -> Locale(tag)
    }

    /** [base] with the chosen language applied (unchanged when following the system). */
    fun wrap(base: Context): Context {
        val locale = locale(base)
        Locale.setDefault(locale) // number/date formatting (String.format, SimpleDateFormat)
        if (get(base).isEmpty()) return base
        val config = Configuration(base.resources.configuration)
        config.setLocales(LocaleList(locale))
        config.setLayoutDirection(locale)
        return base.createConfigurationContext(config)
    }
}

/**
 * Localised text outside Compose (widgets, notifications, battery status strings). Uses
 * the app's chosen language; re-initialised when it changes.
 */
object L10n {
    @Volatile private var res: Resources? = null
    @Volatile private var app: Context? = null

    fun init(appContext: Context) {
        app = appContext.applicationContext
        res = AppLanguage.wrap(appContext).resources
    }

    /** For plain helpers with no Context at hand (e.g. formatTime); set up in Application.onCreate. */
    fun appContext(): Context = checkNotNull(app) { "L10n.init() not called" }

    fun resources(context: Context): Resources = res ?: AppLanguage.wrap(context.applicationContext).resources.also { res = it }

    fun s(context: Context, id: Int, vararg args: Any): String =
        if (args.isEmpty()) resources(context).getString(id) else resources(context).getString(id, *args)
}
