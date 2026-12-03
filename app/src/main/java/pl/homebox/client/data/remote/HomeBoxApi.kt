// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.data.remote

import pl.homebox.client.data.remote.dto.AttachmentUpdateDto
import pl.homebox.client.data.remote.dto.EntityCreateDto
import pl.homebox.client.data.remote.dto.EntityDto
import pl.homebox.client.data.remote.dto.EntityPatchDto
import pl.homebox.client.data.remote.dto.EntityUpdateDto
import pl.homebox.client.data.remote.dto.TagCreateDto
import pl.homebox.client.data.remote.dto.EntityListDto
import pl.homebox.client.data.remote.dto.EntityTypeDto
import pl.homebox.client.data.remote.dto.LocationValueDto
import pl.homebox.client.data.remote.dto.LoginRequestDto
import pl.homebox.client.data.remote.dto.MaintenanceEntryDto
import pl.homebox.client.data.remote.dto.MaintenanceWriteDto
import pl.homebox.client.data.remote.dto.PathItemDto
import pl.homebox.client.data.remote.dto.RefreshResponseDto
import pl.homebox.client.data.remote.dto.RegisterRequestDto
import pl.homebox.client.data.remote.dto.StatusDto
import pl.homebox.client.data.remote.dto.TagDto
import pl.homebox.client.data.remote.dto.TokenResponseDto
import pl.homebox.client.data.remote.dto.TreeItemDto
import retrofit2.Call
import retrofit2.Response
import okhttp3.MultipartBody
import okhttp3.RequestBody
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.DELETE
import retrofit2.http.PATCH
import retrofit2.http.PUT
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * REST API HomeBox v0.27.x.
 *
 * Adres serwera NIE jest tu wpisany: Retrofit używa adresu zastępczego
 * (ServerUrls.PLACEHOLDER_BASE), a [ServerFailoverInterceptor] podmienia go
 * na adres główny lub zapasowy z ustawień przy każdym zapytaniu.
 */
interface HomeBoxApi {

    @GET("api/v1/status")
    suspend fun status(): StatusDto

    @Headers("${AuthInterceptor.NO_AUTH_HEADER}: true")
    @POST("api/v1/users/login")
    suspend fun login(@Body body: LoginRequestDto): TokenResponseDto

    /**
     * Wersja synchroniczna logowania – używana przez [TokenAuthenticator],
     * który działa na wątku OkHttp i nie może czekać na korutynę.
     */
    @Headers("${AuthInterceptor.NO_AUTH_HEADER}: true")
    @POST("api/v1/users/login")
    fun loginCall(@Body body: LoginRequestDto): Call<TokenResponseDto>

    /**
     * Zakłada konto (204). Z kodem zaproszenia ([RegisterRequestDto.token]) konto dołącza do kolekcji
     * zapraszającego – działa także wtedy, gdy rejestracja na serwerze jest wyłączona.
     */
    @Headers("${AuthInterceptor.NO_AUTH_HEADER}: true")
    @POST("api/v1/users/register")
    suspend fun register(@Body body: RegisterRequestDto): Response<Unit>

    @GET("api/v1/users/refresh")
    suspend fun refresh(): RefreshResponseDto

    @POST("api/v1/users/logout")
    suspend fun logout(): Response<Unit>

    /** Sprawdzenie klucza API przy logowaniu: konto, do którego należy (401 = zły lub wygasły klucz). */
    @GET("api/v1/users/self")
    suspend fun selfWith(@Header(AuthInterceptor.AUTHORIZATION) authorization: String): pl.homebox.client.data.remote.dto.UserSelfWrapperDto

    /**
     * Lista encji. Bez filtra typu serwer zwraca przedmioty (bez lokalizacji)
     * i pomija zarchiwizowane. Parametr page trzeba podawać zawsze (od 1).
     * parentIds zwraca tylko BEZPOŚREDNIĄ zawartość wskazanych encji.
     * q: wyszukiwanie po nazwie, opisie, numerach, tagach, polach; "#000-123" = numer zasobu.
     */
    @GET("api/v1/entities")
    suspend fun entities(
        @Query("q") query: String? = null,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 30,
        @Query("tags") tagIds: List<String>? = null,
        @Query("matchAllTags") matchAllTags: Boolean? = null,
        @Query("parentIds") parentIds: List<String>? = null,
        @Query("entityTypeIds") entityTypeIds: List<String>? = null,
        @Query("isLocation") isLocation: Boolean? = null,
        @Query("orderBy") orderBy: String? = null,
        @Query("orderDirection") orderDirection: String? = null,
        // Nieudokumentowany w Swaggerze, ale działa w 0.27: dołącza zarchiwizowane.
        @Query("includeArchived") includeArchived: Boolean? = null,
    ): EntityListDto

    @GET("api/v1/entities/{id}")
    suspend fun entity(@Path("id") id: String): EntityDto

    @GET("api/v1/entities/{id}/path")
    suspend fun entityPath(@Path("id") id: String): List<PathItemDto>

    @GET("api/v1/entities/tree")
    suspend fun tree(@Query("withItems") withItems: Boolean = true): List<TreeItemDto>

    @GET("api/v1/entity-types")
    suspend fun entityTypes(): List<EntityTypeDto>

    @GET("api/v1/tags")
    suspend fun tags(): List<TagDto>

    @POST("api/v1/entities")
    suspend fun createEntity(@Body body: EntityCreateDto): EntityDto

    @PUT("api/v1/entities/{id}")
    suspend fun updateEntity(@Path("id") id: String, @Body body: EntityUpdateDto): EntityDto

    @PATCH("api/v1/entities/{id}")
    suspend fun patchEntity(@Path("id") id: String, @Body body: EntityPatchDto): EntityDto

    @DELETE("api/v1/entities/{id}")
    suspend fun deleteEntity(@Path("id") id: String): Response<Unit>

    /** Wysłanie zdjęcia/załącznika (multipart). Serwer przyjmuje pliki do ok. 11 MB. */
    @Multipart
    @POST("api/v1/entities/{id}/attachments")
    suspend fun uploadAttachment(
        @Path("id") id: String,
        @Part file: MultipartBody.Part,
        @Part("type") type: RequestBody,
        @Part("primary") primary: RequestBody,
        @Part("name") name: RequestBody,
    ): EntityDto

    @PUT("api/v1/entities/{id}/attachments/{attachmentId}")
    suspend fun updateAttachment(
        @Path("id") id: String,
        @Path("attachmentId") attachmentId: String,
        @Body body: AttachmentUpdateDto,
    ): Response<Unit>

    @DELETE("api/v1/entities/{id}/attachments/{attachmentId}")
    suspend fun deleteAttachment(
        @Path("id") id: String,
        @Path("attachmentId") attachmentId: String,
    ): Response<Unit>

    @POST("api/v1/tags")
    suspend fun createTag(@Body body: TagCreateDto): TagDto

    /** Wyszukanie po numerze zasobu (np. "000-123") – używane przez skaner QR. */
    @GET("api/v1/assets/{assetId}")
    suspend fun byAssetId(@Path("assetId") assetId: String): EntityListDto

    // ------------------------------------------------------------------ konserwacja

    /** Dziennik konserwacji jednego obiektu; status: scheduled | completed | both. */
    @GET("api/v1/entities/{id}/maintenance")
    suspend fun maintenanceOf(@Path("id") id: String, @Query("status") status: String = "both"): List<MaintenanceEntryDto>

    @POST("api/v1/entities/{id}/maintenance")
    suspend fun createMaintenance(@Path("id") id: String, @Body body: MaintenanceWriteDto): MaintenanceEntryDto

    @PUT("api/v1/maintenance/{id}")
    suspend fun updateMaintenance(@Path("id") id: String, @Body body: MaintenanceWriteDto): MaintenanceEntryDto

    @DELETE("api/v1/maintenance/{id}")
    suspend fun deleteMaintenance(@Path("id") id: String): Response<Unit>

    /** Konserwacja w całej kolekcji (z nazwą i ID obiektu). */
    @GET("api/v1/maintenance")
    suspend fun allMaintenance(@Query("status") status: String = "scheduled"): List<MaintenanceEntryDto>

    // ------------------------------------------------------------------ podsumowanie wartości

    /** Wartość przedmiotów w poszczególnych lokalizacjach. */
    @GET("api/v1/groups/statistics/locations")
    suspend fun locationValues(): List<LocationValueDto>
}
