// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.util

import android.app.Application
import android.content.res.Resources
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Język aplikacji wybrany w ustawieniach. SYSTEM = jak w telefonie (domyślnie). */
@ConsistentCopyVisibility
data class AppLanguage private constructor(val tag: String?) {
    val name: String get() {
        val locale = java.util.Locale.forLanguageTag(requireNotNull(tag))
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    companion object {
        val SYSTEM = AppLanguage(null)
        val available = pl.homebox.client.BuildConfig.LANGUAGE_TAGS.split(",")
            .map { AppLanguage(it) }.sortedBy { it.name }

        fun current(): AppLanguage {
            val locale = AppCompatDelegate.getApplicationLocales()[0] ?: return SYSTEM
            return available.find { it.tag == locale.toLanguageTag() }
                ?: available.find { it.tag == locale.language } ?: SYSTEM
        }

        /** Zmienia język całej aplikacji (ekran przerysowuje się sam). */
        fun apply(language: AppLanguage) {
            val locales = language.tag?.let { LocaleListCompat.forLanguageTags(it) } ?: LocaleListCompat.getEmptyLocaleList()
            Texts.refresh(language.tag.orEmpty())
            AppCompatDelegate.setApplicationLocales(locales)
        }
    }
}

/**
 * Teksty poza ekranami (ViewModele, komunikaty błędów, kolejka offline).
 * Ekrany używają stringResource(); tutaj – kontekst aplikacji w wybranym języku
 * (na Androidzie < 13 kontekst aplikacji sam nie zna języka wybranego w aplikacji).
 */
object Texts {
    private lateinit var app: Application

    /** Wybrany język (pusty = systemowy). Zapamiętany, bo odczyt z systemu to zapytanie IPC (Android 13+). */
    @Volatile private var tags: String? = null
    private var cached: Pair<String, Resources>? = null

    fun init(application: Application) {
        app = application
    }

    /** Odczytaj język ponownie (start ekranu – język mógł zostać zmieniony w ustawieniach systemu). */
    fun refresh(newTags: String? = null) {
        tags = newTags ?: AppCompatDelegate.getApplicationLocales().toLanguageTags()
    }

    @Synchronized
    fun resources(): Resources {
        val language = tags ?: AppCompatDelegate.getApplicationLocales().toLanguageTags().also { tags = it }
        if (language.isBlank()) return app.resources
        cached?.let { if (it.first == language) return it.second }
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(language))
        return app.createConfigurationContext(config).resources.also { cached = language to it }
    }
}

/** Język (locale) aplikacji – do formatowania dat. */
fun appLocale(): java.util.Locale = Texts.resources().configuration.locales[0]

/** Data i godzina w krótkim formacie języka aplikacji (np. 2.12.2026, 14:05 / 12/2/26, 2:05 PM). */
fun formatDateTime(instant: java.time.Instant): String =
    java.time.format.DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT)
        .withLocale(appLocale())
        .format(instant.atZone(java.time.ZoneId.systemDefault()))

/** Sama data w średnim formacie języka aplikacji (np. 2 gru 2026 / Dec 2, 2026). */
fun formatDate(instant: java.time.Instant): String =
    java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
        .withLocale(appLocale())
        .format(instant.atZone(java.time.ZoneId.systemDefault()))

/** Tekst z zasobów w języku aplikacji. */
fun str(@StringRes id: Int, vararg args: Any): String = Texts.resources().getString(id, *args)

/** Odmiana przez liczbę (1 przedmiot, 2 przedmioty, 5 przedmiotów / 1 item, 2 items). */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
    Texts.resources().getQuantityString(id, count, *(if (args.isEmpty()) arrayOf<Any>(count) else args))

/**
 * Kwota w walucie kolekcji w formacie języka aplikacji (np. 1 234,50 zł / PLN 1,234.50).
 * Nieznany kod waluty – liczba z kodem obok.
 */
fun formatMoney(amount: Double, currencyCode: String?): String {
    val locale = appLocale()
    val currency = currencyCode?.let { runCatching { java.util.Currency.getInstance(it.uppercase()) }.getOrNull() }
    return if (currency != null) {
        java.text.NumberFormat.getCurrencyInstance(locale).apply { this.currency = currency }.format(amount)
    } else {
        java.text.NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }.format(amount) + (currencyCode?.let { " $it" } ?: "")
    }
}
