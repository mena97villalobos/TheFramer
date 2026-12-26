package com.mena97villalobos.theframer.tv

import com.mena97villalobos.theframer.tv.protocol.D2dReceiver
import com.mena97villalobos.theframer.tv.protocol.D2dSender
import com.mena97villalobos.theframer.tv.protocol.FrameTvClient
import com.mena97villalobos.theframer.tv.protocol.FrameTvTimeouts
import com.mena97villalobos.theframer.tv.protocol.KtorD2dReceiver
import com.mena97villalobos.theframer.tv.protocol.KtorD2dSender
import com.mena97villalobos.theframer.tv.protocol.SocketSecurer
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.network.sockets.Socket
import io.ktor.network.tls.tls
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.X509TrustManager
import kotlin.coroutines.CoroutineContext

/**
 * Accepts any certificate. The Frame serves a self-signed certificate on 8002 and on its upload socket, and both
 * reference libraries connect with verification off. Used ONLY by [createTvHttpClient] and [TrustAllSocketSecurer],
 * never installed globally.
 */
private object TvTrustManager : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?): Unit =
        throw CertificateException("This client never accepts incoming TLS connections")

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        // The TV's certificate is self-signed and cannot be checked against a CA; only insist that it sent one.
        if (chain.isNullOrEmpty()) throw CertificateException("The TV sent no certificate")
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** An HTTP + WebSocket client for the TV only: OkHttp with certificate and hostname checks off. */
internal fun createTvHttpClient(): HttpClient {
    val sslContext = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(TvTrustManager), SecureRandom())
    }
    return HttpClient(OkHttp) {
        // Without certificate checks this client must never leave the TV: a redirect could name any host.
        followRedirects = false
        engine {
            config {
                sslSocketFactory(sslContext.socketFactory, TvTrustManager)
                hostnameVerifier { _, _ -> true }
                retryOnConnectionFailure(false)
            }
        }
        install(WebSockets)
    }
}

/** Wraps the D2D upload socket in TLS with certificate checks off, for `secured: true` connections. */
internal object TrustAllSocketSecurer : SocketSecurer {
    override suspend fun secure(socket: Socket, context: CoroutineContext): Socket =
        socket.tls(context) { trustManager = TvTrustManager }
}

/** The Android D2D sender: ktor-network TCP, TLS through [TrustAllSocketSecurer]. */
internal fun createD2dSender(): D2dSender = KtorD2dSender(TrustAllSocketSecurer)

/** The client the app uses against a real TV (or the fake one, in tests and debug builds). */
internal fun createFrameTvClient(timeouts: FrameTvTimeouts = FrameTvTimeouts()): FrameTvClient = FrameTvClient(
    http = createTvHttpClient(),
    d2d = createD2dSender(),
    timeouts = timeouts,
    receiver = createD2dReceiver(),
)

/** The Android thumbnail receiver: ktor-network TCP, TLS through [TrustAllSocketSecurer]. */
internal fun createD2dReceiver(): D2dReceiver = KtorD2dReceiver(TrustAllSocketSecurer)
