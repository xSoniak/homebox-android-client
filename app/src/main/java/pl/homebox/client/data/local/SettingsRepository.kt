package pl.homebox.client.data.local

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pl.homebox.client.di.SettingsStore
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

data class ServerConfig(
    val primaryUrl: String? = null,
    val secondaryUrl: String? = null,
)

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppearanceSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
)

/**
 * Ustawienia nieobjęte tajemnicą (adresy serwera, wygląd), zapisywane lokalnie
 * w DataStore. Zmiana adresu nie wymaga przebudowy aplikacji.
 */
@Singleton
class SettingsRepository @Inject constructor(
    @SettingsStore private val dataStore: DataStore<Preferences>,
) {
    private object Keys {
        val PRIMARY_URL = stringPreferencesKey("primary_url")
        val SECONDARY_URL = stringPreferencesKey("secondary_url")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val REMEMBER_PASSWORD = booleanPreferencesKey("remember_password")
        val LAST_USERNAME = stringPreferencesKey("last_username")
        val COMPRESS_PHOTOS = booleanPreferencesKey("compress_photos")
        val ACTIVE_COLLECTION = stringPreferencesKey("active_collection")
        val LABEL_FORMAT = stringPreferencesKey("label_format")
        val LABEL_FRAMES = booleanPreferencesKey("label_frames")
        val LABEL_FULL_URL = booleanPreferencesKey("label_full_url")
        val LABEL_SIZE = stringPreferencesKey("label_size")
    }

    private val prefs: Flow<Preferences> = dataStore.data.catch { e ->
        if (e is IOException) emit(androidx.datastore.preferences.core.emptyPreferences()) else throw e
    }

    val serverConfig: Flow<ServerConfig> = prefs.map {
        ServerConfig(
            primaryUrl = it[Keys.PRIMARY_URL]?.takeIf(String::isNotBlank),
            secondaryUrl = it[Keys.SECONDARY_URL]?.takeIf(String::isNotBlank),
        )
    }.distinctUntilChanged()

    val appearance: Flow<AppearanceSettings> = prefs.map {
        AppearanceSettings(
            themeMode = it[Keys.THEME_MODE]?.let { v -> runCatching { ThemeMode.valueOf(v) }.getOrNull() } ?: ThemeMode.SYSTEM,
            dynamicColor = it[Keys.DYNAMIC_COLOR] ?: true,
        )
    }.distinctUntilChanged()

    val rememberPassword: Flow<Boolean> = prefs.map { it[Keys.REMEMBER_PASSWORD] ?: true }.distinctUntilChanged()

    /** Zmniejszanie zdjęć przed wysłaniem (szybciej, mniej miejsca na serwerze). */
    val compressPhotos: Flow<Boolean> = prefs.map { it[Keys.COMPRESS_PHOTOS] ?: true }.distinctUntilChanged()

    suspend fun setCompressPhotos(enabled: Boolean) {
        dataStore.edit { it[Keys.COMPRESS_PHOTOS] = enabled }
    }

    /** Wybrana kolekcja (np. inny dom); null = kolekcja domyślna konta. */
    val activeCollection: Flow<String?> = prefs.map { it[Keys.ACTIVE_COLLECTION] }.distinctUntilChanged()

    suspend fun currentActiveCollection(): String? = activeCollection.first()

    suspend fun setActiveCollection(id: String?) {
        dataStore.edit { if (id == null) it.remove(Keys.ACTIVE_COLLECTION) else it[Keys.ACTIVE_COLLECTION] = id }
    }

    val lastUsername: Flow<String?> = prefs.map { it[Keys.LAST_USERNAME] }.distinctUntilChanged()

    suspend fun currentServerConfig(): ServerConfig = serverConfig.first()

    suspend fun setServerUrls(primary: String, secondary: String?) {
        dataStore.edit {
            it[Keys.PRIMARY_URL] = primary
            if (secondary.isNullOrBlank()) it.remove(Keys.SECONDARY_URL) else it[Keys.SECONDARY_URL] = secondary
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setRememberPassword(enabled: Boolean) {
        dataStore.edit { it[Keys.REMEMBER_PASSWORD] = enabled }
    }

    suspend fun setLastUsername(username: String) {
        dataStore.edit { it[Keys.LAST_USERNAME] = username }
    }

    /** Ostatnie ustawienia etykiet do druku (format, ramki, pełny adres w kodzie QR). */
    val labelSettings: Flow<LabelSettings> = prefs.map {
        LabelSettings(
            format = it[Keys.LABEL_FORMAT],
            frames = it[Keys.LABEL_FRAMES] ?: false,
            fullUrl = it[Keys.LABEL_FULL_URL] ?: true,
            size = it[Keys.LABEL_SIZE],
        )
    }.distinctUntilChanged()

    suspend fun setLabelSettings(value: LabelSettings) {
        dataStore.edit {
            if (value.format != null) it[Keys.LABEL_FORMAT] = value.format else it.remove(Keys.LABEL_FORMAT)
            it[Keys.LABEL_FRAMES] = value.frames
            it[Keys.LABEL_FULL_URL] = value.fullUrl
            if (value.size != null) it[Keys.LABEL_SIZE] = value.size else it.remove(Keys.LABEL_SIZE)
        }
    }
}

/** Zapamiętane ustawienia etykiet. format = nazwa [pl.homebox.client.domain.model.LabelFormat]. */
data class LabelSettings(val format: String?, val frames: Boolean, val fullUrl: Boolean, val size: String? = null)
