// SPDX-FileCopyrightText: 2026 HomeBox Android Client contributors
// SPDX-License-Identifier: AGPL-3.0-or-later

package pl.homebox.client.di

import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import pl.homebox.client.BuildConfig
import pl.homebox.client.data.offline.ConnectivityTrackingInterceptor
import pl.homebox.client.data.remote.AdminApi
import pl.homebox.client.data.remote.AuthInterceptor
import pl.homebox.client.data.remote.HomeBoxApi
import pl.homebox.client.data.remote.JsonContentTypeInterceptor
import pl.homebox.client.data.remote.ServerFailoverInterceptor
import pl.homebox.client.data.remote.ServerUrls
import pl.homebox.client.data.remote.TenantInterceptor
import pl.homebox.client.data.remote.TokenAuthenticator
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        // Wysyłaj także wartości domyślne (np. stayLoggedIn = true). Bez tego serwer
        // dawał token na 7 zamiast 28 dni. Wartości null i tak są pomijane (explicitNulls).
        encodeDefaults = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: AuthInterceptor,
        failoverInterceptor: ServerFailoverInterceptor,
        tokenAuthenticator: TokenAuthenticator,
        jsonContentTypeInterceptor: JsonContentTypeInterceptor,
        connectivityInterceptor: ConnectivityTrackingInterceptor,
        tenantInterceptor: TenantInterceptor,
    ): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS) // wysyłanie zdjęć
            // Kolejność ma znaczenie: najpierw token (rozpoznaje adres zastępczy),
            // potem podmiana adresu z przełączaniem między serwerami.
            // Pierwszy: widzi ostateczny wynik (po próbie obu adresów) → stan online/offline.
            .addInterceptor(connectivityInterceptor)
            .addInterceptor(jsonContentTypeInterceptor)
            .addInterceptor(authInterceptor)
            // Wybrana kolekcja (np. drugi dom) – nagłówek X-Tenant.
            .addInterceptor(tenantInterceptor)
            .addInterceptor(failoverInterceptor)
            .authenticator(tokenAuthenticator)
        if (BuildConfig.DEBUG) {
            builder.addNetworkInterceptor(
                HttpLoggingInterceptor().apply {
                    level = HttpLoggingInterceptor.Level.BASIC
                    redactHeader("Authorization")
                }
            )
        }
        return builder.build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(ServerUrls.PLACEHOLDER_BASE)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideHomeBoxApi(retrofit: Retrofit): HomeBoxApi = retrofit.create(HomeBoxApi::class.java)

    @Provides
    @Singleton
    fun provideAdminApi(retrofit: Retrofit): AdminApi = retrofit.create(AdminApi::class.java)

    /**
     * Coil (ładowanie zdjęć) korzysta z tego samego OkHttp, więc zdjęcia
     * dostają token i działają z adresem głównym i zapasowym.
     * Załączniki mają stałe ID, więc można je trwale trzymać w cache na dysku.
     */
    @Provides
    @Singleton
    fun provideImageLoader(@ApplicationContext context: Context, client: OkHttpClient): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { client })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.cacheDir.resolve("image_cache"))
                    .maxSizeBytes(300L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .build()
}
