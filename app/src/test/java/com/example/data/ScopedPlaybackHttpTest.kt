package com.example.data

import android.net.Uri
import androidx.media3.datasource.DataSpec
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [28])
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class ScopedPlaybackHttpTest {
    @Test fun redirectedEpisodeSegmentsRetainHeadersAndByteRangesWithoutSessionCookies() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "/cdn/episode.jpg")
            .setHeader("Set-Cookie", "provider-session=ignore; Path=/"))
        server.enqueue(MockResponse().setResponseCode(206)
            .setHeader("Content-Type", "image/jpeg")
            .setHeader("Content-Range", "bytes 188-191/564").setBody("data"))
        server.start()
        try {
            val headers = mapOf("User-Agent" to "Episode player", "Referer" to "https://provider.example/",
                "Origin" to "https://provider.example", "Cookie" to "old-session=ignore", "Authorization" to "ignore")
            val source = ScopedPlaybackHttp.factory(headers).createDataSource()
            try {
                val spec = DataSpec.Builder().setUri(Uri.parse(server.url("/episode.jpg").toString()))
                    .setPosition(188).setLength(4).build()
                assertEquals(4L, source.open(spec))
                val data = ByteArray(4)
                assertEquals(4, source.read(data, 0, 4))
                assertEquals("data", data.toString(Charsets.UTF_8))
            } finally { source.close() }
            repeat(2) {
                val request = server.takeRequest()
                assertEquals("bytes=188-191", request.getHeader("Range"))
                assertEquals("Episode player", request.getHeader("User-Agent"))
                assertEquals(headers["Referer"], request.getHeader("Referer"))
                assertEquals(headers["Origin"], request.getHeader("Origin"))
                assertNull(request.getHeader("Cookie"))
                assertNull(request.getHeader("Authorization"))
            }
        } finally { server.shutdown() }
    }

    @Test fun defaultUserAgentMatchesMobileAndRespectsCaseInsensitiveOverrides() {
        assertEquals("Mozilla/5.0 (Linux; Android 16; Mobile)",
            ScopedPlaybackHttp.requestHeaders(emptyMap())["User-Agent"])
        assertEquals(mapOf("user-agent" to "Provider UA"),
            ScopedPlaybackHttp.requestHeaders(mapOf("user-agent" to "Provider UA")))
    }
}
