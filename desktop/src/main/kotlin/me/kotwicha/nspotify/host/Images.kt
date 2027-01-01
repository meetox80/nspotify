package me.kotwicha.nspotify.host

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.size.Precision
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import okio.Path.Companion.toOkioPath
import java.io.File

private const val MEMORY_BYTES = 256L * 1024 * 1024
private const val DISK_BYTES = 512L * 1024 * 1024
private const val PRELOAD_PIXELS = 400
private const val PARALLEL = 6

object Images {
    fun setup() {
        SingletonImageLoader.setSafe { context ->
            ImageLoader.Builder(context)
                .memoryCache { MemoryCache.Builder().maxSizeBytes(MEMORY_BYTES).build() }
                .diskCache { DiskCache.Builder().directory(File(Paths.cache, "images").toOkioPath()).maxSizeBytes(DISK_BYTES).build() }
                .build()
        }
    }

    suspend fun preload(context: PlatformContext, urls: List<String>) = coroutineScope {
        val loader = SingletonImageLoader.get(context)
        val slots = Semaphore(PARALLEL)
        urls.distinct().forEach { url ->
            launch {
                slots.withPermit {
                    loader.execute(
                        ImageRequest.Builder(context).data(url).size(PRELOAD_PIXELS).precision(Precision.INEXACT).build(),
                    )
                }
            }
        }
    }
}
