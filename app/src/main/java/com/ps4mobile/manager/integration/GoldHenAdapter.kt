package com.ps4mobile.manager.integration

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.Proxy
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.resume

internal const val GOLDHEN_FTP_PORT = 2121
internal enum class FtpState { DETECTED, INVALID_ADDRESS, REFUSED, UNREACHABLE, TIMEOUT, UNAVAILABLE, MALFORMED_GREETING }
internal data class FtpStatus(
    val state: FtpState,
    val tcpReached: Boolean = false,
    val responseMillis: Long? = null,
    val replyCode: Int? = null,
    val packageInstall: Capability = Capability.NotChecked,
    val firmware: Capability = Capability.NotChecked,
    val goldHen: Capability = Capability.NotChecked
)

/** Native FTP control-channel greeting only. No output stream or authentication. */
internal class GoldHenAdapter(private val socketFactory: () -> Socket = { Socket(Proxy.NO_PROXY) }) {
    suspend fun check(host: String, port: Int = GOLDHEN_FTP_PORT): FtpStatus {
        val ip = localIp(host, port) ?: return FtpStatus(FtpState.INVALID_ADDRESS)
        val connected = java.util.concurrent.atomic.AtomicBoolean(false)
        return withTimeoutOrNull(6_000) {
            suspendCancellableCoroutine { operation ->
                val socket = try { socketFactory() } catch (_: IOException) {
                    operation.resume(FtpStatus(FtpState.UNREACHABLE)); return@suspendCancellableCoroutine
                }
                operation.invokeOnCancellation { runCatching { socket.close() } }
                Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                    val started = System.nanoTime()
                    val result = try {
                        socket.use {
                            it.connect(InetSocketAddress(ip, port), 2_500)
                            connected.set(true)
                            it.soTimeout = 3_000
                            val code = readGreeting(it.getInputStream())
                            FtpStatus(when (code) {
                                220 -> FtpState.DETECTED
                                null -> FtpState.MALFORMED_GREETING
                                else -> FtpState.UNAVAILABLE
                            }, true, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), code)
                        }
                    } catch (_: SocketTimeoutException) {
                        FtpStatus(FtpState.TIMEOUT, connected.get())
                    } catch (e: ConnectException) {
                        val refused = generateSequence<Throwable>(e) { it.cause }.take(5)
                            .any { it.message?.contains("refused", ignoreCase = true) == true }
                        FtpStatus(if (refused) FtpState.REFUSED else FtpState.UNREACHABLE)
                    } catch (_: IOException) {
                        FtpStatus(if (connected.get()) FtpState.UNAVAILABLE else FtpState.UNREACHABLE, connected.get())
                    }
                    operation.resume(result)
                })
            }
        } ?: FtpStatus(FtpState.TIMEOUT, connected.get())
    }

    private fun localIp(host: String, port: Int): InetAddress? {
        if (port in setOf(9090, 12800, 3232)) return null
        if (':' !in host && !host.all { it.isDigit() || it == '.' }) return null
        return try {
            val literal = systemUrl(host, port).host
            val address = InetAddress.getByName(literal) // Validated IPv4/IPv6 literal; no DNS lookup.
            address.takeIf { it.isSiteLocalAddress || it.isLinkLocalAddress || it.isLoopbackAddress ||
                (it.address.size == 16 && (it.address[0].toInt() and 0xfe) == 0xfc) }
        } catch (_: IllegalArgumentException) { null }
        catch (_: IOException) { null }
    }

    private fun readGreeting(input: InputStream): Int? {
        val source = input.buffered()
        var remaining = 4096
        fun line(): String? {
            val text = StringBuilder()
            while (remaining-- > 0) {
                val value = source.read()
                if (value == -1) return null
                if (value == '\n'.code) {
                    if (text.lastOrNull() != '\r') return null
                    return text.dropLast(1).toString()
                }
                text.append(value.toChar())
            }
            return null
        }
        fun reply(): Int? {
            val first = line() ?: return null
            if (first.length < 4 || first[3] !in " -" || !first.take(3).all { it in '0'..'9' }) return null
            val code = first.take(3).toInt()
            if (code !in 100..599) return null
            if (first[3] == '-') {
                while (true) {
                    val next = line() ?: return null
                    if (next.startsWith("$code ")) break
                }
            }
            return code
        }
        val first = reply()
        return if (first == 120) reply() else first
    }
}
