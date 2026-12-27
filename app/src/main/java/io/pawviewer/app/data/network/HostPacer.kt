package io.pawviewer.app.data.network

import android.os.SystemClock
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

class AdaptiveRateLimitInterceptor : Interceptor {
    private val hostPacers = ConcurrentHashMap<String, HostPacer>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val key = if (request.url.pathSegments.firstOrNull() == "api") {
            "${request.url.host}/api"
        } else {
            request.url.host
        }
        val pacer = hostPacers.computeIfAbsent(key) { HostPacer() }

        for (attempt in 0..MAX_429_RETRIES) {
            pacer.waitForTurn(chain)

            val response = chain.proceed(request)
            if (response.code == 429 && attempt < MAX_429_RETRIES) {
                val retryAfterMs = (
                    response.header("Retry-After")?.toLongOrNull()?.times(1000L)
                        ?: ((2L shl attempt) * 1000L)
                    ).coerceIn(1_000L, 30_000L)
                response.close()
                pacer.onRateLimited(retryAfterMs)
                continue
            }

            if (response.isSuccessful) pacer.onSuccess()
            return response
        }

        throw IOException("Límite de peticiones (HTTP 429) agotado")
    }

    private class HostPacer {
        private var intervalMs = 0L
        private var lastDispatchMs = 0L
        private var cooldownUntilMs = 0L
        private var backingOff = false
        private var windowStartMs = 0L
        private var lastSuccessMs = 0L
        private var windowSuccesses = 0

        fun waitForTurn(chain: Interceptor.Chain) {
            while (true) {
                if (chain.call().isCanceled()) throw IOException("Cancelado")
                val waitMs = synchronized(this) {
                    val now = SystemClock.elapsedRealtime()
                    val readyAt = maxOf(
                        if (intervalMs > 0L) lastDispatchMs + intervalMs else 0L,
                        cooldownUntilMs,
                    )
                    if (now >= readyAt) {
                        lastDispatchMs = now
                        0L
                    } else {
                        readyAt - now
                    }
                }
                if (waitMs <= 0L) return
                try {
                    Thread.sleep(minOf(waitMs, 250L))
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Cancelado", e)
                }
            }
        }

        fun onSuccess() = synchronized(this) {
            val now = SystemClock.elapsedRealtime()
            if (now < cooldownUntilMs) return@synchronized
            if (backingOff) {
                backingOff = false
                if (windowSuccesses > 0) {
                    val measured = (now - windowStartMs) / windowSuccesses
                    intervalMs = maxOf(measured, intervalMs).coerceIn(100L, MAX_INTERVAL_MS)
                }
                windowStartMs = now
                windowSuccesses = 1
            } else {
                if (windowSuccesses == 0 || now - lastSuccessMs > IDLE_RESET_MS) {
                    windowStartMs = now
                    windowSuccesses = 0
                }
                windowSuccesses++
                if (intervalMs > 0L) {
                    intervalMs = (intervalMs - 20L).coerceAtLeast(0L)
                }
            }
            lastSuccessMs = now
        }

        fun onRateLimited(retryAfterMs: Long) = synchronized(this) {
            val now = SystemClock.elapsedRealtime()
            val until = now + retryAfterMs
            if (!backingOff) {
                backingOff = true
                intervalMs = if (intervalMs == 0L) 500L else (intervalMs * 5 / 4).coerceAtMost(MAX_INTERVAL_MS)
            }
            cooldownUntilMs = maxOf(cooldownUntilMs, until)
        }
    }

    companion object {
        private const val MAX_429_RETRIES = 6
        private const val MAX_INTERVAL_MS = 4_000L
        private const val IDLE_RESET_MS = 60_000L
    }
}
