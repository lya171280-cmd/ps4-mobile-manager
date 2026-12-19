package com.ps4mobile.manager.integration

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.TimeUnit

class ReadOnlyProbeTest {
    @Test fun validatesEndpoint() {
        assertEquals("http://console.local:12800/api/v2/system", systemUrl("console.local", 12800).toString())
        for (host in listOf("user@console", "http://console", "console/path", "bad..host")) {
            assertThrows(IllegalArgumentException::class.java) { systemUrl(host, 12800) }
        }
        assertThrows(IllegalArgumentException::class.java) { systemUrl("console", 0) }
    }

    @Test fun onlyReadsSystemAndNeverInfersInstallSupport() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"status":"success","data":{"title_id":"RPIN00001","name":"Remote PKG Installer NextGen","version":"0.0.10"}}"""))
            val result = ReadOnlyProbe().check(ConsoleEndpoint(server.hostName, server.port))
            assertEquals(ProbeState.SERVICE_REPORTED, result.state)
            assertEquals(Capability.NotChecked, result.installation)
            val request = requireNotNull(server.takeRequest(1, TimeUnit.SECONDS))
            assertEquals("GET", request.method)
            assertEquals("/api/v2/system", request.path)
            assertEquals(0L, request.bodySize)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun doesNotFollowRedirectToAnInstallPath() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setResponseCode(302).addHeader("Location", "/api/install"))
            assertEquals(ProbeState.SERVICE_UNAVAILABLE, ReadOnlyProbe().check(ConsoleEndpoint(server.hostName, server.port)).state)
            assertEquals(1, server.requestCount)
        }
    }

    @Test fun timeoutIsNotReportedAsCompatibility() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
            val client = OkHttpClient.Builder().callTimeout(300, TimeUnit.MILLISECONDS).build()
            assertEquals(ProbeState.TIMEOUT, ReadOnlyProbe(client).check(ConsoleEndpoint(server.hostName, server.port)).state)
        }
    }
}
