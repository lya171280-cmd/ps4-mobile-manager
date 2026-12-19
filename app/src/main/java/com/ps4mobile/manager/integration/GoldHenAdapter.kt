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
internal data class GoldHenEndpoint(val host: String, val port: Int)

internal fun goldHenHost(raw: String): String? = try {
    val canonical = validatedHost(raw)
    if (':' in canonical || canonical.all { it.isDigit() || it == '.' }) {
        // This branch can only contain a syntactically validated numeric literal.
        val ip = InetAddress.getByName(canonical)
        canonical.takeIf { localAddress(ip) }
    } else canonical
} catch (_: IllegalArgumentException) { null }
catch (_: IOException) { null }

internal fun goldHenPort(raw: String): Int? {
    if (raw.length !in 1..5) return null
    var value = 0
    for (digit in raw) value = value * 10 + (digit.digitToIntOrNull() ?: return null)
    return value.takeIf { it in 1..65535 && it !in setOf(9090, 12800, 3232) }
}

internal fun goldHenEndpoint(host: String, port: String): GoldHenEndpoint? {
    val canonical = goldHenHost(host) ?: return null
    return GoldHenEndpoint(canonical, goldHenPort(port) ?: return null)
}

private fun localAddress(ip: InetAddress): Boolean = ip.isSiteLocalAddress || ip.isLinkLocalAddress ||
    ip.isLoopbackAddress || (ip.address.size == 16 && (ip.address[0].toInt() and 0xfe) == 0xfc)

internal enum class FtpState { DETECTED, INVALID_ADDRESS, ADDRESS_UNAVAILABLE, REFUSED, UNREACHABLE, TIMEOUT, UNAVAILABLE, MALFORMED_GREETING }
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
internal class GoldHenAdapter(
    private val resolve: (String) -> List<InetAddress> = { InetAddress.getAllByName(it).toList() },
    private val socketFactory: () -> Socket = { Socket(Proxy.NO_PROXY) }
) {
    suspend fun check(host: String, port: Int = GOLDHEN_FTP_PORT): FtpStatus {
        val endpoint = goldHenEndpoint(host, port.toString()) ?: return FtpStatus(FtpState.INVALID_ADDRESS)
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
                            val ip = resolve(endpoint.host).firstOrNull(::localAddress)
                                ?: throw java.net.UnknownHostException("No local address")
                            if (!operation.isActive) return@Runnable
                            it.connect(InetSocketAddress(ip, endpoint.port), 2_500)
                            connected.set(true)
                            it.soTimeout = 3_000
                            val code = readGreeting(it.getInputStream())
                            FtpStatus(when (code) {
                                220 -> FtpState.DETECTED
                                null -> FtpState.MALFORMED_GREETING
                                else -> FtpState.UNAVAILABLE
                            }, true, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started), code)
                        }
                    } catch (_: java.net.UnknownHostException) {
                        FtpStatus(FtpState.ADDRESS_UNAVAILABLE)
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
