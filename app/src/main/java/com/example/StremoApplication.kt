package com.example

import android.app.ActivityManager
import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.domain.repository.MediaRepository
import com.example.domain.repository.PluginRepositoryStore
import com.example.domain.repository.SettingsRepository
import com.example.platform.StremoCrashHandler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class StremoApplication : Application(), ImageLoaderFactory {
  @Inject lateinit var mediaRepository: MediaRepository
  @Inject lateinit var pluginRepositoryStore: PluginRepositoryStore
  @Inject lateinit var settingsRepository: SettingsRepository

  private val startupExceptionHandler =
    CoroutineExceptionHandler { _, throwable ->
      Log.e(TAG, "Startup task failed: ${throwable.javaClass.simpleName}")
      StremoCrashHandler.recordNonFatalOrCrash(this, "StremoStartup", throwable)
    }

  private val appScope =
    CoroutineScope(SupervisorJob() + Dispatchers.IO + startupExceptionHandler)

  override fun onCreate() {
    super.onCreate()
    StremoCrashHandler.install(this)
    appScope.launch {
      runCatching { settingsRepository.ensureInitialized() }
      runCatching { mediaRepository.ensureSeeded() }
      runCatching { pluginRepositoryStore.ensureSeeded() }
      runCatching { pluginRepositoryStore.discoverAndRefreshAll() }
    }
  }

  override fun newImageLoader(): ImageLoader {
    val activityManager = getSystemService(ACTIVITY_SERVICE) as? ActivityManager
    val isLowRam = activityManager?.isLowRamDevice == true
    val memoryPercent = if (isLowRam) 0.14 else 0.22

    return ImageLoader.Builder(this)
      .memoryCache {
        MemoryCache.Builder(this)
          .maxSizePercent(memoryPercent)
          .build()
      }
      .diskCache {
        DiskCache.Builder()
          .directory(cacheDir.resolve("stremo_image_cache"))
          .maxSizeBytes(if (isLowRam) 32L * 1024L * 1024L else 64L * 1024L * 1024L)
          .build()
      }
      .crossfade(!isLowRam)
      .respectCacheHeaders(false)
      .build()
  }

  companion object {
    private const val TAG = "StremoApp"
  }
}
