// Adapted from https://github.com/jobobby04/TachiyomiSY/pull/1124
// Copyright the TachiyomiSY contributors, Apache License 2.0

package eu.kanade.tachiyomi.network.interceptor

import android.webkit.CookieManager
import eu.kanade.tachiyomi.network.AndroidCookieJar
import eu.kanade.tachiyomi.network.NetworkPreferences
import eu.kanade.tachiyomi.network.await
import eu.kanade.tachiyomi.network.parseAs
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import tachiyomi.core.common.util.system.logcat
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * SY-specific file
 *
 * Client for a user-run FlareSolverr server. The clearance cookie is bound to the user agent
 * and to the public IP that solved the challenge.
 */
object FlareSolverr {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
    }
    private val jsonMediaType = "application/json".toMediaType()
    private val mutex = Mutex()
    private val expiresFormatter = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
        .withZone(ZoneOffset.UTC)

    /**
     * Separate client so a solve cannot deadlock the shared dispatcher: the interceptor thread is
     * blocked in [resolve] while this call needs a thread of its own. No logging interceptor, so
     * the server URL is not written to logcat.
     */
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10.seconds)
            .readTimeout((MAX_TIMEOUT_MS + 30_000L).milliseconds)
            .callTimeout((MAX_TIMEOUT_MS + 60_000L).milliseconds)
            .build()
    }

    @Serializable
    data class FlareSolverCookie(
        val name: String,
        val value: String,
    )

    @Serializable
    data class FlareSolverRequest(
        val cmd: String,
        val url: String,
        val maxTimeout: Int? = null,
        val cookies: List<FlareSolverCookie>? = null,
        val returnOnlyCookies: Boolean? = null,
    )

    /** [expiry] is FlareSolverr v3 and [expires] is v2. Both are epoch seconds, sometimes fractional. */
    @Serializable
    data class FlareSolverSolutionCookie(
        val name: String,
        val value: String,
        val domain: String = "",
        val path: String = "/",
        val expiry: Double? = null,
        val expires: Double? = null,
        val httpOnly: Boolean = false,
        val secure: Boolean = false,
        val sameSite: String? = null,
    )

    @Serializable
    data class FlareSolverSolution(
        val cookies: List<FlareSolverSolutionCookie> = emptyList(),
        val userAgent: String? = null,
    )

    /** [solution] is absent when [status] is `error`. */
    @Serializable
    data class FlareSolverResponse(
        val status: String,
        val message: String = "",
        val solution: FlareSolverSolution? = null,
    )

    suspend fun request(
        preferences: NetworkPreferences,
        url: String,
        cookies: List<FlareSolverCookie> = emptyList(),
        maxTimeout: Int = MAX_TIMEOUT_MS,
    ): FlareSolverResponse {
        val body = json.encodeToString(
            FlareSolverRequest(
                cmd = "request.get",
                url = url,
                cookies = cookies.takeIf { it.isNotEmpty() },
                returnOnlyCookies = true,
                maxTimeout = maxTimeout,
            ),
        ).toRequestBody(jsonMediaType)

        val response = client.newCall(
            Request.Builder().url(endpoint(preferences)).post(body).build(),
        ).await()

        return try {
            with(json) { response.parseAs<FlareSolverResponse>() }
        } catch (e: Exception) {
            if (response.isSuccessful) throw e
            throw CloudflareBypassException("FlareSolverr returned HTTP ${response.code}")
        }
    }

    /**
     * Solves the challenge for [originalRequest] and returns that request with the solver user agent.
     * Cookies are written to the WebView jar, which is what OkHttp reads on the retry.
     */
    suspend fun resolve(
        preferences: NetworkPreferences,
        cookieJar: AndroidCookieJar,
        originalRequest: Request,
    ): Request = mutex.withLock {
        logcat(tag = TAG) { "Solving a Cloudflare challenge for ${originalRequest.url.host}" }
        val response = request(
            preferences = preferences,
            url = originalRequest.url.toString(),
            cookies = cookieJar.get(originalRequest.url)
                .filterNot { it.name in COOKIES_NOT_FORWARDED }
                .map { FlareSolverCookie(it.name, it.value) },
        )

        val solution = response.solution
        if (response.status != "ok" || solution == null) {
            throw CloudflareBypassException("FlareSolverr failed to solve the challenge")
        }
        val stored = solution.cookies.map { cookie ->
            if (cookie.domain.isBlank()) cookie.copy(domain = originalRequest.url.host) else cookie
        }
        if (stored.none { it.name in COOKIE_NAMES && it.matches(originalRequest.url.host) }) {
            throw CloudflareBypassException("FlareSolverr returned no clearance cookie")
        }

        storeCookies(originalRequest.url, stored)
        solution.userAgent?.let { adoptUserAgent(preferences, it) }
        val userAgent = preferences.defaultUserAgent.get().trim()
        originalRequest.newBuilder().header("User-Agent", userAgent).build()
    }

    /**
     * Remembers the user agent we replaced so the feature can be turned off without leaving the
     * solver's desktop user agent in place, and without deleting a user agent it did not set.
     *
     * @return true when the app user agent changed
     */
    fun adoptUserAgent(preferences: NetworkPreferences, userAgent: String): Boolean {
        val trimmed = userAgent.trim()
        if (trimmed.isEmpty() || !isValidUserAgent(trimmed)) return false
        val current = preferences.defaultUserAgent.get()
        if (current.trim() == trimmed) return false
        val adopted = preferences.flareSolverrUserAgent.get()
        if (adopted.isBlank() || current.trim() != adopted.trim()) {
            preferences.flareSolverrPreviousUserAgent.set(current)
        }
        preferences.flareSolverrUserAgent.set(trimmed)
        preferences.defaultUserAgent.set(trimmed)
        logcat(tag = TAG) { "Using the FlareSolverr user agent for later requests" }
        return true
    }

    /**
     * Puts back the user agent from before a solve, when the current one is still the solver's.
     *
     * @return true when the app user agent changed
     */
    fun restoreReplacedUserAgent(preferences: NetworkPreferences): Boolean {
        val adopted = preferences.flareSolverrUserAgent.get()
        if (adopted.isBlank()) return false
        val previous = preferences.flareSolverrPreviousUserAgent.get()
        val current = preferences.defaultUserAgent.get()
        preferences.flareSolverrUserAgent.delete()
        preferences.flareSolverrPreviousUserAgent.delete()
        if (current.trim() != adopted.trim()) return false
        if (previous.isBlank() || previous == preferences.defaultUserAgent.defaultValue()) {
            preferences.defaultUserAgent.delete()
        } else {
            preferences.defaultUserAgent.set(previous)
        }
        return true
    }

    private fun isValidUserAgent(userAgent: String): Boolean {
        return try {
            Headers.Builder().add("User-Agent", userAgent)
            true
        } catch (_: IllegalArgumentException) {
            false
        }
    }

    private fun endpoint(preferences: NetworkPreferences): String {
        val base = preferences.flareSolverrUrl.get().trim().removeSuffix("/")
        if (base.isEmpty()) throw CloudflareBypassException("FlareSolverr URL is empty")
        val withVersion = if (base.endsWith("/v1")) base else "$base/v1"
        val url = withVersion.toHttpUrlOrNull()
            ?: throw CloudflareBypassException("FlareSolverr URL is invalid")
        return url.toString()
    }

    private fun storeCookies(requestUrl: HttpUrl, cookies: List<FlareSolverSolutionCookie>) {
        val manager = CookieManager.getInstance()
        cookies.forEach { cookie ->
            if (!cookie.matches(requestUrl.host)) return@forEach
            val header = cookie.headerValue() ?: return@forEach
            val host = cookie.domain.trim().removePrefix(".").substringBefore(":")
            val scheme = if (cookie.secure || requestUrl.scheme == "https") "https" else requestUrl.scheme
            manager.setCookie("$scheme://$host/", header)
        }
        manager.flush()
    }

    private fun FlareSolverSolutionCookie.matches(host: String): Boolean {
        val raw = domain.trim()
        val normalized = raw.removePrefix(".").substringBefore(":").lowercase()
        if (normalized.isEmpty() || normalized.any { it == '/' || it == ' ' }) return false
        val lowerHost = host.lowercase()
        return if (raw.startsWith(".")) {
            lowerHost == normalized || lowerHost.endsWith(".$normalized")
        } else {
            lowerHost == normalized
        }
    }

    private fun FlareSolverSolutionCookie.headerValue(): String? {
        if (name.isEmpty() || name.any { it.isWhitespace() || it == ';' || it == '=' }) return null
        if (value.any { it == ';' || it == '\r' || it == '\n' }) return null
        val cookiePath = path.ifBlank { "/" }
        if (!cookiePath.startsWith("/") || cookiePath.any { it == ';' || it == '\r' || it == '\n' }) return null
        val expirySeconds = (expiry ?: expires)?.toLong()?.let { raw ->
            if (raw > 10_000_000_000L) raw / 1000 else raw
        }
        if (expirySeconds != null && expirySeconds > 0 && expirySeconds <= Instant.now().epochSecond) return null

        return buildString {
            append(name)
            append('=')
            append(value)
            if (domain.trim().startsWith(".")) {
                append("; Domain=")
                append(domain.trim().removePrefix(".").substringBefore(":"))
            }
            append("; Path=")
            append(cookiePath)
            if (expirySeconds != null && expirySeconds > 0) {
                append("; Expires=")
                append(expiresFormatter.format(Instant.ofEpochSecond(expirySeconds)))
            }
            if (httpOnly) append("; HttpOnly")
            if (secure) append("; Secure")
            when (sameSite?.lowercase()) {
                "lax" -> append("; SameSite=Lax")
                "strict" -> append("; SameSite=Strict")
                "none", "no_restriction" -> append("; SameSite=None")
            }
        }
    }
}

private const val TAG = "FlareSolverr"
private const val MAX_TIMEOUT_MS = 60_000

/** Stale Cloudflare cookies make the solver replay a challenge that already failed. */
private val COOKIES_NOT_FORWARDED = setOf("cf_clearance", "__cf_bm")
