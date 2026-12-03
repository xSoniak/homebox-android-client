// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import pl.homebox.client.data.remote.dto.ActionResultDto
import pl.homebox.client.data.remote.dto.ApiKeyCreateDto
import pl.homebox.client.data.remote.dto.ApiKeyCreatedDto
import pl.homebox.client.data.remote.dto.ApiKeyDto
import pl.homebox.client.data.remote.dto.ChangePasswordDto
import pl.homebox.client.data.remote.dto.CurrencyDto
import pl.homebox.client.data.remote.dto.EntityTypeFullDto
import pl.homebox.client.data.remote.dto.EntityTypeSaveDto
import pl.homebox.client.data.remote.dto.ExportDto
import pl.homebox.client.data.remote.dto.ExportListDto
import pl.homebox.client.data.remote.dto.GroupCreateDto
import pl.homebox.client.data.remote.dto.GroupDto
import pl.homebox.client.data.remote.dto.GroupStatisticsDto
import pl.homebox.client.data.remote.dto.GroupUpdateDto
import pl.homebox.client.data.remote.dto.InvitationCreateDto
import pl.homebox.client.data.remote.dto.InvitationAcceptedDto
import pl.homebox.client.data.remote.dto.InvitationCreatedDto
import pl.homebox.client.data.remote.dto.InvitationDto
import pl.homebox.client.data.remote.dto.MemberDto
import pl.homebox.client.data.remote.dto.NotifierDto
import pl.homebox.client.data.remote.dto.NotifierSaveDto
import pl.homebox.client.data.remote.dto.NotifierTestDto
import pl.homebox.client.data.remote.dto.TagFullDto
import pl.homebox.client.data.remote.dto.TagSaveDto
import pl.homebox.client.data.remote.dto.UserSelfWrapperDto
import pl.homebox.client.data.remote.dto.UserUpdateDto
import pl.homebox.client.data.remote.dto.WipeInventoryDto
import okhttp3.MultipartBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Part
import retrofit2.http.Multipart
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/** Administracja HomeBox (to samo, co na stronie: Profil, Kolekcja, Narzędzia). */
interface AdminApi {

    // ---------------------------------------------------------------- konto
    @GET("api/v1/users/self")
    suspend fun self(): UserSelfWrapperDto

    @PUT("api/v1/users/self")
    suspend fun updateSelf(@Body body: UserUpdateDto): Response<Unit>

    /** Uwaga: dokumentacja serwera podaje „/users/change-password”, ale w 0.27 trasa to „/users/self/change-password” (stary adres → 404). */
    @PUT("api/v1/users/self/change-password")
    suspend fun changePassword(@Body body: ChangePasswordDto): Response<Unit>

    @POST("api/v1/users/logout/all")
    suspend fun logoutAll(): Response<Unit>

    @DELETE("api/v1/users/self")
    suspend fun deleteSelf(): Response<Unit>

    @GET("api/v1/users/self/api-keys")
    suspend fun apiKeys(): List<ApiKeyDto>

    @POST("api/v1/users/self/api-keys")
    suspend fun createApiKey(@Body body: ApiKeyCreateDto): ApiKeyCreatedDto

    @DELETE("api/v1/users/self/api-keys/{id}")
    suspend fun deleteApiKey(@Path("id") id: String): Response<Unit>

    // ---------------------------------------------------------------- kolekcja
    @GET("api/v1/groups")
    suspend fun group(): GroupDto

    @GET("api/v1/groups/all")
    suspend fun allGroups(): List<GroupDto>

    @POST("api/v1/groups")
    suspend fun createGroup(@Body body: GroupCreateDto): GroupDto

    /** Statystyki wskazanej kolekcji (nagłówek X-Tenant wybiera kolekcję). */
    @GET("api/v1/groups/statistics")
    suspend fun statisticsOf(@Header(TenantInterceptor.HEADER) groupId: String): GroupStatisticsDto

    /**
     * Usuwa kolekcję wskazaną nagłówkiem X-Tenant razem z całą zawartością (tylko właściciel).
     * Serwer nie pozwala usunąć jedynej kolekcji konta; gdy usuwana jest domyślna,
     * sam wybiera nową domyślną.
     */
    @DELETE("api/v1/groups")
    suspend fun deleteGroup(@Header(TenantInterceptor.HEADER) groupId: String): Response<Unit>

    @PUT("api/v1/groups")
    suspend fun updateGroup(@Body body: GroupUpdateDto): GroupDto

    @PUT("api/v1/groups")
    suspend fun updateGroupOf(@Header(TenantInterceptor.HEADER) groupId: String, @Body body: GroupUpdateDto): GroupDto

    @GET("api/v1/currencies")
    suspend fun currencies(): List<CurrencyDto>

    @GET("api/v1/groups/statistics")
    suspend fun statistics(): GroupStatisticsDto

    @GET("api/v1/groups/members")
    suspend fun members(): List<MemberDto>

    @DELETE("api/v1/groups/members/{userId}")
    suspend fun removeMember(@Path("userId") userId: String): Response<Unit>

    @GET("api/v1/groups/invitations")
    suspend fun invitations(): List<InvitationDto>

    @POST("api/v1/groups/invitations")
    suspend fun createInvitation(@Body body: InvitationCreateDto): InvitationCreatedDto

    /** Dołącza zalogowanego użytkownika do kolekcji z zaproszenia (kod w ścieżce). */
    @POST("api/v1/groups/invitations/{token}")
    suspend fun acceptInvitation(@Path("token") token: String): InvitationAcceptedDto

    @DELETE("api/v1/groups/invitations/{id}")
    suspend fun deleteInvitation(@Path("id") id: String): Response<Unit>

    // ---------------------------------------------------------------- powiadomienia
    @GET("api/v1/notifiers")
    suspend fun notifiers(): List<NotifierDto>

    @POST("api/v1/notifiers")
    suspend fun createNotifier(@Body body: NotifierSaveDto): NotifierDto

    @PUT("api/v1/notifiers/{id}")
    suspend fun updateNotifier(@Path("id") id: String, @Body body: NotifierSaveDto): NotifierDto

    @DELETE("api/v1/notifiers/{id}")
    suspend fun deleteNotifier(@Path("id") id: String): Response<Unit>

    /**
     * Dokumentacja serwera podaje adres jako parametr zapytania, ale HomeBox 0.27 czyta go
     * z treści JSON (bez niej: 500 „body decoding error: EOF”) – wysyłamy oba.
     */
    @POST("api/v1/notifiers/test")
    suspend fun testNotifier(@Query("url") url: String, @Body body: NotifierTestDto): Response<Unit>

    // ---------------------------------------------------------------- typy i tagi
    @GET("api/v1/entity-types")
    suspend fun entityTypes(): List<EntityTypeFullDto>

    @POST("api/v1/entity-types")
    suspend fun createEntityType(@Body body: EntityTypeSaveDto): EntityTypeFullDto

    @PUT("api/v1/entity-types/{id}")
    suspend fun updateEntityType(@Path("id") id: String, @Body body: EntityTypeSaveDto): EntityTypeFullDto

    @DELETE("api/v1/entity-types/{id}")
    suspend fun deleteEntityType(@Path("id") id: String): Response<Unit>

    @GET("api/v1/tags")
    suspend fun tags(): List<TagFullDto>

    @POST("api/v1/tags")
    suspend fun createTag(@Body body: TagSaveDto): TagFullDto

    @PUT("api/v1/tags/{id}")
    suspend fun updateTag(@Path("id") id: String, @Body body: TagSaveDto): TagFullDto

    @DELETE("api/v1/tags/{id}")
    suspend fun deleteTag(@Path("id") id: String): Response<Unit>

    // ---------------------------------------------------------------- narzędzia
    @POST("api/v1/actions/ensure-asset-ids")
    suspend fun ensureAssetIds(): ActionResultDto

    @POST("api/v1/actions/create-missing-thumbnails")
    suspend fun createMissingThumbnails(): ActionResultDto

    @POST("api/v1/actions/set-primary-photos")
    suspend fun setPrimaryPhotos(): ActionResultDto

    @POST("api/v1/actions/zero-item-time-fields")
    suspend fun zeroTimeFields(): ActionResultDto

    @POST("api/v1/actions/ensure-import-refs")
    suspend fun ensureImportRefs(): ActionResultDto

    @POST("api/v1/actions/wipe-inventory")
    suspend fun wipeInventory(@Body body: WipeInventoryDto): ActionResultDto

    @GET("api/v1/group/exports")
    suspend fun exports(): ExportListDto

    @POST("api/v1/group/exports")
    suspend fun startExport(): ExportDto

    @DELETE("api/v1/group/exports/{id}")
    suspend fun deleteExport(@Path("id") id: String): Response<Unit>

    /** Lista kopii i importów wskazanej kolekcji (nagłówek X-Tenant). */
    @GET("api/v1/group/exports")
    suspend fun exportsOf(@Header(TenantInterceptor.HEADER) groupId: String): ExportListDto

    /**
     * Wczytuje plik kopii (ZIP z „Kopii zapasowych”) do wskazanej kolekcji.
     * Kolekcja musi być pusta (bez przedmiotów, tagów i własnych typów) – inaczej 409.
     * Serwer odtwarza dane w tle; postęp widać na liście [exportsOf] (kind = "import").
     */
    @Multipart
    @POST("api/v1/group/import")
    suspend fun importCollection(
        @Header(TenantInterceptor.HEADER) groupId: String,
        @Part file: MultipartBody.Part,
    ): ExportDto
}
