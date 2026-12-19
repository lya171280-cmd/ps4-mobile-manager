package com.ps4mobile.manager.transfer

import com.ps4mobile.manager.integration.goldHenEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal data class FtpTarget(val host: String, val port: Int)
internal class FtpLogin(val user: String = "", val password: String = "") {
    override fun toString() = "[redacted]"
}
internal enum class UploadError {
    INVALID_TARGET, CONNECTION, TIMEOUT, PROTOCOL, AUTH_REQUIRED, AUTH_REJECTED, UNSUPPORTED,
    DESTINATION_CHANGED, NOT_WRITABLE, PASSIVE, SOURCE, STORE_REFUSED, INTERRUPTED, SIZE_MISMATCH
}
internal class UploadFailure(val reason: UploadError) : IOException(reason.name)
internal data class FtpDirectory(val child: String?, val canCreate: Boolean, val root: String)
internal data class FtpListing(val directories: List<FtpDirectory>, val restAdvertised: Boolean, val uniqueAdvertised: Boolean)
internal data class UploadReceipt(val bytes: Long, val sizeMatched: Boolean, val resumeVerified: Boolean = false)
internal data class UploadProgress(val bytes: Long, val total: Long?, val bytesPerSecond: Double) {
    val fraction: Float? get() = total?.takeIf { it > 0 }?.let { (bytes.toDouble() / it).coerceIn(0.0, 1.0).toFloat() }
    val secondsRemaining: Long? get() = total?.takeIf { bytesPerSecond > 0 }?.let { ((it - bytes).coerceAtLeast(0) / bytesPerSecond).toLong() }
}
internal fun progress(bytes: Long, total: Long?, elapsedNanos: Long) = UploadProgress(bytes, total,
    if (elapsedNanos > 0) bytes.toDouble() * 1_000_000_000 / elapsedNanos else 0.0)

/** Restricted FTP client. STOU is the only write verb; never substitute STOR/APPE. */
internal class FtpUpload {
    suspend fun browse(target: FtpTarget, login: FtpLogin): FtpListing = execute(target, login) { session ->
        val features = session.features()
        val root = session.directoryPath()
        val current = session.canCreate()
        val entries = session.listDirectories(root)
        FtpListing(listOf(FtpDirectory(null, current, root)) + entries, "REST" in features, "STOU" in features)
    }

    suspend fun send(target: FtpTarget, login: FtpLogin, directory: FtpDirectory, total: Long?,
                     source: () -> InputStream, onProgress: (UploadProgress) -> Unit): UploadReceipt = execute(target, login) { session ->
        val features = session.features()
        if ("STOU" !in features) fail(UploadError.UNSUPPORTED)
        if (session.directoryPath() != directory.root) fail(UploadError.DESTINATION_CHANGED)
        directory.child?.let { child ->
            if (!safeName(child) || session.listDirectories(directory.root).none { it.child == child && it.canCreate }) fail(UploadError.DESTINATION_CHANGED)
            if (!session.command("CWD $child").ok) fail(UploadError.DESTINATION_CHANGED)
        }
        if (!directory.canCreate || !session.canCreate()) fail(UploadError.NOT_WRITABLE)
        if (!session.command("TYPE I").ok) fail(UploadError.UNSUPPORTED)
        val input = try { source() } catch (_: Exception) { fail(UploadError.SOURCE) }
        session.track(input)
        input.use {
            var bytes = 0L
            var last = 0L
            var lastBytes = 0L
            var currentRate = 0.0
            val started = System.nanoTime()
            val data = session.passive()
            val accept = data.use { socket ->
                val reply = session.command("STOU") // no supplied name; server must create a unique file
                if (reply.code !in setOf(125, 150)) fail(UploadError.STORE_REFUSED)
                val buffer = ByteArray(64 * 1024)
                val output = socket.getOutputStream()
                while (true) {
                    val n = try { input.read(buffer) } catch (_: IOException) { fail(UploadError.SOURCE) }
                    if (n < 0) break
                    if (n == 0) continue
                    if (total != null && bytes + n > total) fail(UploadError.SOURCE)
                    output.write(buffer, 0, n)
                    bytes += n
                    session.tick()
                    val elapsed = System.nanoTime() - started
                    if (elapsed - last >= 250_000_000L) {
                        currentRate = progress(bytes - lastBytes, null, elapsed - last).bytesPerSecond
                        onProgress(UploadProgress(bytes, total, currentRate)); last = elapsed; lastBytes = bytes
                    }
                }
                if (total != null && bytes != total) fail(UploadError.SOURCE)
                output.flush()
                reply
            }
            if (session.reply().code !in setOf(226, 250)) fail(UploadError.INTERRUPTED)
            onProgress(UploadProgress(bytes, total, if (last == 0L) progress(bytes, total, System.nanoTime() - started).bytesPerSecond else currentRate))
            val unique = accept.lines.firstNotNullOfOrNull { Regex("(?:125|150) FILE: ([A-Za-z0-9._ -]{1,120})").matchEntire(it)?.groupValues?.get(1) }
            val remote = if ("SIZE" in features && unique != null && safeName(unique)) {
                val size = session.command("SIZE $unique")
                if (size.code == 213) size.lines.first().substringAfter(' ').toLongOrNull() else null
            } else null
            if (remote != null && remote != bytes) fail(UploadError.SIZE_MISMATCH)
            UploadReceipt(bytes, remote == bytes)
        }
    }

    private suspend fun <T> execute(target: FtpTarget, login: FtpLogin, block: (Session) -> T): T {
        val canonical = goldHenEndpoint(target.host, target.port.toString()) ?: fail(UploadError.INVALID_TARGET)
        if (':' !in canonical.host && !canonical.host.all { it.isDigit() || it == '.' }) fail(UploadError.INVALID_TARGET)
        return suspendCancellableCoroutine { continuation ->
            val session = Session(InetAddress.getByName(canonical.host), canonical.port)
            continuation.invokeOnCancellation { session.close() }
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                val watchdog = timer.scheduleAtFixedRate({
                    if (System.nanoTime() - session.lastActivity > TimeUnit.SECONDS.toNanos(20)) session.expire()
                }, 1, 1, TimeUnit.SECONDS)
                try {
                    session.connect(login)
                    continuation.resume(block(session))
                } catch (e: UploadFailure) { continuation.resumeWithException(e) }
                catch (_: SocketTimeoutException) { continuation.resumeWithException(UploadFailure(UploadError.TIMEOUT)) }
                catch (_: IOException) { continuation.resumeWithException(UploadFailure(
                    if (session.expired) UploadError.TIMEOUT else if (session.connected) UploadError.INTERRUPTED else UploadError.CONNECTION)) }
                catch (_: RuntimeException) { continuation.resumeWithException(UploadFailure(UploadError.SOURCE)) }
                finally { watchdog.cancel(false); session.close() }
            })
        }
    }

    private class Session(private val ip: InetAddress, private val port: Int) {
        private val resources = mutableListOf<AutoCloseable>()
        private var closed = false
        @Volatile var expired = false; private set
        @Volatile var connected = false; private set
        @Volatile var lastActivity = System.nanoTime(); private set
        private lateinit var control: Socket
        private lateinit var reader: InputStream
        fun tick() { lastActivity = System.nanoTime() }
        fun expire() { expired = true; close() }
        fun track(item: AutoCloseable) {
            synchronized(resources) {
                if (closed) { runCatching { item.close() }; throw EOFException() }
                resources.add(item)
            }
        }
        fun close() {
            val items = synchronized(resources) { closed = true; resources.toList().also { resources.clear() } }
            items.filterIsInstance<Socket>().forEach { runCatching { it.close() } }
            items.filterNot { it is Socket }.forEach { runCatching { it.close() } }
        }
        private fun dial(port: Int): Socket = Socket(Proxy.NO_PROXY).also {
            track(it); it.connect(InetSocketAddress(ip, port), 3_000); it.soTimeout = 8_000; tick()
        }
        fun connect(login: FtpLogin) {
            control = dial(port); connected = true; reader = control.getInputStream().buffered()
            val greeting = reply()
            if (greeting.code != 220 && !(greeting.code == 120 && reply().code == 220)) fail(UploadError.PROTOCOL)
            if (login.user.isNotEmpty()) {
                if (!safeArg(login.user, 128) || (login.password.isNotEmpty() && !safeArg(login.password, 256))) fail(UploadError.AUTH_REJECTED)
                val user = command("USER ${login.user}")
                if (user.code == 331) {
                    if (login.password.isEmpty()) fail(UploadError.AUTH_REQUIRED)
                    if (command("PASS ${login.password}").code != 230) fail(UploadError.AUTH_REJECTED)
                } else if (user.code != 230) fail(UploadError.AUTH_REJECTED)
            }
        }
        fun features(): Set<String> {
            val feat = command("FEAT")
            if (!feat.ok) fail(UploadError.UNSUPPORTED)
            return feat.lines.map { it.trim().substringBefore(' ').uppercase(Locale.ROOT) }.toSet()
        }
        fun canCreate(): Boolean {
            val response = command("MLST .")
            if (!response.ok) return false
            return response.lines.any { line -> facts(line.trim()).let { it["type"]?.lowercase(Locale.ROOT) in setOf("dir", "cdir") && it["perm"]?.contains('c') == true } }
        }
        fun directoryPath(): String {
            val response = command("PWD")
            if (response.code != 257) fail(UploadError.PROTOCOL)
            return Regex("^257 \"([^\"]{1,1024})\"").find(response.lines.first())?.groupValues?.get(1)?.takeIf { value -> value.all { it in ' '..'~' } }
                ?: fail(UploadError.PROTOCOL)
        }
        fun listDirectories(root: String): List<FtpDirectory> {
            val data = passive()
            val lines = data.use { sock ->
                if (command("MLSD").code !in setOf(125, 150)) fail(UploadError.UNSUPPORTED)
                val input = sock.getInputStream().buffered()
                val entries = mutableListOf<String>()
                while (entries.size < 2048) entries.add(readLine(input, true) ?: break)
                if (entries.size == 2048) fail(UploadError.PROTOCOL)
                entries
            }
            if (reply().code != 226) fail(UploadError.PROTOCOL)
            return lines.mapNotNull { line ->
                val facts = facts(line)
                val name = line.substringAfter(' ', "")
                if (facts["type"]?.lowercase(Locale.ROOT) == "dir" && safeName(name) && facts["perm"]?.contains('e') == true)
                    FtpDirectory(name, facts["perm"]?.contains('c') == true, root) else null
            }.distinctBy { it.child }
        }
        fun passive(): Socket {
            val extended = command("EPSV")
            val dataPort = if (extended.code == 229) {
                Regex("\\((.)(?:\\1){2}(\\d{1,5})\\1\\)").find(extended.lines.last())?.groupValues?.get(2)?.toIntOrNull()
            } else if (extended.code in setOf(500, 501, 502, 504, 522) && ip.address.size == 4) {
                val legacy = command("PASV")
                if (legacy.code != 227) fail(UploadError.PASSIVE)
                val numbers = Regex("\\((\\d{1,3}(?:,\\d{1,3}){5})\\)").find(legacy.lines.last())?.groupValues?.get(1)
                    ?.split(',')?.map { it.toInt() }
                numbers?.takeIf { it.all { value -> value in 0..255 } }?.let { it[4] * 256 + it[5] }
            } else null
            if (dataPort == null || dataPort !in 1024..65535 || dataPort in setOf(port, 2121, 3232, 9090, 12800)) fail(UploadError.PASSIVE)
            return dial(dataPort) // never use a PASV-supplied host
        }
        fun command(text: String): Reply {
            val output = control.getOutputStream()
            output.write((text + "\r\n").toByteArray(Charsets.US_ASCII)); output.flush(); tick()
            val response = reply()
            if (response.code == 530 && !text.startsWith("USER ") && !text.startsWith("PASS ")) fail(UploadError.AUTH_REQUIRED)
            return response
        }
        fun reply(): Reply {
            val first = readLine(reader) ?: fail(UploadError.PROTOCOL)
            val code = first.take(3).toIntOrNull() ?: fail(UploadError.PROTOCOL)
            if (code !in 100..599 || first.getOrNull(3) !in listOf(' ', '-')) fail(UploadError.PROTOCOL)
            val rows = mutableListOf(first)
            if (first[3] == '-') {
                repeat(63) {
                    val line = readLine(reader) ?: fail(UploadError.PROTOCOL)
                    rows += line
                    if (line.startsWith("$code ")) return Reply(code, rows)
                }
                fail(UploadError.PROTOCOL)
            }
            return Reply(code, rows)
        }
        private fun readLine(input: InputStream, allowEof: Boolean = false): String? {
            val text = StringBuilder()
            repeat(4096) {
                when (val b = input.read()) {
                    -1 -> if (allowEof && text.isEmpty()) return null else throw EOFException()
                    10 -> { tick(); if (text.lastOrNull() != '\r') fail(UploadError.PROTOCOL); return text.dropLast(1).toString() }
                    else -> text.append(b.toChar())
                }
            }
            fail(UploadError.PROTOCOL)
        }
    }
    private data class Reply(val code: Int, val lines: List<String>) { val ok get() = code in 200..299 }
    companion object {
        private val timer = Executors.newSingleThreadScheduledExecutor { Thread(it, "ftp-watchdog").apply { isDaemon = true } }
        private fun safeArg(text: String, max: Int) = text.length in 1..max && text.all { it in ' '..'~' }
        private fun safeName(text: String) = text !in setOf(".", "..") && text.matches(Regex("[A-Za-z0-9._ -]{1,120}"))
        private fun facts(line: String) = line.substringBefore(' ').split(';').mapNotNull {
            val parts = it.split('=', limit = 2)
            if (parts.size == 2) parts[0].lowercase(Locale.ROOT) to parts[1] else null
        }.toMap()
        private fun fail(reason: UploadError): Nothing = throw UploadFailure(reason)
    }
}
