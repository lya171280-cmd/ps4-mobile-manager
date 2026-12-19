package com.ps4mobile.manager.transfer

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class FtpUploadTest {
    private class Fixture(private val stou: Boolean = true, private val writable: Boolean = true,
                          private val refuse: Boolean = false, private val interrupt: Boolean = false,
                          private val slow: Boolean = false, private val requireAuth: Boolean = false,
                          private val reportedSize: Long? = null) : AutoCloseable {
        private val loopback = InetAddress.getByName("127.0.0.1")
        private val server = ServerSocket(0, 8, loopback)
        private val workers = CopyOnWriteArrayList<Thread>()
        private val connections = CopyOnWriteArrayList<Socket>()
        val target = FtpTarget("127.0.0.1", server.localPort)
        val commands = CopyOnWriteArrayList<String>()
        val accepted = CountDownLatch(1)
        val existing = byteArrayOf(100, 20, 30)
        @Volatile var receivedBytes = 0L
        @Volatile var receivedHash: ByteArray? = null
        private val acceptor = thread(isDaemon = true) {
            try { while (!server.isClosed) {
                val socket = server.accept(); connections += socket
                workers += thread(isDaemon = true) { runCatching { serve(socket) } }
            } } catch (_: IOException) { }
        }
        private fun serve(socket: Socket) {
            var passive: ServerSocket? = null
            var authenticated = !requireAuth
            socket.use { peer ->
                val input = peer.getInputStream().bufferedReader(Charsets.US_ASCII)
                val out = peer.getOutputStream()
                fun say(value: String) { out.write((value + "\r\n").toByteArray(Charsets.US_ASCII)); out.flush() }
                say("220 Test fixture")
                try { while (true) {
                    val text = input.readLine() ?: break
                    // Fixture credentials are test data only; record command names, never password values.
                    commands += if (text.startsWith("PASS ")) "PASS" else text
                    val verb = text.substringBefore(' ')
                    if (!authenticated && verb !in setOf("USER", "PASS")) { say("530 Login required"); continue }
                    when (verb) {
                        "USER" -> say("331 Password required")
                        "PASS" -> { authenticated = true; say("230 Logged in") }
                        "FEAT" -> say("211-Features\r\n MLST type*;perm*;\r\n SIZE\r\n REST STREAM\r\n${if (stou) " STOU\r\n" else ""}211 End")
                        "PWD" -> say("257 \"/fixture\"")
                        "MLST" -> say("250-Listing\r\n type=cdir;perm=${if (writable) "ec" else "e"}; .\r\n250 End")
                        "EPSV" -> {
                            passive?.close(); passive = ServerSocket(0, 1, loopback).also { it.soTimeout = 5_000 }
                            say("229 Entering Extended Passive Mode (|||${passive.localPort}|)")
                        }
                        "MLSD" -> {
                            say("150 Listing")
                            requireNotNull(passive).accept().use { data ->
                                data.getOutputStream().write("type=dir;perm=${if (writable) "ec" else "e"}; uploads\r\ntype=file;perm=r; existing.pkg\r\n".toByteArray())
                            }
                            say("226 Listed")
                        }
                        "CWD", "TYPE" -> say("250 OK")
                        "STOU" -> {
                            if (refuse) { say("550 Read-only"); continue }
                            say("150 FILE: unique-1.pkg")
                            requireNotNull(passive).accept().use { data ->
                                accepted.countDown()
                                if (interrupt) { data.setSoLinger(true, 0); peer.close(); return }
                                val digest = MessageDigest.getInstance("SHA-256")
                                val buf = ByteArray(8192)
                                val source = data.getInputStream()
                                var size = 0L
                                while (true) {
                                    val n = source.read(buf)
                                    if (n < 0) break
                                    if (slow) Thread.sleep(8)
                                    digest.update(buf, 0, n); size += n
                                }
                                receivedBytes = size; receivedHash = digest.digest()
                            }
                            say("226 Stored")
                        }
                        "SIZE" -> say("213 ${reportedSize ?: receivedBytes}")
                        else -> say("500 Unexpected")
                    }
                } } finally { passive?.close() }
            }
        }
        override fun close() { server.close(); connections.forEach { runCatching { it.close() } }; acceptor.join(1_000); workers.forEach { it.join(200) } }
    }
    private val noLogin = FtpLogin()
    private fun dir() = FtpDirectory("uploads", true, "/fixture")
    private suspend fun failure(expected: UploadError, block: suspend () -> Unit) {
        try { block(); fail("Expected $expected") } catch (e: UploadFailure) { assertEquals(expected, e.reason) }
    }

    @Test fun binaryUniqueUploadLeavesExistingNameUntouched() = runBlocking {
        Fixture().use { server ->
            val bytes = byteArrayOf(0, 13, 10, -1, 42)
            val ftp = FtpUpload()
            val listing = ftp.browse(server.target, noLogin)
            val result = ftp.send(server.target, noLogin, listing.directories.last(), bytes.size.toLong(), { ByteArrayInputStream(bytes) }) { }
            assertEquals(bytes.size.toLong(), result.bytes)
            assertTrue(result.sizeMatched)
            assertFalse(result.resumeVerified)
            assertArrayEquals(MessageDigest.getInstance("SHA-256").digest(bytes), server.receivedHash)
            assertArrayEquals(byteArrayOf(100, 20, 30), server.existing)
            assertTrue(server.commands.contains("STOU"))
            assertTrue(server.commands.none { it.startsWith("STOR") || it.startsWith("REST") || it.startsWith("DELE") || it.startsWith("RN") || it.startsWith("USER") })
        }
    }

    @Test fun largeSourceIsStreamedInBoundedChunksWithAccurateLongByteCounts() = runBlocking {
        Fixture(slow = true).use { server ->
            val length = 6_000_000L
            val observed = mutableListOf<UploadProgress>()
            var remaining = length
            val source = object : InputStream() {
                override fun read(): Int = error("Bulk streaming expected")
                override fun read(buf: ByteArray, off: Int, len: Int): Int {
                    assertTrue(len <= 64 * 1024)
                    if (remaining == 0L) return -1
                    val n = minOf(remaining, len.toLong()).toInt()
                    buf.fill(0x42, off, off + n); remaining -= n; return n
                }
            }
            val receipt = FtpUpload().send(server.target, noLogin, dir(), length, { source }) { observed.add(it) }
            assertEquals(length, receipt.bytes)
            assertEquals(length, server.receivedBytes)
            assertEquals(length, observed.last().bytes)
            assertTrue(observed.zipWithNext().all { (a,b) -> a.bytes <= b.bytes })
            assertTrue(observed.all { it.bytesPerSecond > 0 })
        }
    }

    @Test fun capabilityAndDirectoryGatesNeverAttemptUnsafeFallback() = runBlocking {
        Fixture(stou = false).use { server ->
            failure(UploadError.UNSUPPORTED) { FtpUpload().send(server.target, noLogin, dir(), 1, { error("No read") }) {} }
            assertTrue(server.commands.none { it.startsWith("STO") || it.startsWith("REST") })
        }
        Fixture(writable = false).use { server ->
            failure(UploadError.DESTINATION_CHANGED) { FtpUpload().send(server.target, noLogin, dir(), 1, { error("No read") }) {} }
            assertFalse(server.commands.contains("STOU"))
        }
    }

    @Test fun writeRefusalAndConnectionInterruptionAreFailures() = runBlocking {
        Fixture(refuse = true).use { server ->
            failure(UploadError.STORE_REFUSED) { FtpUpload().send(server.target, noLogin, dir(), 1, { ByteArrayInputStream(byteArrayOf(1)) }) {} }
        }
        Fixture(interrupt = true).use { server ->
            failure(UploadError.INTERRUPTED) { FtpUpload().send(server.target, noLogin, dir(), 1, { ByteArrayInputStream(byteArrayOf(1)) }) {} }
        }
    }

    @Test fun sourceReadFailureAndRemoteSizeMismatchAreNotSuccesses() = runBlocking {
        Fixture().use { server ->
            failure(UploadError.SOURCE) {
                FtpUpload().send(server.target, noLogin, dir(), 1, { object : InputStream() {
                    override fun read(): Int = throw IOException("source fixture")
                } }) {}
            }
        }
        Fixture(reportedSize = 2).use { server ->
            failure(UploadError.SIZE_MISMATCH) { FtpUpload().send(server.target, noLogin, dir(), 1, { ByteArrayInputStream(byteArrayOf(1)) }) {} }
        }
    }

    @Test fun cancellationClosesSocketsAndDoesNotResume() = runBlocking {
        Fixture(slow = true).use { server ->
            val source = object : InputStream() {
                @Volatile var closed = false
                override fun read(): Int = if (closed) -1 else 1
                override fun read(buf: ByteArray, off: Int, len: Int): Int {
                    if (closed) return -1
                    buf.fill(1, off, off + len); return len
                }
                override fun close() { closed = true }
            }
            val job = launch { FtpUpload().send(server.target, noLogin, dir(), null, { source }) {}; fail("No success after cancellation") }
            assertTrue(withContext(Dispatchers.IO) { server.accepted.await(4, TimeUnit.SECONDS) })
            job.cancelAndJoin()
            assertTrue(source.closed)
            assertTrue(server.commands.none { it.startsWith("REST") || it.startsWith("STOR") || it.startsWith("APPE") })
        }
    }

    @Test fun explicitCredentialsOnlyAndSpeedMath() = runBlocking {
        Fixture(requireAuth = true).use { server ->
            failure(UploadError.AUTH_REQUIRED) { FtpUpload().browse(server.target, noLogin) }
            assertTrue(server.commands.none { it.startsWith("USER") || it.startsWith("PASS") })
            assertTrue(FtpUpload().browse(server.target, FtpLogin("test", "secret")).directories.isNotEmpty())
            assertTrue(server.commands.contains("PASS"))
        }
        val v = progress(5_000_000_000L, 10_000_000_000L, 2_000_000_000L)
        assertEquals(0.5f, v.fraction!!, 0.0f)
        assertEquals(2_500_000_000.0, v.bytesPerSecond, 0.01)
        assertEquals(2L, v.secondsRemaining)
    }
}
