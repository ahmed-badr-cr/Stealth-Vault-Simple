package com.stealth.vaultnotes

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import java.util.Locale

internal fun normalizeLanguageCode(raw: String?): String {
    val languageCode = raw?.trim()?.replace('_', '-')?.substringBefore('-')
    return if (languageCode.equals("ar", ignoreCase = true)) "ar" else "en"
}

/**
 * Stores the user's in-app language and applies its locale before Activity creation.
 * On first launch, the device language is used (Arabic when the device language is Arabic,
 * English otherwise). The initial choice is persisted, and an explicit user choice is preserved.
 */
object AppLanguage {
    const val ARABIC = "ar"
    const val ENGLISH = "en"

    private const val PREFERENCES_NAME = "app_language_preferences"
    private const val LANGUAGE_KEY = "selected_language"

    @Volatile
    private var cachedLanguage: String? = null

    fun getLanguage(context: Context): String {
        cachedLanguage?.let { return it }

        return synchronized(this) {
            cachedLanguage?.let { return@synchronized it }

            val preferences = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            val saved = preferences.getString(LANGUAGE_KEY, null)
            val language = if (saved == ARABIC || saved == ENGLISH) {
                saved
            } else {
                // minSdk is 26, so Configuration.locales is available on every supported device.
                val deviceLocale = context.resources.configuration.locales[0] ?: Locale.getDefault()
                normalizeLanguageCode(deviceLocale.language).also { detectedLanguage ->
                    // Persist first-run detection so later device-language changes do not
                    // override the user's established in-app language.
                    preferences.edit()
                        .putString(LANGUAGE_KEY, detectedLanguage)
                        .apply()
                }
            }

            cachedLanguage = language
            language
        }
    }

    fun text(context: Context, english: String, arabic: String): String =
        if (getLanguage(context) == ARABIC) arabic else english

    fun setLanguage(context: Context, language: String) {
        val normalized = normalizeLanguageCode(language)
        synchronized(this) {
            cachedLanguage = normalized
            context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(LANGUAGE_KEY, normalized)
                .apply()
        }
    }

    fun updateLauncherAlias(context: Context, language: String) {
        val packageManager = context.packageManager
        // Activity aliases are declared in the app namespace, which can differ
        // from applicationId/context.packageName. Resolve them from MainActivity.
        val activityPackage = MainActivity::class.java.name.substringBeforeLast('.')
        val arabicAlias = ComponentName(context, "$activityPackage.MainActivityArabic")
        val englishAlias = ComponentName(context, "$activityPackage.MainActivityEnglish")
        val useArabic = normalizeLanguageCode(language) == ARABIC

        val destinationAlias = if (useArabic) arabicAlias else englishAlias
        val currentAlias = if (useArabic) englishAlias else arabicAlias
        val destinationState = packageManager.getComponentEnabledSetting(destinationAlias)
        val currentState = packageManager.getComponentEnabledSetting(currentAlias)
        val destinationAlreadyEnabled =
            destinationState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED ||
                (destinationAlias == arabicAlias &&
                    destinationState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        val currentAlreadyDisabled =
            currentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED ||
                (currentAlias == englishAlias &&
                    currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)

        if (destinationAlreadyEnabled && currentAlreadyDisabled) return

        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PackageManager.DONT_KILL_APP or PackageManager.SYNCHRONOUS
        } else {
            PackageManager.DONT_KILL_APP
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                // Android 13+: update both launcher entries atomically.
                packageManager.setComponentEnabledSettings(
                    listOf(
                        PackageManager.ComponentEnabledSetting(
                            destinationAlias,
                            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                            flags
                        ),
                        PackageManager.ComponentEnabledSetting(
                            currentAlias,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            flags
                        )
                    )
                )
            } else {
                // Older Android versions: enable the destination before disabling
                // the previous entry.
                packageManager.setComponentEnabledSetting(
                    destinationAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    flags
                )
                packageManager.setComponentEnabledSetting(
                    currentAlias,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    flags
                )
            }

            Log.i(
                "AppLanguage",
                "Launcher alias updated: language=" + normalizeLanguageCode(language) +
                    ", Arabic=" + packageManager.getComponentEnabledSetting(arabicAlias) +
                    ", English=" + packageManager.getComponentEnabledSetting(englishAlias)
            )
        } catch (error: Exception) {
            // A launcher-label update must never crash or interrupt the notes app.
            Log.e("AppLanguage", "Could not update launcher alias for " + language, error)
        }
    }

    fun wrap(context: Context): Context {
        val locale = Locale.forLanguageTag(getLanguage(context))
        Locale.setDefault(locale)

        val configuration = Configuration(context.resources.configuration)
        configuration.setLocale(locale)
        configuration.setLayoutDirection(locale)

        return context.createConfigurationContext(configuration)
    }
}
