package com.ps4mobile.manager.integration

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

internal fun systemUrl(host: String, port: Int): HttpUrl {
    require(host == host.trim() && host.matches(Regex("[A-Za-z0-9.:-]{1,253}")))
    require(port in 1..65535)
    if (':' !in host) require(host.split('.').all { it.matches(Regex("[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?")) })
    return HttpUrl.Builder().scheme("http").host(host).port(port).addPathSegments("api/v2/system").build()
}

internal enum class ProbeState { TIMEOUT, UNREACHABLE, SERVICE_UNAVAILABLE, SERVICE_REPORTED }
internal data class ProbeResult(val state: ProbeState, val version: String? = null, val installation: Capability = Capability.NotChecked)

internal class ReadOnlyProbe(private val client: OkHttpClient = foundationHttpClient.newBuilder()
    .readTimeout(4, TimeUnit.SECONDS).callTimeout(7, TimeUnit.SECONDS).retryOnConnectionFailure(false)
    .proxy(java.net.Proxy.NO_PROXY).build()) {
    suspend fun check(endpoint: ConsoleEndpoint): ProbeResult = withContext(Dispatchers.IO) {
        try {
            client.newCall(Request.Builder().url(systemUrl(endpoint.host, endpoint.port)).get().build()).execute().use { response ->
                if (!response.isSuccessful) return@withContext ProbeResult(ProbeState.SERVICE_UNAVAILABLE)
                val source = response.body?.source() ?: return@withContext ProbeResult(ProbeState.SERVICE_UNAVAILABLE)
                if (source.request(8193)) return@withContext ProbeResult(ProbeState.SERVICE_UNAVAILABLE)
                val json = JSONObject(source.readUtf8())
                val data = json.optJSONObject("data")
                if (json.optString("status") == "success" && data?.optString("title_id") == "RPIN00001" &&
                    data.optString("name") == "Remote PKG Installer NextGen") {
                    ProbeResult(ProbeState.SERVICE_REPORTED, data.optString("version").take(64).takeIf { it.matches(Regex("[A-Za-z0-9.+_-]+")) })
                } else ProbeResult(ProbeState.SERVICE_UNAVAILABLE)
            }
        } catch (_: InterruptedIOException) { ProbeResult(ProbeState.TIMEOUT) }
        catch (_: IOException) { ProbeResult(ProbeState.UNREACHABLE) }
        catch (_: org.json.JSONException) { ProbeResult(ProbeState.SERVICE_UNAVAILABLE) }
    }
}
