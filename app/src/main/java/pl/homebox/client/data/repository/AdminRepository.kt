// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.repository

import pl.homebox.client.R
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.homebox.client.data.offline.NetworkStatus
import pl.homebox.client.data.remote.ActiveCollection
import pl.homebox.client.data.remote.AdminApi
import pl.homebox.client.data.remote.TenantInterceptor
import pl.homebox.client.data.remote.ServerManager
import pl.homebox.client.data.remote.dto.ActionResultDto
import pl.homebox.client.data.remote.dto.ApiKeyCreateDto
import pl.homebox.client.data.remote.dto.ApiKeyCreatedDto
import pl.homebox.client.data.remote.dto.ApiKeyDto
import pl.homebox.client.data.remote.dto.ChangePasswordDto
import pl.homebox.client.data.remote.dto.CurrencyDto
import pl.homebox.client.data.remote.dto.EntityTypeFullDto
import pl.homebox.client.data.remote.dto.EntityTypeSaveDto
import pl.homebox.client.data.remote.dto.ExportDto
import pl.homebox.client.data.remote.dto.GroupDto
import pl.homebox.client.data.remote.dto.GroupStatisticsDto
import pl.homebox.client.data.remote.dto.GroupUpdateDto
import pl.homebox.client.data.remote.dto.InvitationCreateDto
import pl.homebox.client.data.remote.dto.InvitationCreatedDto
import pl.homebox.client.data.remote.dto.InvitationDto
import pl.homebox.client.data.remote.dto.MemberDto
import pl.homebox.client.data.remote.dto.NotifierDto
import pl.homebox.client.data.remote.dto.NotifierSaveDto
import pl.homebox.client.data.remote.dto.NotifierTestDto
import pl.homebox.client.data.remote.dto.TagFullDto
import pl.homebox.client.data.remote.dto.TagSaveDto
import pl.homebox.client.data.remote.dto.UserSelfDto
import pl.homebox.client.data.remote.dto.UserUpdateDto
import pl.homebox.client.data.remote.dto.WipeInventoryDto
import pl.homebox.client.di.ApplicationScope
import pl.homebox.client.util.polishOrderBy
import pl.homebox.client.util.str
import retrofit2.HttpException
import retrofit2.Response
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Blokada Administracji: wejście wymaga ponownego podania hasła.
 *
 * Odblokowanie trwa [UNLOCK_MINUTES] minut od ostatniej czynności w administracji.
 * Gdy aplikacja jest w tle dłużej niż [BACKGROUND_LOCK_SECONDS] s – blokada wraca.
 */
@Singleton
class AdminLock @Inject constructor(
    private val session: SessionManager,
    @ApplicationScope scope: CoroutineScope,
) {
    private val _unlocked = MutableStateFlow(false)
    val unlocked: StateFlow<Boolean> = _unlocked.asStateFlow()

    @Volatile private var lastActivity = 0L
    @Volatile private var backgroundSince = 0L

    init {
        // Po wylogowaniu (każda zmiana konta przez nie przechodzi) odblokowanie przestaje obowiązywać.
        scope.launch {
            session.state.collect { state -> if (state is SessionState.LoggedOut) lock() }
        }
        scope.launch(Dispatchers.Main) {
            ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
                override fun onStop(owner: LifecycleOwner) {
                    backgroundSince = System.currentTimeMillis()
                }

                override fun onStart(owner: LifecycleOwner) {
                    if (backgroundSince > 0 && System.currentTimeMillis() - backgroundSince > BACKGROUND_LOCK_SECONDS * 1000) lock()
                    backgroundSince = 0
                }
            })
        }
    }

    /** Sprawdza hasło na serwerze. true = odblokowano. */
    suspend fun unlock(password: String): Boolean {
        val ok = session.verifyPassword(password)
        if (ok) {
            lastActivity = System.currentTimeMillis()
            _unlocked.value = true
        }
        return ok
    }

    /** Wywoływane przy każdej czynności w administracji – przedłuża odblokowanie. */
    fun touch() {
        if (!_unlocked.value) return
        if (System.currentTimeMillis() - lastActivity > UNLOCK_MINUTES * 60_000) lock()
        else lastActivity = System.currentTimeMillis()
    }

    fun lock() {
        _unlocked.value = false
    }

    private companion object {
        const val UNLOCK_MINUTES = 10L
        const val BACKGROUND_LOCK_SECONDS = 120L
    }
}

/** Odczyt i zmiany ustawień serwera HomeBox (wszystko wymaga połączenia). */
@Singleton
class AdminRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val api: AdminApi,
    private val network: NetworkStatus,
    private val session: SessionManager,
    private val serverManager: ServerManager,
    private val entities: EntityRepository,
    private val activeCollection: ActiveCollection,
) {
    private suspend fun <T> online(block: suspend () -> T): T {
        if (!network.isOnline && !network.probe()) throw RequiresConnectionException()
        return block()
    }

    private fun Response<Unit>.orThrow() {
        if (!isSuccessful) throw HttpException(this)
    }

    // ------------------------------------------------------------------ konto

    suspend fun self(): UserSelfDto = online { api.self().item }

    suspend fun updateProfile(name: String, email: String) = online {
        val before = api.self().item
        api.updateSelf(UserUpdateDto(name.trim(), email.trim())).orThrow()
        if (!before.email.equals(email.trim(), ignoreCase = true)) session.onEmailChanged(email.trim())
    }

    suspend fun changePassword(current: String, new: String) = online {
        val response = api.changePassword(ChangePasswordDto(current, new))
        // Złe obecne hasło serwer zgłasza jako ogólny błąd 500.
        if (response.code() == 500) throw AccountException(str(R.string.admin_password_wrong_current))
        response.orThrow()
        session.onPasswordChanged(new)
    }

    suspend fun apiKeys(): List<ApiKeyDto> = online { api.apiKeys().sortedByDescending { it.createdAt } }

    /** expiresInDays = null → bez wygaśnięcia. */
    suspend fun createApiKey(name: String, expiresInDays: Int?): ApiKeyCreatedDto = online {
        val expires = expiresInDays?.let { LocalDate.now().plusDays(it.toLong()).atStartOfDay().toInstant(ZoneOffset.UTC).toString() }
        api.createApiKey(ApiKeyCreateDto(name.trim(), expires))
    }

    suspend fun deleteApiKey(id: String) = online { api.deleteApiKey(id).orThrow() }

    /** Wylogowuje wszystkie sesje (też tę). Z zapamiętanym hasłem aplikacja od razu loguje się ponownie. */
    suspend fun logoutEverywhere() = online {
        api.logoutAll().orThrow()
        session.afterLogoutEverywhere()
    }

    suspend fun deleteAccount() = online {
        api.deleteSelf().orThrow()
        session.onAccountDeleted()
    }

    // ------------------------------------------------------------------ kolekcja

    suspend fun group(): GroupDto = online { api.group() }
    suspend fun allGroups(): List<GroupDto> = online { api.allGroups() }
    suspend fun statistics(): GroupStatisticsDto = online { api.statistics() }
    suspend fun currencies(): List<CurrencyDto> = online { api.currencies().sortedBy { it.code } }

    suspend fun updateGroup(name: String, currency: String): GroupDto = online {
        api.updateGroup(GroupUpdateDto(name.trim(), currency))
    }

    suspend fun members(): List<MemberDto> = online { api.members() }
    suspend fun removeMember(id: String) = online { api.removeMember(id).orThrow() }

    suspend fun invitations(): List<InvitationDto> = online { api.invitations() }

    suspend fun createInvitation(uses: Int, validDays: Int): InvitationCreatedDto = online {
        val expires = Instant.now().plusSeconds(validDays * 86_400L).toString()
        api.createInvitation(InvitationCreateDto(uses, expires))
    }

    suspend fun deleteInvitation(id: String) = online { api.deleteInvitation(id).orThrow() }

    // ------------------------------------------------------------------ powiadomienia

    suspend fun notifiers(): List<NotifierDto> = online { api.notifiers().sortedWith(polishOrderBy { it.name }) }

    suspend fun saveNotifier(id: String?, name: String, url: String, active: Boolean) = online {
        val body = NotifierSaveDto(name.trim(), url.trim(), active)
        if (id == null) api.createNotifier(body) else api.updateNotifier(id, body)
    }

    suspend fun deleteNotifier(id: String) = online { api.deleteNotifier(id).orThrow() }
    suspend fun testNotifier(url: String) = online { url.trim().let { api.testNotifier(it, NotifierTestDto(it)).orThrow() } }

    // ------------------------------------------------------------------ typy i tagi

    suspend fun entityTypes(): List<EntityTypeFullDto> = online { api.entityTypes() }

    suspend fun saveEntityType(existing: EntityTypeFullDto?, name: String, isLocation: Boolean) = online {
        if (existing == null) {
            api.createEntityType(EntityTypeSaveDto(name = name.trim(), isLocation = isLocation))
        } else {
            api.updateEntityType(
                existing.id,
                EntityTypeSaveDto(
                    id = existing.id,
                    name = name.trim(),
                    isLocation = isLocation,
                    icon = existing.icon,
                    defaultTemplateId = existing.defaultTemplateId,
                ),
            )
        }
        dataChanged()
    }

    suspend fun deleteEntityType(id: String) = online {
        api.deleteEntityType(id).orThrow()
        dataChanged()
    }

    suspend fun tags(): List<TagFullDto> = online { api.tags().sortedWith(polishOrderBy { it.name }) }

    suspend fun saveTag(existing: TagFullDto?, name: String, color: String?, parentId: String?) = online {
        val body = TagSaveDto(
            id = existing?.id,
            name = name.trim(),
            color = color.orEmpty(),
            description = existing?.description.orEmpty(),
            icon = existing?.icon.orEmpty(),
            parentId = parentId,
        )
        if (existing == null) api.createTag(body) else api.updateTag(existing.id, body)
        dataChanged()
    }

    suspend fun deleteTag(id: String) = online {
        api.deleteTag(id).orThrow()
        dataChanged()
    }

    // ------------------------------------------------------------------ narzędzia

    enum class Action { ENSURE_ASSET_IDS, MISSING_THUMBNAILS, SET_PRIMARY_PHOTOS, ZERO_TIME_FIELDS, ENSURE_IMPORT_REFS }

    suspend fun runAction(action: Action): Int = online {
        val result: ActionResultDto = when (action) {
            Action.ENSURE_ASSET_IDS -> api.ensureAssetIds()
            Action.MISSING_THUMBNAILS -> api.createMissingThumbnails()
            Action.SET_PRIMARY_PHOTOS -> api.setPrimaryPhotos()
            Action.ZERO_TIME_FIELDS -> api.zeroTimeFields()
            Action.ENSURE_IMPORT_REFS -> api.ensureImportRefs()
        }
        dataChanged()
        result.completed
    }

    suspend fun wipeInventory(locations: Boolean, tags: Boolean, maintenance: Boolean): Int = online {
        val n = api.wipeInventory(WipeInventoryDto(locations, tags, maintenance)).completed
        dataChanged()
        n
    }

    suspend fun exports(): List<ExportDto> = online { api.exports().items.sortedByDescending { it.createdAt } }
    suspend fun startExport(): ExportDto = online { api.startExport() }
    suspend fun deleteExport(id: String) = online { api.deleteExport(id).orThrow() }

    /**
     * Pobiera plik z serwera do folderu „Pobrane” systemowym menedżerem pobierania
     * (pasek postępu w powiadomieniach, działa też dla dużych kopii zapasowych).
     */
    fun download(path: String, fileName: String, title: String) {
        val base = serverManager.urlFor(serverManager.activeSlot.value)
            ?: serverManager.candidates().firstOrNull()?.url
            ?: throw RequiresConnectionException()
        val url = base.resolve(path) ?: throw IllegalArgumentException(path)
        val request = DownloadManager.Request(Uri.parse(url.toString()))
            .setTitle(title)
            .setDescription("HomeBox")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
        session.currentToken?.let { request.addRequestHeader("Authorization", it) }
        activeCollection.current()?.let { request.addRequestHeader(TenantInterceptor.HEADER, it) }
        context.getSystemService(DownloadManager::class.java).enqueue(request)
    }

    /** Zmiany typów, tagów, akcje narzędzi – listy i kopia offline muszą się odświeżyć. */
    private suspend fun dataChanged() {
        entities.refreshSnapshot(minIntervalMs = 0)
        entities.notifyExternalChange()
    }
}
