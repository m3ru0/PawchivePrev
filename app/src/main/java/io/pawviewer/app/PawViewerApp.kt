package io.pawviewer.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.pawviewer.app.data.local.AppDatabase
import io.pawviewer.app.data.network.PawchiveClient
import io.pawviewer.app.data.network.WebViewCookieJar
import io.pawviewer.app.data.prefs.AppPreferences
import io.pawviewer.app.data.repository.PawchiveRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PawViewerApp : Application(), ImageLoaderFactory {

    lateinit var preferences: AppPreferences
        private set
    lateinit var database: AppDatabase
        private set
    lateinit var cookieJar: WebViewCookieJar
        private set
    lateinit var client: PawchiveClient
        private set
    lateinit var repository: PawchiveRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        database = AppDatabase.getInstance(this)
        cookieJar = WebViewCookieJar()
        client = PawchiveClient(this, preferences, cookieJar)
        repository = PawchiveRepository(client, database, preferences)

        appScope.launch {
            preferences.settingsFlow.collect { settings ->
                preferences.updateCache(settings)
            }
        }
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .okHttpClient(client.imageOkHttpClient)
            .crossfade(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_image_cache"))
                    .maxSizeBytes(250L * 1024L * 1024L)
                    .build()
            }
            .build()
}
