package com.example.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.example.data.model.AppLanguage
import java.util.Locale

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.UK }

fun AppLanguage.toLocale(): Locale = when (this) {
    AppLanguage.UK -> Locale.forLanguageTag("uk-UA")
    AppLanguage.RU -> Locale.forLanguageTag("ru-RU")
    AppLanguage.EN -> Locale.forLanguageTag("en-US")
}

@Composable
fun tr(uk: String, ru: String, en: String): String = when (LocalAppLanguage.current) {
    AppLanguage.UK -> uk
    AppLanguage.RU -> ru
    AppLanguage.EN -> en
}
