package com.ps4mobile.manager.integration

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class GoldHenAdapterTest {
    private fun listener() = ServerSocket(0, 2, InetAddress.getByName("127.0.0.1"))

    @Test fun ftp220AndMultilineGreetingAreDetectedWithZeroClientBytes() = runBlocking {
        for (banner in listOf("220 Ready\r\n", "120 Wait\r\n220-FTP ready\r\nnotice\r\n220 Welcome\r\n")) {
            listener().use { server ->
                val done = CountDownLatch(1)
                var clientByte = Int.MIN_VALUE
                val worker = thread(isDaemon = true) {
                    try {
                        server.accept().use { peer ->
                            peer.soTimeout = 4_000
                            peer.getOutputStream().write(banner.toByteArray(Charsets.US_ASCII))
                            clientByte = peer.getInputStream().read()
                        }
                    } finally { done.countDown() }
                }
                val result = GoldHenAdapter().check("127.0.0.1", server.localPort)
                assertEquals(FtpState.DETECTED, result.state)
                assertTrue(result.tcpReached)
                assertEquals(220, result.replyCode)
                assertTrue(requireNotNull(result.responseMillis) >= 0)
                assertEquals(Capability.NotChecked, result.goldHen)
                assertEquals(Capability.NotChecked, result.firmware)
                assertEquals(Capability.NotChecked, result.packageInstall)
                assertTrue(done.await(4, TimeUnit.SECONDS))
                assertEquals(-1, clientByte) // EOF: no USER, PASS, QUIT, or any other application bytes.
                worker.join()
            }
        }
    }

    @Test fun malformedAndUnavailableGreetingsAreNotDetected() = runBlocking {
        for ((banner, expected) in listOf("HTTP/1.1 200 OK\r\n" to FtpState.MALFORMED_GREETING,
            "220 No FTP newline\n" to FtpState.MALFORMED_GREETING, "421 FTP unavailable\r\n" to FtpState.UNAVAILABLE)) {
            listener().use { server ->
                val worker = thread(isDaemon = true) {
                    server.accept().use { it.getOutputStream().write(banner.toByteArray(Charsets.US_ASCII)) }
                }
                val result = GoldHenAdapter().check("127.0.0.1", server.localPort)
                assertEquals(expected, result.state)
                assertTrue(result.tcpReached)
                worker.join()
            }
        }
    }

    @Test fun closedPortIsRefused() = runBlocking {
        val port = listener().use { it.localPort }
        val result = GoldHenAdapter().check("127.0.0.1", port)
        assertEquals(FtpState.REFUSED, result.state)
        assertFalse(result.tcpReached)
    }

    @Test fun invalidOrBlockedEndpointNeverOpensSocket() = runBlocking {
        val adapter = GoldHenAdapter { error("No socket may be created") }
        for ((host, port) in listOf("10.0.0.999" to 2121, "http://console.local" to 2121, "8.8.8.8" to 2121,
            "127.0.0.1" to 9090, "127.0.0.1" to 12800, "127.0.0.1" to 3232)) {
            assertEquals(FtpState.INVALID_ADDRESS, adapter.check(host, port).state)
        }
    }

    @Test fun noRouteReportsUnreachable() = runBlocking {
        val adapter = GoldHenAdapter {
            object : Socket() {
                override fun connect(endpoint: SocketAddress?, timeout: Int) { throw NoRouteToHostException("fixture") }
            }
        }
        assertEquals(FtpState.UNREACHABLE, adapter.check("127.0.0.1", 2121).state)
    }

    @Test fun silentPeerTimesOutWithoutSendingBytes() = runBlocking {
        listener().use { server ->
            var clientByte = Int.MIN_VALUE
            val done = CountDownLatch(1)
            val worker = thread(isDaemon = true) {
                try { server.accept().use { it.soTimeout = 7_000; clientByte = it.getInputStream().read() } }
                finally { done.countDown() }
            }
            val result = GoldHenAdapter().check("127.0.0.1", server.localPort)
            assertEquals(FtpState.TIMEOUT, result.state)
            assertTrue(result.tcpReached)
            assertTrue(done.await(4, TimeUnit.SECONDS))
            assertEquals(-1, clientByte)
            worker.join()
        }
    }

    @Test fun cancellationClosesSocketAndDoesNotEmitAResultOrBytes() = runBlocking {
        listener().use { server ->
            val accepted = CountDownLatch(1)
            val done = CountDownLatch(1)
            var clientByte = Int.MIN_VALUE
            val worker = thread(isDaemon = true) {
                try {
                    server.accept().use {
                        it.soTimeout = 6_000
                        accepted.countDown()
                        clientByte = it.getInputStream().read()
                    }
                } finally { done.countDown() }
            }
            val job = launch { GoldHenAdapter().check("127.0.0.1", server.localPort); fail("Cancelled check emitted a result") }
            assertTrue(withContext(Dispatchers.IO) { accepted.await(3, TimeUnit.SECONDS) })
            job.cancelAndJoin()
            assertTrue(job.isCancelled)
            assertTrue(done.await(3, TimeUnit.SECONDS))
            assertEquals(-1, clientByte)
            worker.join()
        }
    }

    @Test fun validatesDirectHostAndPortWithoutAProfile() {
        assertEquals(GoldHenEndpoint("192.168.0.20", 2121), goldHenEndpoint("192.168.0.20", "2121"))
        assertEquals(GoldHenEndpoint("console.local", 2222), goldHenEndpoint("console.local", "٢٢٢٢"))
        assertNull(goldHenEndpoint("", "2121"))
        assertNull(goldHenEndpoint("192.168.0.999", "2121"))
        assertNull(goldHenEndpoint("192.168.0.20:2121", "2121"))
        for (port in listOf("", "0", "65536", "21a", "12800", "9090")) {
            assertNull(goldHenEndpoint("192.168.0.20", port))
        }
    }

    @Test fun hostnameUsesResolvedLocalIpAndExactChosenPort() = runBlocking {
        listener().use { server ->
            val worker = thread(isDaemon = true) {
                server.accept().use { it.getOutputStream().write("220 Ready\r\n".toByteArray(Charsets.US_ASCII)) }
            }
            val adapter = GoldHenAdapter(resolve = { host ->
                assertEquals("console.local", host)
                listOf(InetAddress.getByName("8.8.8.8"), InetAddress.getByName("127.0.0.1"))
            })
            assertEquals(FtpState.DETECTED, adapter.check("console.local", server.localPort).state)
            worker.join()
        }
    }

    @Test fun publicOnlyHostnameResolutionDoesNotConnect() = runBlocking {
        val adapter = GoldHenAdapter(resolve = { listOf(InetAddress.getByName("8.8.8.8")) })
        assertEquals(FtpState.ADDRESS_UNAVAILABLE, adapter.check("console.local").state)
    }

}
