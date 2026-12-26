package com.mena97villalobos.theframer.tv.fake

import org.junit.Assume
import java.io.File
import kotlin.test.Test

/*
 * Runs the fake Frame TV for a manual emulator demo. Skipped unless THEFRAMER_FAKE_TV_HOLD_SECONDS is set.
 *
 * From the repository root (--rerun, or Gradle may answer from its cache and skip the run):
 *
 *   THEFRAMER_FAKE_TV_HOLD_SECONDS=600 THEFRAMER_FAKE_TV_ADVERTISED_HOST=10.0.2.2 \
 *     ./gradlew :shared:testAndroidHostTest --tests '*FakeFrameTvHold*' --rerun -i
 *
 * Then, in a debug build on the emulator: Connect your TV, Enter the address instead, turn on "Plain connection (fake
 * TV)", type 10.0.2.2 and Connect. The fake waits 3 s before allowing the first pairing, as if someone pressed Allow.
 *
 * When uploads work but thumbnails never come, look with lsof whether the emulator's own process listens on the same
 * port at 127.0.0.1: it then gets the connection. Start the fake again for another port.
 *
 * Optional: THEFRAMER_FAKE_TV_WS_PORT (default 8002), THEFRAMER_FAKE_TV_HTTP_PORT (default 8001),
 * THEFRAMER_FAKE_TV_UPLOAD_PORT (default 0, any free port), THEFRAMER_FAKE_TV_ADVERTISED_HOST (default 127.0.0.1;
 * the emulator reaches the host as 10.0.2.2), THEFRAMER_FAKE_TV_SECURED=true for a TLS upload socket,
 * THEFRAMER_FAKE_TV_API_VERSION (default 5.0.0.0; 6.0.0.0 lists slideshow intervals), THEFRAMER_FAKE_TV_NAME,
 * THEFRAMER_FAKE_TV_CONFIRMS=true to say that a picture is showing, as the 2026 Frame does, and
 * THEFRAMER_FAKE_TV_SEED_DIR, a folder of .jpg files put in My Photos at start, the first one also in Favourites.
 * It binds 0.0.0.0, so stop it when the demo is over.
 */
class FakeFrameTvHold {
    @Test
    fun holdForEmulatorDemo() {
        val seconds = System.getenv("THEFRAMER_FAKE_TV_HOLD_SECONDS")?.toLongOrNull()
        Assume.assumeTrue("THEFRAMER_FAKE_TV_HOLD_SECONDS is not set", seconds != null)
        checkNotNull(seconds)
        val tv = FakeFrameTv(
            bindHost = "0.0.0.0",
            wsPortRequested = env("THEFRAMER_FAKE_TV_WS_PORT")?.toIntOrNull() ?: DEFAULT_WS_PORT,
            httpPortRequested = env("THEFRAMER_FAKE_TV_HTTP_PORT")?.toIntOrNull() ?: DEFAULT_HTTP_PORT,
            uploadPortRequested = env("THEFRAMER_FAKE_TV_UPLOAD_PORT")?.toIntOrNull() ?: 0,
            advertisedHost = env("THEFRAMER_FAKE_TV_ADVERTISED_HOST") ?: "127.0.0.1",
            behaviour = FakeFrameTv.Behaviour(
                pairingDelayMillis = PAIRING_DELAY_MILLIS,
                securedUpload = env("THEFRAMER_FAKE_TV_SECURED") == "true",
                apiVersion = env("THEFRAMER_FAKE_TV_API_VERSION") ?: "5.0.0.0",
                answerSelect = env("THEFRAMER_FAKE_TV_CONFIRMS") == "true",
                name = env("THEFRAMER_FAKE_TV_NAME") ?: "Fake Frame",
            ),
        ).start()
        env("THEFRAMER_FAKE_TV_SEED_DIR")?.let { seed(tv, File(it)) }
        tv.use {
            println("Fake Frame TV: ws ${it.wsPort}, http ${it.httpPort}, upload ${it.uploadPort}, for $seconds s")
            val end = System.currentTimeMillis() + seconds * MILLIS_PER_SECOND
            var reported = it.uploads.size
            while (System.currentTimeMillis() < end) {
                Thread.sleep(POLL_MILLIS)
                if (it.uploads.size > reported) {
                    reported = it.uploads.size
                    val last = it.uploads.last()
                    println("Fake Frame TV: received ${last.contentId}, ${last.bytes.size} bytes")
                }
            }
        }
    }

    private fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }

    private fun seed(tv: FakeFrameTv, folder: File) {
        val files = folder.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedBy { it.name }
        files.forEachIndexed { index, file ->
            val contentId = "MY_F%04d".format(SEED_FIRST_ID + index)
            tv.uploads += FakeFrameTv.Upload(contentId, file.readBytes(), "jpg")
            tv.library.photos += contentId
            if (index == 0) tv.library.favourites += contentId
        }
        println("Fake Frame TV: seeded ${files.size} pictures from $folder")
    }

    private companion object {
        const val DEFAULT_WS_PORT = 8002
        const val DEFAULT_HTTP_PORT = 8001
        const val PAIRING_DELAY_MILLIS = 3_000L
        const val MILLIS_PER_SECOND = 1_000L
        const val POLL_MILLIS = 500L
        const val SEED_FIRST_ID = 9000
    }
}
