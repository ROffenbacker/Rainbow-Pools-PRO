package com.example

import android.app.Application
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.PoolDatabase
import com.example.data.repository.PoolRepository
import com.example.util.LocalWebAdminServer
import com.example.util.NotificationHelper
import com.google.android.gms.maps.MapsInitializer
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class PoolApplication : Application() {

    lateinit var database: PoolDatabase
        private set

    lateinit var repository: PoolRepository
        private set

    lateinit var notificationHelper: NotificationHelper
        private set

    lateinit var localWebAdminServer: LocalWebAdminServer
        private set

    override fun onCreate() {
        super.onCreate()
        // High-concurrency cached Coil loader so Esri / map tiles render fast & persist offline
        val tileDispatcher = Dispatcher().apply {
            maxRequests = 64
            maxRequestsPerHost = 24
        }
        val tileClient = OkHttpClient.Builder()
            .dispatcher(tileDispatcher)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
        val fastImageLoader = ImageLoader.Builder(this)
            .okHttpClient(tileClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_map_tile_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(false)
            .allowRgb565(true)
            .build()
        Coil.setImageLoader(fastImageLoader)

        if (BuildConfig.OPTIONAL_MAPS_API_KEY.isNotBlank()) {
            try {
                MapsInitializer.initialize(applicationContext, MapsInitializer.Renderer.LATEST) { _ -> }
            } catch (_: Exception) {
            }
        }
        database = PoolDatabase.getInstance(this)
        repository = PoolRepository(this, database)
        notificationHelper = NotificationHelper(this)
        notificationHelper.createNotificationChannels()
        localWebAdminServer = LocalWebAdminServer(this, database, repository).apply {
            strictLoopbackToken = true
        }
    }
}
