// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import pl.homebox.client.R
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.remote.AdminApi
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.ServerManager
import pl.homebox.client.data.remote.dto.InvitationCreateDto
import pl.homebox.client.data.remote.dto.RegisterRequestDto
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.domain.model.InviteCode
import pl.homebox.client.util.str
import retrofit2.HttpException
import java.io.IOException
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Błąd z czytelnym opisem dla użytkownika (rejestracja, zaproszenia). */
class AccountException(message: String) : IOException(message)

/** Utworzone zaproszenie: kod (widoczny tylko teraz) i link do udostępnienia. */
data class Invitation(
    val token: String,
    val link: String?,
    val uses: Int,
    val expiresAt: String,
    val collectionName: String,
)

/** Kolekcja, do której właśnie dołączono kodem. */
data class JoinedCollection(val id: String, val name: String, val switched: Boolean)

/**
 * Zakładanie kont i zaproszenia do kolekcji.
 *
 * HomeBox: nowe konto bez kodu dostaje własną kolekcję (o ile rejestracja jest włączona na serwerze);
 * z kodem zaproszenia dołącza do kolekcji zapraszającego (działa też przy wyłączonej rejestracji).
 * Zalogowany użytkownik może dołączyć do kolejnej kolekcji tym samym kodem.
 */
@Singleton
class AccountRepository @Inject constructor(
    private val api: HomeBoxApi,
    private val adminApi: AdminApi,
    private val session: SessionManager,
    private val servers: ServerRepository,
    private val serverManager: ServerManager,
    private val collections: CollectionRepository,
    private val network: NetworkStatus,
    @ApplicationScope private val scope: CoroutineScope,
) {
    /**
     * Zakłada konto na serwerze [primaryUrl] i od razu loguje. [code] – kod albo link zaproszenia (opcjonalnie).
     * Rzuca [AccountException] z opisem (zajęty e-mail, zły kod, wyłączona rejestracja…).
     */
    suspend fun register(
        primaryUrl: String,
        secondaryUrl: String?,
        name: String,
        email: String,
        password: String,
        code: String?,
        rememberPassword: Boolean,
    ) {
        servers.saveServerUrls(primaryUrl, secondaryUrl)
        val token = InviteCode.extract(code)
        if (!code.isNullOrBlank() && token == null) throw AccountException(str(R.string.invite_error_invalid))
        val response = api.register(RegisterRequestDto(name.trim(), email.trim(), password, token.orEmpty()))
        if (!response.isSuccessful) {
            throw registerError(response.code(), response.errorBody()?.string().orEmpty(), withCode = token != null)
        }
        session.login(email.trim(), password, rememberPassword)
        if (token == null) {
            // Poza ekranem logowania (który za chwilę zniknie) – nazwa, waluta i typy nowej kolekcji.
            scope.launch { runCatching { collections.setUpNewAccount(name) } }
        }
    }

    /** Tworzy zaproszenie do obecnej kolekcji (tylko właściciel). */
    suspend fun createInvitation(uses: Int, validDays: Int): Invitation {
        requireOnline()
        val expires = Instant.now().plus(validDays.toLong(), ChronoUnit.DAYS).toString()
        val created = try {
            adminApi.createInvitation(InvitationCreateDto(uses.coerceIn(1, 100), expires))
        } catch (e: HttpException) {
            if (e.code() == 403 || e.code() == 401) throw AccountException(str(R.string.invite_error_not_owner))
            throw e
        }
        val collection = runCatching { adminApi.group().name }.getOrDefault("")
        return Invitation(
            token = created.token,
            link = inviteBaseUrl()?.let { InviteCode.link(it, created.token) },
            uses = created.uses,
            expiresAt = created.expiresAt.orEmpty(),
            collectionName = collection,
        )
    }

    /** Dołącza zalogowanego użytkownika do kolekcji z kodu (albo linku) i przełącza na nią. */
    suspend fun join(codeOrLink: String): JoinedCollection {
        requireOnline()
        val token = InviteCode.extract(codeOrLink) ?: throw AccountException(str(R.string.invite_error_invalid))
        val accepted = try {
            adminApi.acceptInvitation(token)
        } catch (e: HttpException) {
            throw when (e.code()) {
                404 -> AccountException(str(R.string.invite_error_invalid))
                429 -> AccountException(str(R.string.account_error_rate_limit))
                // Serwer nie rozróżnia: kod wykorzystany, wygasły albo już jesteś w tej kolekcji.
                else -> AccountException(str(R.string.invite_error_used))
            }
        }
        val switched = runCatching { collections.switchToJoined(accepted.id) }.getOrDefault(false)
        return JoinedCollection(accepted.id, accepted.name, switched)
    }

    /** Adres do linków z zaproszeniem: wolimy publiczny (https) – zadziała też poza domem. */
    fun inviteBaseUrl(): String? {
        val urls = serverManager.candidates().map { it.url }
        return (urls.firstOrNull { it.isHttps } ?: urls.firstOrNull())?.toString()
    }

    private suspend fun requireOnline() {
        if (!network.isOnline && !network.probe()) throw RequiresConnectionException()
    }

    private fun registerError(code: Int, body: String, withCode: Boolean): AccountException {
        val text = body.lowercase()
        val message = when {
            code == 429 || "rate limit" in text -> R.string.account_error_rate_limit
            code == 403 && "registration disabled" in text -> R.string.account_error_registration_disabled
            code == 403 -> R.string.account_error_local_login_disabled
            "users.email" in text || "unique" in text -> R.string.account_error_email_taken
            "password" in text && "6" in text -> R.string.account_error_password_short
            "token" in text || "invitation" in text || (withCode && code >= 500) -> R.string.invite_error_used_or_invalid
            "email" in text -> R.string.account_error_email_invalid
            else -> null
        }
        return AccountException(message?.let { str(it) } ?: str(R.string.account_error_generic, code))
    }
}
