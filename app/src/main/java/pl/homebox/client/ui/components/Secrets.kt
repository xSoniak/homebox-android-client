// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.ui.components

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString

/**
 * Ukrywa treść pola z hasłem / kluczem API przed usługami ułatwień dostępu.
 *
 * `OutlinedSecureTextField` maskuje tekst tylko na ekranie – usługi ułatwień dostępu (a więc każda
 * aplikacja z takim uprawnieniem, także złośliwa) dostawały wpisywane hasło jawnym tekstem. Zwykłe
 * pola hasła Androida (`EditText`) podają w tym miejscu same kropki; robimy tak samo. Zewnętrzny
 * modyfikator `semantics` ma pierwszeństwo przed tym, co ustawia samo pole.
 */
@Composable
fun Modifier.hideSecretFromAccessibility(state: TextFieldState): Modifier {
    // Odczyt w kompozycji – zmiana długości odświeża maskę.
    val masked = SECRET_MASK.repeat(state.text.length)
    return this.semantics { editableText = AnnotatedString(masked) }
}

private const val SECRET_MASK = "•"

/**
 * Kopiuje tajny tekst (kod zaproszenia, klucz) do schowka z oznaczeniem „poufne”: Android 13+
 * nie pokazuje go wtedy w podglądzie schowka, a klawiatury nie podpowiadają go w sugestiach.
 */
fun copySecretToClipboard(context: Context, label: String, text: String) {
    val clip = ClipData.newPlainText(label, text).apply {
        description.extras = PersistableBundle().apply {
            val key = if (Build.VERSION.SDK_INT >= 33) ClipDescription.EXTRA_IS_SENSITIVE else "android.content.extra.IS_SENSITIVE"
            putBoolean(key, true)
        }
    }
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)
}
