// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client

import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Prawdziwy serwer HomeBox (0.27+) dla testów ekranów – NIE serwer z prawdziwym inwentarzem.
 *
 * Adres z argumentu `homeboxUrl` (domyślnie `http://10.0.2.2:7745` = komputer, na którym działa
 * emulator; ustawione w app/build.gradle.kts). Serwer musi mieć włączoną rejestrację
 * (konto testowe zakłada się samo, zob. [account]).
 */
object TestServer {
    val url: String = InstrumentationRegistry.getArguments().getString("homeboxUrl") ?: "http://10.0.2.2:7745"

    data class Account(val name: String, val email: String, val password: String)

    /** Czeka, aż serwer odpowie (np. po ponownym włączeniu sieci w emulatorze). */
    fun awaitReachable(timeoutMs: Long = 60_000) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val ok = runCatching { request("GET", "api/v1/status").first == 200 }.getOrDefault(false)
            if (ok) return
            check(System.currentTimeMillis() < deadline) { "Serwer $url nie odpowiada – czy jest uruchomiony?" }
            Thread.sleep(1_000)
        }
    }

    /**
     * Konto testowe – zakładane przy pierwszym teście, potem używane ponownie (serwer ogranicza
     * liczbę rejestracji na minutę). Przedmioty z testów mają unikalne nazwy, więc się nie mylą.
     * To konto wyłącznie na serwer testowy – nie uruchamiaj testów na serwerze z prawdziwymi danymi.
     */
    fun account(): Account {
        val account = Account(name = "UI Test", email = "uitest@example.com", password = "UiTest-pass-1")
        if (canLogIn(account)) return account
        val body = JSONObject()
            .put("name", account.name)
            .put("email", account.email)
            .put("password", account.password)
            .put("token", "")
        val (code, text) = withRateLimitRetry { request("POST", "api/v1/users/register", body = body.toString()) }
        check(code in 200..299) { "Rejestracja konta testowego nie powiodła się ($code): $text" }
        return account
    }

    private fun canLogIn(account: Account): Boolean = login(account).first == 200

    private fun login(account: Account): Pair<Int, String> {
        val body = JSONObject().put("username", account.email).put("password", account.password).put("stayLoggedIn", false)
        return withRateLimitRetry { request("POST", "api/v1/users/login", body = body.toString()) }
    }

    /** HomeBox odpowiada 429, gdy logowań/rejestracji jest za dużo – wtedy czekamy i ponawiamy. */
    private fun withRateLimitRetry(call: () -> Pair<Int, String>): Pair<Int, String> {
        repeat(12) {
            val result = call()
            if (result.first != 429) return result
            Thread.sleep(5_000)
        }
        return call()
    }

    /** Token konta (z prefiksem „Bearer ”) – do sprawdzania stanu serwera po działaniach w aplikacji. */
    fun token(account: Account): String {
        val (code, text) = login(account)
        check(code == 200) { "Logowanie przez API nie powiodło się ($code): $text" }
        return JSONObject(text).getString("token")
    }

    /** Nowy klucz API konta (`hb_…`) – serwer pokazuje go tylko raz. */
    fun newApiKey(account: Account): String {
        val (code, text) = request("POST", "api/v1/users/self/api-keys", body = JSONObject().put("name", "ui-test").toString(), token = token(account))
        check(code in 200..299) { "Klucz API: $code" }
        return JSONObject(text).getString("token")
    }

    /** Nazwy przedmiotów konta pasujących do [query] (tak jak wyszukiwarka HomeBox). */
    fun itemNames(account: Account, query: String): List<String> {
        return items(token(account), query).map { it.getString("name") }
    }

    fun quantity(token: String, name: String): Double? =
        items(token, name).singleOrNull { it.getString("name") == name }?.getDouble("quantity")

    private fun items(token: String, query: String): List<JSONObject> {
        val q = URLEncoder.encode(query, "UTF-8")
        val (code, text) = request("GET", "api/v1/entities?page=1&pageSize=50&q=$q", token = token)
        check(code == 200) { "Lista przedmiotów: $code $text" }
        val items = JSONObject(text).getJSONArray("items")
        return (0 until items.length()).map { items.getJSONObject(it) }
    }

    private fun request(method: String, path: String, body: String? = null, token: String? = null): Pair<Int, String> {
        val conn = URL(url.trimEnd('/') + "/" + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = 10_000
            conn.readTimeout = 20_000
            // HomeBox odrzuca „application/json; charset=utf-8”.
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            token?.let { conn.setRequestProperty("Authorization", it) }
            if (body != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = conn.responseCode
            val stream = if (code >= 400) conn.errorStream else conn.inputStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            return code to text
        } finally {
            conn.disconnect()
        }
    }
}
