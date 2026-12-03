package com.gappulse.app.data.remote

import com.gappulse.app.util.AppLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

class HttpException(
    val code: Int,
    val retryable: Boolean,
    val retryAfterMs: Long?,
    /** 429, or 403 with X-RateLimit-Remaining: 0. The source should pause. */
    val rateLimited: Boolean = false,
    /** First few KB of the error response, for diagnosis (e.g. "model not found"). */
    val errorBody: String? = null,
) : IOException("HTTP $code" + (errorBody?.let { ": " + it.take(200) } ?: "")) {
    /** 401/403 that isn't a rate limit: missing/invalid key or the endpoint blocks us. */
    val restricted: Boolean get() = !rateLimited && (code == 401 || code == 403)
}

/**
 * Zero-dependency HTTP GET/POST with:
 *  - per-host politeness gate (arXiv asks for >= 3 s between calls)
 *  - exponential backoff + jitter on IO errors, 5xx and 429
 *  - Retry-After / X-RateLimit-Reset support (GitHub, HN)
 *  - response size cap so a bad feed can't blow up memory
 */
class HttpClient(
    private val userAgent: String,
    private val maxAttempts: Int = 3,
    private val maxBodyBytes: Int = 2 * 1024 * 1024,
) {
    private val hostLocks = ConcurrentHashMap<String, Mutex>()
    private val lastCallAt = ConcurrentHashMap<String, Long>()

    private val minIntervalMs = mapOf(
        "export.arxiv.org" to 3_000L,
        "api.github.com" to 1_000L,
        "search.patentsview.org" to 1_500L, // 45 requests/minute per key
        "api.openalex.org" to 1_000L,
        "hn.algolia.com" to 500L,
        "api.groq.com" to 2_500L, // keeps AI batches well under the free per-minute token limit
    )

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String =
        request("GET", url, headers, null)

    /** JSON POST (used for the AI API). Same backoff and rate-limit handling as GET. */
    suspend fun postJson(url: String, json: String, headers: Map<String, String> = emptyMap()): String =
        request("POST", url, headers + ("Content-Type" to "application/json"), json)

    private suspend fun request(method: String, url: String, headers: Map<String, String>, body: String?): String =
        withContext(Dispatchers.IO) {
            val host = URL(url).host
            var attempt = 0
            var lastError: IOException? = null
            while (attempt < maxAttempts) {
                try {
                    politeWait(host)
                    return@withContext execute(method, url, headers, body)
                } catch (e: HttpException) {
                    lastError = e
                    if (!e.retryable) throw e
                    val wait = e.retryAfterMs ?: backoffMs(attempt)
                    // Rate limited for more than a few seconds: stop now, the repository pauses the source.
                    if (wait > MAX_WAIT_MS || (e.rateLimited && wait > MAX_RATE_LIMIT_WAIT_MS)) throw e
                    AppLog.w("http_retry", e, "host" to host, "attempt" to attempt, "waitMs" to wait)
                    delay(wait)
                } catch (e: IOException) {
                    lastError = e
                    val wait = backoffMs(attempt)
                    AppLog.w("http_retry", e, "host" to host, "attempt" to attempt, "waitMs" to wait)
                    delay(wait)
                }
                attempt++
            }
            throw lastError ?: IOException("Request failed: $url")
        }

    private suspend fun politeWait(host: String) {
        val interval = minIntervalMs[host] ?: return
        val lock = hostLocks.getOrPut(host) { Mutex() }
        lock.withLock {
            val since = System.currentTimeMillis() - (lastCallAt[host] ?: 0L)
            if (since < interval) delay(interval - since)
            lastCallAt[host] = System.currentTimeMillis()
        }
    }

    private fun backoffMs(attempt: Int): Long =
        (BASE_BACKOFF_MS shl attempt) + Random.nextLong(0, 400)

    private fun execute(method: String, url: String, headers: Map<String, String>, body: String?): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = if (body != null) 60_000 else 20_000
            conn.requestMethod = method
            conn.setRequestProperty("User-Agent", userAgent)
            headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
            if (body != null) {
                val bytes = body.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }

            val code = conn.responseCode
            if (code in 200..299) {
                return conn.inputStream.use { readCapped(it) }
            }

            val retryAfter = conn.getHeaderField("Retry-After")?.trim()?.toLongOrNull()?.times(1000)
            val remaining = conn.getHeaderField("X-RateLimit-Remaining")?.trim()?.toIntOrNull()
            val resetIn = conn.getHeaderField("X-RateLimit-Reset")?.trim()?.toLongOrNull()
                ?.let { it * 1000 - System.currentTimeMillis() }
                ?.coerceAtLeast(0)
            val rateLimited = code == 429 || (code == 403 && remaining == 0)
            val errorBody = runCatching {
                conn.errorStream?.use { String(it.readBytes().take(4096).toByteArray(), Charsets.UTF_8) }
            }.getOrNull()
            throw HttpException(
                code = code,
                retryable = rateLimited || code >= 500,
                retryAfterMs = retryAfter ?: if (rateLimited) resetIn else null,
                rateLimited = rateLimited,
                errorBody = errorBody,
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun readCapped(input: InputStream): String {
        val buffer = ByteArray(16 * 1024)
        val out = java.io.ByteArrayOutputStream()
        var total = 0
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBodyBytes) throw IOException("Response larger than $maxBodyBytes bytes")
            out.write(buffer, 0, n)
        }
        return out.toString("UTF-8")
    }

    private companion object {
        const val BASE_BACKOFF_MS = 1_000L
        const val MAX_WAIT_MS = 60_000L
        const val MAX_RATE_LIMIT_WAIT_MS = 10_000L
    }
}
