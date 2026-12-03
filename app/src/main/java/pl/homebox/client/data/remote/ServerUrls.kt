// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Narzędzia do adresów serwera. */
object ServerUrls {

    /**
     * Adres zastępczy używany przez Retrofit i Coil. Domena ".invalid" nigdy nie
     * istnieje, więc zapytanie nie wyjdzie poza aplikację bez podmiany adresu.
     */
    const val PLACEHOLDER_HOST = "homebox.invalid"
    const val PLACEHOLDER_BASE = "http://$PLACEHOLDER_HOST/"

    /** Adres zdjęcia/załącznika (przechodzi przez podmianę adresu i dodanie tokena). */
    fun attachmentUrl(entityId: String, attachmentId: String): String =
        "${PLACEHOLDER_BASE}api/v1/entities/$entityId/attachments/$attachmentId"

    /**
     * Zamienia to, co wpisał użytkownik, na poprawny adres bazowy zakończony "/".
     *
     * Przykłady:
     *  "192.168.1.10:3100"              -> http://192.168.1.10:3100/
     *  "box.example.com"                 -> https://box.example.com/
     *  "https://box.example.com/api/v1"  -> https://box.example.com/
     *  "http://nas.lan/homebox/#/items"  -> http://nas.lan/homebox/
     *
     * Zwraca null, gdy tekstu nie da się zinterpretować jako adres.
     */
    fun normalize(input: String): HttpUrl? {
        var text = input.trim()
        if (text.isEmpty()) return null
        text = text.substringBefore('#').substringBefore('?')
        if (!text.contains("://")) {
            val hostPart = text.substringBefore('/').substringBefore(':')
            val scheme = if (looksLocal(hostPart) || text.substringBefore('/').contains(':')) "http" else "https"
            text = "$scheme://$text"
        }
        val parsed = text.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null

        // Usuń ewentualne "/api/v1/..." oraz ścieżki stron frontendu wklejone przez użytkownika.
        val segments = parsed.pathSegments.filter { it.isNotEmpty() }.toMutableList()
        val apiIndex = segments.indexOf("api")
        if (apiIndex >= 0) {
            while (segments.size > apiIndex) segments.removeAt(segments.lastIndex)
        }
        val frontendRoutes = setOf("home", "items", "item", "locations", "location", "tags", "tag", "a", "assets", "login", "profile", "search")
        val routeIndex = segments.indexOfFirst { it in frontendRoutes }
        if (routeIndex >= 0) {
            while (segments.size > routeIndex) segments.removeAt(segments.lastIndex)
        }

        val path = if (segments.isEmpty()) "/" else "/" + segments.joinToString("/") + "/"
        return parsed.newBuilder().encodedPath(path).query(null).fragment(null).build()
    }

    /** Czy host wygląda na adres w sieci lokalnej (IP prywatne, .local, .lan itd.). */
    fun looksLocal(host: String): Boolean {
        val h = host.lowercase()
        if (h == "localhost" || h.endsWith(".local") || h.endsWith(".lan") || h.endsWith(".home") || h.endsWith(".internal")) return true
        val parts = h.split('.')
        if (parts.size != 4 || parts.any { it.toIntOrNull() == null }) return false
        val (a, b) = parts[0].toInt() to parts[1].toInt()
        return a == 10 || a == 127 || (a == 192 && b == 168) || (a == 172 && b in 16..31) || (a == 100 && b in 64..127)
    }

    /** true, gdy adres zewnętrzny (nie lokalny) używa nieszyfrowanego HTTP. */
    fun isInsecurePublic(url: HttpUrl): Boolean = !url.isHttps && !looksLocal(url.host)

    /**
     * Przenosi zapytanie z adresu zastępczego na prawdziwy serwer,
     * zachowując ścieżkę i parametry.
     */
    fun rewrite(original: HttpUrl, base: HttpUrl): HttpUrl {
        val relativePath = original.encodedPath.removePrefix("/")
        return base.newBuilder()
            .encodedPath(base.encodedPath + relativePath)
            .encodedQuery(original.encodedQuery)
            .build()
    }
}
