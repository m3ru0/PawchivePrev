package io.pawviewer.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

private val Context.dataStore by preferencesDataStore(name = "pawviewer_settings")

enum class PostDatePref(val value: String, val label: String) {
    PUBLISHED("published", "Fecha de publicación"),
    ADDED("added", "Fecha añadido"),
    EDITED("edited", "Fecha editado");

    companion object {
        fun fromValue(v: String?): PostDatePref = entries.firstOrNull { it.value == v } ?: PUBLISHED
    }
}

enum class ReaderMode(val value: String, val label: String) {
    VERTICAL("vertical", "Vertical continua"),
    HORIZONTAL("horizontal", "Páginas horizontales");

    companion object {
        fun fromValue(v: String?): ReaderMode = entries.firstOrNull { it.value == v } ?: VERTICAL
    }
}

enum class ThemeMode(val value: String, val label: String) {
    SYSTEM("system", "Sistema"),
    LIGHT("light", "Claro"),
    DARK("dark", "Oscuro");

    companion object {
        fun fromValue(v: String?): ThemeMode = entries.firstOrNull { it.value == v } ?: SYSTEM
    }
}

data class UserSettings(
    val baseUrl: String = DEFAULT_BASE_URL,
    val useLowResImg: Boolean = false,
    val fallbackLowResImg: Boolean = true,
    val includeZipImages: Boolean = false,
    val showFancards: Boolean = false,
    val postDatePref: PostDatePref = PostDatePref.PUBLISHED,
    val creatorPostPages: Int = 2,
    val readerMode: ReaderMode = ReaderMode.VERTICAL,
    val autoPlayVideos: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val syncMutationsToAccount: Boolean = true,
    val lastSyncEpochMs: Long = 0L,
    val accountLoggedIn: Boolean = false,
) {
    val normalizedBaseUrl: String
        get() = normalizeBaseUrl(baseUrl)

    val imgUrl: String
        get() {
            val http = normalizedBaseUrl.toHttpUrlOrNull() ?: return "https://img.pawchive.pw"
            val host = http.host.removePrefix("www.")
            return "${http.scheme}://img.$host"
        }

    // Pawchive sets iconsOnImgHost = false
    val iconUrl: String
        get() = normalizedBaseUrl

    companion object {
        const val DEFAULT_BASE_URL = "https://pawchive.pw"

        fun normalizeBaseUrl(raw: String): String {
            val trimmed = raw.trim().trimEnd('/')
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else if (trimmed.isNotBlank()) {
                "https://$trimmed"
            } else {
                DEFAULT_BASE_URL
            }
            val parsed = withScheme.toHttpUrlOrNull() ?: return DEFAULT_BASE_URL
            return "${parsed.scheme}://${parsed.host}"
        }
    }
}

class AppPreferences(private val context: Context) {

    private object Keys {
        val BASE_URL = stringPreferencesKey("base_url")
        val USE_LOW_RES_IMG = booleanPreferencesKey("use_low_res_img")
        val FALLBACK_LOW_RES_IMG = booleanPreferencesKey("fallback_low_res_img")
        val INCLUDE_ZIP_IMAGES = booleanPreferencesKey("include_zip_images")
        val SHOW_FANCARDS = booleanPreferencesKey("show_fancards")
        val POST_DATE_PREF = stringPreferencesKey("post_date_pref")
        val CREATOR_POST_PAGES = intPreferencesKey("creator_post_pages")
        val READER_MODE = stringPreferencesKey("reader_mode")
        val AUTO_PLAY_VIDEOS = booleanPreferencesKey("auto_play_videos")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SYNC_MUTATIONS = booleanPreferencesKey("sync_mutations")
        val LAST_SYNC_MS = longPreferencesKey("last_sync_ms")
        val ACCOUNT_LOGGED_IN = booleanPreferencesKey("account_logged_in")
    }

    val settingsFlow: Flow<UserSettings> = context.dataStore.data.map { prefs ->
        UserSettings(
            baseUrl = prefs[Keys.BASE_URL] ?: UserSettings.DEFAULT_BASE_URL,
            useLowResImg = prefs[Keys.USE_LOW_RES_IMG] ?: false,
            fallbackLowResImg = prefs[Keys.FALLBACK_LOW_RES_IMG] ?: true,
            includeZipImages = prefs[Keys.INCLUDE_ZIP_IMAGES] ?: false,
            showFancards = prefs[Keys.SHOW_FANCARDS] ?: false,
            postDatePref = PostDatePref.fromValue(prefs[Keys.POST_DATE_PREF]),
            creatorPostPages = (prefs[Keys.CREATOR_POST_PAGES] ?: 2).coerceIn(1, 20),
            readerMode = ReaderMode.fromValue(prefs[Keys.READER_MODE]),
            autoPlayVideos = prefs[Keys.AUTO_PLAY_VIDEOS] ?: true,
            themeMode = ThemeMode.fromValue(prefs[Keys.THEME_MODE]),
            syncMutationsToAccount = prefs[Keys.SYNC_MUTATIONS] ?: true,
            lastSyncEpochMs = prefs[Keys.LAST_SYNC_MS] ?: 0L,
            accountLoggedIn = prefs[Keys.ACCOUNT_LOGGED_IN] ?: false,
        )
    }

    @Volatile
    var cachedSettings: UserSettings = UserSettings()
        private set

    suspend fun getCurrent(): UserSettings {
        val current = settingsFlow.first()
        cachedSettings = current
        return current
    }

    fun updateCache(settings: UserSettings) {
        cachedSettings = settings
    }

    suspend fun setBaseUrl(raw: String) {
        val normalized = UserSettings.normalizeBaseUrl(raw)
        context.dataStore.edit { it[Keys.BASE_URL] = normalized }
        cachedSettings = cachedSettings.copy(baseUrl = normalized)
    }

    suspend fun setUseLowResImg(enabled: Boolean) {
        context.dataStore.edit { it[Keys.USE_LOW_RES_IMG] = enabled }
        cachedSettings = cachedSettings.copy(useLowResImg = enabled)
    }

    suspend fun setFallbackLowResImg(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FALLBACK_LOW_RES_IMG] = enabled }
        cachedSettings = cachedSettings.copy(fallbackLowResImg = enabled)
    }

    suspend fun setIncludeZipImages(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INCLUDE_ZIP_IMAGES] = enabled }
        cachedSettings = cachedSettings.copy(includeZipImages = enabled)
    }

    suspend fun setShowFancards(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_FANCARDS] = enabled }
        cachedSettings = cachedSettings.copy(showFancards = enabled)
    }

    suspend fun setPostDatePref(pref: PostDatePref) {
        context.dataStore.edit { it[Keys.POST_DATE_PREF] = pref.value }
        cachedSettings = cachedSettings.copy(postDatePref = pref)
    }

    suspend fun setCreatorPostPages(pages: Int) {
        val clamped = pages.coerceIn(1, 20)
        context.dataStore.edit { it[Keys.CREATOR_POST_PAGES] = clamped }
        cachedSettings = cachedSettings.copy(creatorPostPages = clamped)
    }

    suspend fun setReaderMode(mode: ReaderMode) {
        context.dataStore.edit { it[Keys.READER_MODE] = mode.value }
        cachedSettings = cachedSettings.copy(readerMode = mode)
    }

    suspend fun setAutoPlayVideos(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_PLAY_VIDEOS] = enabled }
        cachedSettings = cachedSettings.copy(autoPlayVideos = enabled)
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.value }
        cachedSettings = cachedSettings.copy(themeMode = mode)
    }

    suspend fun setSyncMutationsToAccount(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SYNC_MUTATIONS] = enabled }
        cachedSettings = cachedSettings.copy(syncMutationsToAccount = enabled)
    }

    suspend fun setSyncStatus(loggedIn: Boolean, lastSyncMs: Long? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.ACCOUNT_LOGGED_IN] = loggedIn
            if (lastSyncMs != null) {
                prefs[Keys.LAST_SYNC_MS] = lastSyncMs
            }
        }
        cachedSettings = cachedSettings.copy(
            accountLoggedIn = loggedIn,
            lastSyncEpochMs = lastSyncMs ?: cachedSettings.lastSyncEpochMs,
        )
    }
}
