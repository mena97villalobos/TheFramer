package com.mena97villalobos.theframer.gallery

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient
import io.ktor.client.plugins.UserAgent

/** The image loader the gallery's thumbnails come through: Coil on Ktor, sending [galleryUserAgent]. */
internal fun galleryImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(KtorNetworkFetcherFactory(httpClient = { HttpClient { install(UserAgent) { agent = galleryUserAgent } } }))
    }
    .build()
