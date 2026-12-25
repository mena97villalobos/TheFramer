package com.mena97villalobos.theframer.gallery

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp

internal actual val galleryUserAgent: String = "okhttp/${okhttp3.OkHttp.VERSION}"

internal actual fun createGalleryEngine(): HttpClientEngine = OkHttp.create()
