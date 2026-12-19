package com.ps4mobile.manager.integration

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

internal fun validatedHost(host: String): String {
    require(host == host.trim() && host.matches(Regex("[A-Za-z0-9.:-]{1,253}")))
    if (':' !in host) {
        val parts = host.split('.')
        require(parts.all { it.matches(Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) })
        if (host.all { it.isDigit() || it == '.' }) {
            require(parts.size == 4 && parts.all { (it.toIntOrNull() ?: -1) in 0..255 && (it == "0" || !it.startsWith('0')) })
        }
    }
    return HttpUrl.Builder().scheme("http").host(host).build().host
}

internal fun systemUrl(host: String, port: Int): HttpUrl = HttpUrl.Builder().scheme("http")
    .host(validatedHost(host)).port(port).addPathSegments("api/v2/system").build()

internal enum class ProbeState {
    INVALID_ENDPOINT, TIMEOUT, UNREACHABLE, ADDRESS_UNAVAILABLE, CONNECTION_REFUSED,
    SERVICE_UNAVAILABLE, INVALID_RESPONSE, SERVICE_REPORTED
}
internal data class ProbeResult(
    val state: ProbeState,
    val version: String? = null,
    val responseMillis: Long? = null,
    val httpCode: Int? = null,
    val installation: Capability = Capability.NotChecked,
    val firmware: Capability = Capability.NotChecked,
    val goldHen: Capability = Capability.NotChecked
)

internal interface Ps4ConnectionAdapter {
    suspend fun check(endpoint: ConsoleEndpoint): ProbeResult
}

private val lanDns = object : Dns {
    override fun lookup(hostname: String): List<InetAddress> = Dns.SYSTEM.lookup(hostname).filter { address ->
        address.isSiteLocalAddress || address.isLinkLocalAddress || address.isLoopbackAddress ||
            (address.address.size == 16 && (address.address[0].toInt() and 0xfe) == 0xfc)
    }.ifEmpty { throw UnknownHostException("No local address") }
}

internal class ReadOnlyProbe(private val client: OkHttpClient = foundationHttpClient.newBuilder()
    .dns(lanDns).connectTimeout(3, TimeUnit.SECONDS).readTimeout(4, TimeUnit.SECONDS)
    .callTimeout(7, TimeUnit.SECONDS).retryOnConnectionFailure(false)
    .proxy(java.net.Proxy.NO_PROXY).connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS)).build()) : Ps4ConnectionAdapter {
    override suspend fun check(endpoint: ConsoleEndpoint): ProbeResult {
        if (endpoint.port == 9090) return ProbeResult(ProbeState.INVALID_ENDPOINT)
        val url = try { systemUrl(endpoint.host, endpoint.port) }
        catch (_: IllegalArgumentException) { return ProbeResult(ProbeState.INVALID_ENDPOINT) }
        // Enqueue off the UI thread; cancelling the screen job interrupts the in-flight HTTP call.
        return suspendCancellableCoroutine { operation ->
            val started = System.nanoTime()
            val call = client.newCall(Request.Builder().url(url).header("Connection", "close").get().build())
            operation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    operation.resume(ProbeResult(classify(e)))
                }
                override fun onResponse(call: Call, response: Response) {
                    val millis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started)
                    val result = response.use {
                        val data = try { parse(response) }
                        catch (_: JSONException) { ProbeResult(ProbeState.INVALID_RESPONSE) }
                        catch (e: IOException) { ProbeResult(if (e is InterruptedIOException) ProbeState.TIMEOUT else ProbeState.INVALID_RESPONSE) }
                        data.copy(responseMillis = millis, httpCode = response.code)
                    }
                    operation.resume(result)
                }
            })
        }
    }

    private fun parse(response: Response): ProbeResult {
        if (!response.isSuccessful) return ProbeResult(ProbeState.SERVICE_UNAVAILABLE)
        val source = response.body?.source() ?: return ProbeResult(ProbeState.INVALID_RESPONSE)
        if (source.request(8193)) return ProbeResult(ProbeState.INVALID_RESPONSE)
        val json = JSONObject(source.readUtf8())
        val data = json.optJSONObject("data")
        if (json.optString("status") != "success" || data?.optString("title_id") != "RPIN00001" ||
            data.optString("name") != "Remote PKG Installer NextGen") return ProbeResult(ProbeState.INVALID_RESPONSE)
        val version = (data.opt("version") as? String)?.takeIf { it.matches(Regex("[A-Za-z0-9.+_-]{1,64}")) }
        return ProbeResult(ProbeState.SERVICE_REPORTED, version = version)
    }

    private fun classify(e: IOException): ProbeState {
        // OkHttp can wrap socket exceptions in another IOException/ConnectException.
        val causes = generateSequence<Throwable>(e) { it.cause }.take(8).toList()
        return when {
            causes.any { it is InterruptedIOException } -> ProbeState.TIMEOUT
            causes.any { it is UnknownHostException } -> ProbeState.ADDRESS_UNAVAILABLE
            causes.any { it is NoRouteToHostException } -> ProbeState.UNREACHABLE
            causes.any { it is ConnectException && it.message?.contains("refused", ignoreCase = true) == true } -> ProbeState.CONNECTION_REFUSED
            else -> ProbeState.UNREACHABLE
        }
    }
}
