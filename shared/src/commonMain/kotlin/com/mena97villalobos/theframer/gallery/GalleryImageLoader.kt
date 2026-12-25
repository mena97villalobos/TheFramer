package com.mena97villalobos.theframer.gallery

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import com.mena97villalobos.designsystem.core.prefersReducedMotion
import okio.FileSystem

/** Room for some 2,000 thumbnails and previews: a gallery seen once shows its pictures without a connection. */
private const val DISK_CACHE_BYTES = 250L * 1024 * 1024

/** Coil's own name for its folder, so that what an earlier version left there is reused or cleaned away. */
private const val DISK_CACHE_FOLDER = "coil3_disk_cache"

/** The image loader every picture on the screen comes through, on [galleryImageHttp]. */
internal fun galleryImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components { add(KtorNetworkFetcherFactory(httpClient = { galleryImageHttp })) }
    .diskCache {
        DiskCache.Builder()
            .directory(FileSystem.SYSTEM_TEMPORARY_DIRECTORY / DISK_CACHE_FOLDER)
            .maxSizeBytes(DISK_CACHE_BYTES)
            .build()
    }
    .crossfade(!prefersReducedMotion())
    .build()
