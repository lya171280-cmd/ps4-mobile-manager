package com.ps4mobile.manager.integration

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** No disk cache, redirects, logging interceptor or ambient credential injection. */
internal val foundationHttpClient = OkHttpClient.Builder()
    .followRedirects(false).followSslRedirects(false)
    .connectTimeout(5, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS).build()
