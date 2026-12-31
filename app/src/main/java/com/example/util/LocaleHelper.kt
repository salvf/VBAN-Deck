package com.example.util

import android.content.Context
import android.content.ContextWrapper
import android.content.res.AssetManager
import android.content.res.Configuration
import android.content.res.Resources
import android.os.Build
import com.example.model.AppLanguage
import java.util.Locale

/**
 * Resolves the effective app locale:
 * - SYSTEM: uses the device's primary locale if it's Spanish ("es"); otherwise safely falls back to English ("en").
 * - ENGLISH / SPANISH: overrides explicitly regardless of device setting.
 */
object LocaleHelper {

    fun resolveLanguageTag(
        preference: AppLanguage,
        deviceLocale: Locale? = getSystemLocaleOrNull()
    ): String {
        return when (preference) {
            AppLanguage.ENGLISH -> "en"
            AppLanguage.SPANISH -> "es"
            AppLanguage.SYSTEM -> {
                val lang = deviceLocale?.language?.lowercase(Locale.ROOT).orEmpty()
                if (lang == "es") "es" else "en"
            }
        }
    }

    fun resolveLocale(
        preference: AppLanguage,
        deviceLocale: Locale? = getSystemLocaleOrNull()
    ): Locale = Locale.forLanguageTag(resolveLanguageTag(preference, deviceLocale))

    fun getSystemLocaleOrNull(): Locale? {
        return runCatching {
            val config = Resources.getSystem().configuration
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                if (!config.locales.isEmpty) config.locales.get(0) else null
            } else {
                @Suppress("DEPRECATION")
                config.locale
            }
        }.getOrNull()
    }

    /**
     * Returns a localized standalone Context suitable for ViewModel/Service string lookups.
     */
    fun createLocalizedContext(base: Context, preference: AppLanguage): Context {
        val locale = resolveLocale(preference)
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    /**
     * Wraps [base] in a [ContextWrapper] with localized [Resources] while preserving the
     * Activity ContextWrapper chain required by Compose owners such as
     * `LocalActivityResultRegistryOwner` and `LocalOnBackPressedDispatcherOwner`.
     */
    fun wrapLocalizedContext(base: Context, preference: AppLanguage): Context {
        val localizedResources = createLocalizedContext(base, preference).resources
        return object : ContextWrapper(base) {
            override fun getResources(): Resources = localizedResources
            override fun getAssets(): AssetManager = localizedResources.assets
        }
    }
}
