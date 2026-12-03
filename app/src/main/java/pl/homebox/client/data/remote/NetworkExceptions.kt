// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import pl.homebox.client.util.str
import pl.homebox.client.R
import java.io.IOException

/** Nie wpisano żadnego adresu serwera. */
class NoServerConfiguredException : IOException(str(R.string.error_no_server_short))

/** Żaden z adresów nie odpowiedział – zawiera błędy z każdej próby. */
class AllServersFailedException(
    val failures: List<Pair<ServerCandidate, IOException>>,
) : IOException(str(R.string.error_no_server_responds), failures.lastOrNull()?.second) {
    /** Najbardziej „mówiący” błąd (z ostatniej próby). */
    val lastError: IOException? get() = failures.lastOrNull()?.second
}

/** Sesja wygasła, a ponowne zalogowanie się nie udało (lub hasło nie jest zapamiętane). */
class SessionExpiredException : IOException(str(R.string.error_session_expired_short))
