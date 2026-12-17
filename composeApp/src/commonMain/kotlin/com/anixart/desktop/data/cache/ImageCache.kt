package com.anixart.desktop.data.cache

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import com.anixart.desktop.data.session.AppPaths
import com.anixart.desktop.data.session.AppSettings
import okio.Path.Companion.toOkioPath
import java.io.File

object ImageCache {
    val directory: File = File(AppPaths.dataDir, "image-cache")

    fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .diskCache {
                DiskCache.Builder()
                    .directory(directory.toOkioPath())
                    .maxSizeBytes(AppSettings.data.imageCacheMb.coerceAtLeast(50) * 1024L * 1024L)
                    .build()
            }
            .build()

    fun usedBytes(): Long = directory.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun clear() {
        val loader = SingletonImageLoader.get(PlatformContext.INSTANCE)
        loader.memoryCache?.clear()
        loader.diskCache?.clear()
    }
}
