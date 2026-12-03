// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.util

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat

/** Język aplikacji wybrany w ustawieniach. SYSTEM = jak w telefonie (domyślnie). */
enum class AppLanguage(val tag: String?) {
    SYSTEM(null),
    POLISH("pl"),
    ENGLISH("en");

    companion object {
        /** Aktualny wybór (zapamiętuje go system / AppCompat). */
        fun current(): AppLanguage {
            val tags = AppCompatDelegate.getApplicationLocales().toLanguageTags()
            return when {
                tags.isBlank() -> SYSTEM
                tags.startsWith("pl") -> POLISH
                tags.startsWith("en") -> ENGLISH
                else -> SYSTEM
            }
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
    private lateinit var app: Context

    /** Wybrany język (pusty = systemowy). Zapamiętany, bo odczyt z systemu to zapytanie IPC (Android 13+). */
    @Volatile private var tags: String? = null
    @Volatile private var cachedTags: String? = null
    @Volatile private var cached: Context? = null

    fun init(context: Context) {
        app = context.applicationContext
    }

    /** Odczytaj język ponownie (start ekranu – język mógł zostać zmieniony w ustawieniach systemu). */
    fun refresh(newTags: String? = null) {
        tags = newTags ?: AppCompatDelegate.getApplicationLocales().toLanguageTags()
    }

    fun context(): Context {
        val tags = tags ?: AppCompatDelegate.getApplicationLocales().toLanguageTags().also { tags = it }
        if (tags.isBlank()) return app
        cached?.takeIf { cachedTags == tags }?.let { return it }
        val config = Configuration(app.resources.configuration)
        config.setLocales(LocaleList.forLanguageTags(tags))
        return app.createConfigurationContext(config).also {
            cached = it
            cachedTags = tags
        }
    }
}

/** Język (locale) aplikacji – do formatowania dat. */
fun appLocale(): java.util.Locale = Texts.context().resources.configuration.locales[0]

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
fun str(@StringRes id: Int, vararg args: Any): String = Texts.context().getString(id, *args)

/** Odmiana przez liczbę (1 przedmiot, 2 przedmioty, 5 przedmiotów / 1 item, 2 items). */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any): String =
    Texts.context().resources.getQuantityString(id, count, *(if (args.isEmpty()) arrayOf<Any>(count) else args))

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
