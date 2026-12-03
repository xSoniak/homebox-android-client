// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.util

import java.text.Collator
import java.util.Locale

/** Porównywanie tekstu wg polskiego alfabetu (Ł po L, nie na końcu po Z). */
val PolishCollator: Collator = Collator.getInstance(Locale.forLanguageTag("pl-PL")).apply {
    strength = Collator.SECONDARY
}

/** Komparator „po nazwie” wg polskiego alfabetu. */
fun <T> polishOrderBy(selector: (T) -> String): Comparator<T> =
    Comparator { a, b -> PolishCollator.compare(selector(a), selector(b)) }
