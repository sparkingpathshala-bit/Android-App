package com.sparkingpathshala.app.data.remote

import android.app.Application
import android.os.Build
import com.sparkingpathshala.app.BuildConfig
import com.sparkingpathshala.app.core.AuthSessionManager
import com.sparkingpathshala.app.data.local.AppDatabase
import com.sparkingpathshala.app.security.PlayIntegrityManager
import com.sparkingpathshala.app.security.SecurityUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.ConnectionSpec
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Constructs the hardened OkHttp client (Cloudflare HTML normalization, 401 session revocation,
 * strict non-PII public GET caching with authenticated no-store, and Play Integrity attestation) and Retrofit API.
 */
object NetworkClientFactory {

    private const val BASE_URL = "https://api.sparkingpathshala.in/"
    private const val HTTP_CACHE_SIZE_BYTES = 25L * 1024L * 1024L

    internal fun isPublicCacheableRequest(request: Request): Boolean {
        if (!request.method.equals("GET", ignoreCase = true)) return false
        if (!request.header("Authorization").isNullOrBlank()) return false
        val path = request.url.encodedPath
        return path.endsWith("/api/app-version") || path.contains("api/app-version")
    }

    internal fun buildCacheControlInterceptor(isNetworkAvailable: () -> Boolean): Interceptor =
        Interceptor { chain ->
            var request = chain.request()
            if (!isPublicCacheableRequest(request)) {
                request = request.newBuilder()
                    .header("Cache-Control", "no-store")
                    .header("Pragma", "no-cache")
                    .build()
            } else if (!isNetworkAvailable()) {
                request = request.newBuilder()
                    .header("Cache-Control", "public, only-if-cached, max-stale=" + 60 * 60 * 24 * 7)
                    .build()
            }
            chain.proceed(request)
        }

    internal fun buildNoStoreResponseNetworkInterceptor(): Interceptor =
        Interceptor { chain ->
            val request = chain.request()
            val response = chain.proceed(request)
            if (!isPublicCacheableRequest(request)) {
                response.newBuilder()
                    .removeHeader("Pragma")
                    .removeHeader("Expires")
                    .removeHeader("ETag")
                    .header("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0")
                    .build()
            } else {
                response
            }
        }

    internal fun buildAuth401Interceptor(
        database: AppDatabase,
        applicationScope: CoroutineScope,
        httpCache: Cache?,
        context: android.content.Context?
    ): Interceptor = Interceptor { chain ->
        val request = chain.request()
        val response = chain.proceed(request)

        if (response.code == 429) {
            runCatching {
                android.util.Log.w("HttpRateLimit", "HTTP 429 Too Many Requests on ${request.url.encodedPath}")
            }
        }

        if (response.code == 401) {
            val path = request.url.encodedPath
            val hasAuth = !request.header("Authorization").isNullOrBlank()
            val isAuthEndpoint = path.contains("api/auth/login") || path.contains("api/auth/signup")
            val isOptionalFeatureEndpoint = path.contains("api/student/quiz/active") ||
                path.contains("api/library/resources/premium-material")

            runCatching {
                android.util.Log.w("Auth401", "HTTP 401 on $path (hasAuth=$hasAuth, optional=$isOptionalFeatureEndpoint)")
            }

            if (hasAuth && !isAuthEndpoint && !isOptionalFeatureEndpoint) {
                try {
                    httpCache?.evictAll()
                } catch (_: Exception) {}

                applicationScope.launch {
                    try {
                        AuthSessionManager.handleUnauthorizedRevocation(
                            db = database,
                            okHttpClient = null,
                            context = context,
                            httpCache = httpCache
                        )
                    } catch (_: Exception) {
                        // Ignore transient session cleanup errors
                    }
                }
            }
        }
        response
    }

    fun createOkHttpClient(
        application: Application,
        database: AppDatabase,
        applicationScope: CoroutineScope
    ): OkHttpClient {
        val rawUserAgent =
            "SparkingPathshala-Android/${BuildConfig.VERSION_NAME} " +
                "(Android ${Build.VERSION.RELEASE}; ${Build.MANUFACTURER} ${Build.MODEL})"
        // OkHttp rejects header values containing control chars or non-ASCII characters
        val userAgent = rawUserAgent.map { ch ->
            if (ch == '\t' || ch in ' '..'~') ch else '?'
        }.joinToString("")

        val headerInterceptor = Interceptor { chain ->
            val requestBuilder = chain.request().newBuilder()
                .header("User-Agent", userAgent)
                .header("Accept", "application/json, text/plain, */*")
            chain.proceed(requestBuilder.build())
        }

        val cloudflareErrorInterceptor = Interceptor { chain ->
            val response = chain.proceed(chain.request())
            val contentType = response.body.contentType()?.toString().orEmpty()
            if (!response.isSuccessful && contentType.contains("text/html", ignoreCase = true)) {
                val friendlyMsg = when (response.code) {
                    524 -> "Server processing timed out on Cloudflare. Please retry."
                    520, 521, 522 -> "Backend server is temporarily unreachable. Please retry shortly."
                    523 -> "Origin server is unreachable via Cloudflare network. Please check back shortly."
                    525, 526 -> "Cloudflare SSL handshake with backend failed. Please try again shortly."
                    403 -> "Request blocked by network security shield. Please verify your connection or disable VPN."
                    429 -> "Too many requests. Please wait a moment and try again."
                    else -> "Cloudflare edge response error (HTTP ${response.code}). Please try again."
                }
                val jsonBody = JSONObject().put("error", friendlyMsg).toString()
                val newBody = jsonBody.toResponseBody("application/json; charset=utf-8".toMediaTypeOrNull())
                return@Interceptor response.newBuilder().body(newBody).build()
            }
            response
        }

        val httpCache = Cache(File(application.cacheDir, "http_cache"), HTTP_CACHE_SIZE_BYTES)
        val authInterceptor = buildAuth401Interceptor(database, applicationScope, httpCache, application)
        val cacheControlInterceptor = buildCacheControlInterceptor { SecurityUtils.isNetworkAvailable(application) }
        val noStoreResponseNetworkInterceptor = buildNoStoreResponseNetworkInterceptor()

        val playIntegrityInterceptor = Interceptor { chain ->
            val request = chain.request()
            val path = request.url.encodedPath
            if (PlayIntegrityManager.isSensitiveEndpoint(request.method, path)) {
                val attestation = runBlocking {
                    PlayIntegrityManager.attestAction(
                        context = application,
                        action = request.method,
                        subjectId = path,
                        payloadRef = (request.body?.contentLength() ?: 0L).toString()
                    )
                }
                val builder = request.newBuilder()
                when (attestation) {
                    is PlayIntegrityManager.AttestationResult.Token -> {
                        builder.header("X-Play-Integrity-Token", attestation.token)
                        builder.header("X-Play-Integrity-Hash", attestation.requestHash)
                    }
                    is PlayIntegrityManager.AttestationResult.Unavailable -> {
                        builder.header("X-Play-Integrity-Hash", attestation.requestHash)
                    }
                }
                return@Interceptor chain.proceed(builder.build())
            }
            chain.proceed(request)
        }

        // System CA trust + Android 16+ Certificate Transparency in network_security_config.xml
        // avoids self-DoS when Cloudflare Universal SSL rotates issuers or leaf certs expire.
        return OkHttpClient.Builder()
            .cache(httpCache)
            .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS, ConnectionSpec.COMPATIBLE_TLS))
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(cacheControlInterceptor)
            .addInterceptor(headerInterceptor)
            .addInterceptor(playIntegrityInterceptor)
            .addInterceptor(cloudflareErrorInterceptor)
            .addInterceptor(authInterceptor)
            .addNetworkInterceptor(noStoreResponseNetworkInterceptor)
            .build()
    }

    fun createApiService(okHttpClient: OkHttpClient): ApiService =
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
}
