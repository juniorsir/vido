package io.github.juniorsir.vido

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import io.github.juniorsir.vido.data.storage.MediaStoragePublisher
import io.github.juniorsir.vido.engine.EngineManager
import io.github.juniorsir.vido.service.DownloadForegroundService
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class VidoApplication : Application(), ImageLoaderFactory {

    @Inject lateinit var engineManager: EngineManager
    @Inject lateinit var storagePublisher: MediaStoragePublisher

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DownloadForegroundService.createNotificationChannels(this)
        // Verify engine availability without eagerly extracting ~137 MB of runtimes onto disk at first launch
        appScope.launch {
            delay(250L)
            storagePublisher.cleanupToolboxWorkspace()
            engineManager.verifyStandbyOrInstalled()
        }
    }

    // Cap thumbnail memory & disk usage so Vido stays light on device storage
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(16L * 1024L * 1024L) // 16 MB cap
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
