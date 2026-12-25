package com.mena97villalobos.theframer.gallery

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient

/** The image loader the gallery's thumbnails come through: Coil on Ktor, with [GalleryUserAgent]. */
internal fun galleryImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(KtorNetworkFetcherFactory(httpClient = { HttpClient { install(GalleryUserAgent) } }))
    }
    .build()
