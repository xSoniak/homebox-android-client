// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.domain.model

import java.net.URLDecoder

/**
 * Kod zaproszenia do kolekcji HomeBox.
 *
 * Strona HomeBox przyjmuje zaproszenie w linku „https://serwer/?token=KOD” (formularz rejestracji
 * z wpisanym kodem; zalogowany użytkownik trafia na /home?token=KOD). Aplikacja przyjmuje zarówno
 * sam kod, jak i taki link – np. wklejony z komunikatora albo zeskanowany z kodu QR.
 */
object InviteCode {

    private val TOKEN_PARAM = Regex("[?&#]token=([^&#\\s]+)")
    /** Sam kod: litery, cyfry i znaki bezpieczne w adresie (serwer generuje ok. 26 znaków base32). */
    private val PLAIN = Regex("[A-Za-z0-9_\\-=]{6,128}")

    /** Kod z tekstu (sam kod albo link z „token=”); null – w tekście nie ma kodu. */
    fun extract(text: String?): String? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return null
        TOKEN_PARAM.find(t)?.let { m ->
            val value = runCatching { URLDecoder.decode(m.groupValues[1], Charsets.UTF_8) }.getOrDefault(m.groupValues[1])
            return value.takeIf { it.isNotBlank() }
        }
        return t.takeIf { PLAIN.matches(it) }
    }

    /** Czy tekst wygląda na link z zaproszeniem (do rozpoznania w skanerze). */
    fun isInviteLink(text: String): Boolean = TOKEN_PARAM.containsMatchIn(text.trim())

    /**
     * Link z zaproszeniem dla adresu serwera [baseUrl] (z końcowym „/” albo bez).
     * Otwarty w przeglądarce pokazuje formularz rejestracji HomeBox z wpisanym kodem.
     */
    fun link(baseUrl: String, token: String): String = baseUrl.trimEnd('/') + "/?token=" + token
}
