package com.ps4mobile.manager.integration

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.NoRouteToHostException
import java.net.InetAddress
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
        for (host in listOf("user@console", "http://console", "console/path", "bad..host", "192.168.0.999", "192.168.1", "192.168.001.1")) {
            assertThrows(IllegalArgumentException::class.java) { systemUrl(host, 12800) }
        }
        assertThrows(IllegalArgumentException::class.java) { systemUrl("console", 0) }
    }

    @Test fun onlyReadsSystemAndNeverInfersInstallSupport() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"status":"success","data":{"title_id":"RPIN00001","name":"Remote PKG Installer NextGen","version":"0.0.10"}}"""))
            val result = ReadOnlyProbe().check(ConsoleEndpoint(server.hostName, server.port))
            assertEquals(ProbeState.SERVICE_REPORTED, result.state)
            assertEquals(200, result.httpCode)
            assertTrue(requireNotNull(result.responseMillis) >= 0)
            assertEquals(Capability.NotChecked, result.installation)
            assertEquals(Capability.NotChecked, result.firmware)
            assertEquals(Capability.NotChecked, result.goldHen)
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

    @Test fun malformedAndOversizedResponsesDoNotReportService() = runBlocking {
        MockWebServer().use { server ->
            val endpoint = ConsoleEndpoint(server.hostName, server.port)
            for (body in listOf("not JSON", "{}", "x".repeat(8193))) {
                server.enqueue(MockResponse().setBody(body))
                val result = ReadOnlyProbe().check(endpoint)
                assertEquals(ProbeState.INVALID_RESPONSE, result.state)
                assertEquals(200, result.httpCode)
                assertEquals(Capability.NotChecked, result.firmware)
            }
        }
    }

    @Test fun closedLoopbackPortHasNoHttpResponse() = runBlocking {
        val server = MockWebServer()
        server.start(InetAddress.getByName("127.0.0.1"), 0)
        val port = server.port
        server.shutdown()
        val result = ReadOnlyProbe().check(ConsoleEndpoint("127.0.0.1", port))
        assertEquals(ProbeState.CONNECTION_REFUSED, result.state)
        assertNull(result.responseMillis)
        assertNull(result.httpCode)
    }

    @Test fun noRouteHasNoHttpResponse() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { throw NoRouteToHostException("fixture") }.build()
        val result = ReadOnlyProbe(client).check(ConsoleEndpoint("192.0.2.1", 12800))
        assertEquals(ProbeState.UNREACHABLE, result.state)
        assertNull(result.httpCode)
    }

    @Test fun invalidAddressProducesNoRequest() = runBlocking {
        assertEquals(ProbeState.INVALID_ENDPOINT, ReadOnlyProbe().check(ConsoleEndpoint("999.0.0.1", 12800)).state)
    }

    @Test fun cancellingInFlightRequestCancelsSocketAndAllowsManualRetry() = runBlocking {
        MockWebServer().use { server ->
            server.start(InetAddress.getByName("127.0.0.1"), 0)
            server.enqueue(MockResponse().setHeadersDelay(2, TimeUnit.SECONDS).setBody("{}"))
            val probe = ReadOnlyProbe()
            val endpoint = ConsoleEndpoint("127.0.0.1", server.port)
            val job = launch { probe.check(endpoint); fail("Cancelled call must not publish a result") }
            val request = withContext(Dispatchers.IO) { server.takeRequest(2, TimeUnit.SECONDS) }
            assertNotNull(request)
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            server.enqueue(MockResponse().setResponseCode(404))
            assertEquals(ProbeState.SERVICE_UNAVAILABLE, probe.check(endpoint).state)
            assertEquals(2, server.requestCount)
        }
    }
}
