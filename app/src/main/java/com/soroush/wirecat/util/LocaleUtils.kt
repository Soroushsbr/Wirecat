package com.soroush.wirecat.util

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

object LocaleUtils {

    const val LANGUAGE_ENGLISH = "en"
    const val LANGUAGE_PERSIAN = "fa"
    const val LANGUAGE_INDONESIAN = "id"
    const val LANGUAGE_SPANISH = "es"
    const val LANGUAGE_CHINESE_SIMPLIFIED = "zh-CN"
    const val LANGUAGE_ARABIC = "ar"
    const val LANGUAGE_PORTUGUESE_BRAZIL = "pt-BR"
    const val LANGUAGE_RUSSIAN = "ru"
    const val LANGUAGE_FRENCH = "fr"
    const val LANGUAGE_GERMAN = "de"
    const val LANGUAGE_HINDI = "hi"
    const val LANGUAGE_JAPANESE = "ja"

    val supportedLanguageTags = listOf(
        LANGUAGE_ENGLISH,
        LANGUAGE_PERSIAN,
        LANGUAGE_INDONESIAN,
        LANGUAGE_SPANISH,
        LANGUAGE_CHINESE_SIMPLIFIED,
        LANGUAGE_ARABIC,
        LANGUAGE_PORTUGUESE_BRAZIL,
        LANGUAGE_RUSSIAN,
        LANGUAGE_FRENCH,
        LANGUAGE_GERMAN,
        LANGUAGE_HINDI,
        LANGUAGE_JAPANESE
    )

    fun currentLanguageTag(context: Context): String {
        val locale = AppCompatDelegate.getApplicationLocales()[0]
            ?: context.resources.configuration.locales[0]
        return normalizeLanguageTag(locale.toLanguageTag())
    }

    // recreates the current activity automatically - don't call recreate() again after this
    fun setLanguage(languageTag: String) {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(languageTag))
    }

    private fun normalizeLanguageTag(rawTag: String): String {
        val language = rawTag.substringBefore('-').lowercase(Locale.ROOT).let {
            if (it == "in") LANGUAGE_INDONESIAN else it
        }
        return when (language) {
            "zh" -> LANGUAGE_CHINESE_SIMPLIFIED
            "pt" -> LANGUAGE_PORTUGUESE_BRAZIL
            else -> supportedLanguageTags.firstOrNull {
                it.substringBefore('-').lowercase(Locale.ROOT) == language
            } ?: LANGUAGE_ENGLISH
        }
    }
}
