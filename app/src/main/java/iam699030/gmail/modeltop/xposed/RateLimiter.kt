package iam699030.gmail.modeltop.xposed

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/**
 * Per-hook rate limiter.
 * If a hook key exceeds [maxCallsPerSecond] invocations within a 1-second window,
 * the hook is permanently disabled for the session and a callback fires.
 */
class RateLimiter(
    private val maxCallsPerSecond: Int = 50,
    private val onHookDisabled: (hookKey: String) -> Unit = {}
) {

    private data class HookStats(
        val callCount: AtomicInteger = AtomicInteger(0),
        val windowStart: AtomicLong = AtomicLong(System.currentTimeMillis()),
        @Volatile var disabled: Boolean = false
    )

    private val stats = ConcurrentHashMap<String, HookStats>()

    /**
     * Returns true if the hook should execute.
     * Returns false (and fires [onHookDisabled]) if the rate limit was exceeded.
     */
    fun shouldExecute(hookKey: String): Boolean {
        val entry = stats.getOrPut(hookKey) { HookStats() }

        if (entry.disabled) return false

        val now = System.currentTimeMillis()
        val windowStart = entry.windowStart.get()

        // Reset window every second
        if (now - windowStart >= 1_000L) {
            entry.callCount.set(0)
            entry.windowStart.set(now)
        }

        val count = entry.callCount.incrementAndGet()
        if (count > maxCallsPerSecond) {
            entry.disabled = true
            onHookDisabled(hookKey)
            return false
        }

        return true
    }

    fun isDisabled(hookKey: String): Boolean = stats[hookKey]?.disabled == true

    fun reset(hookKey: String) {
        stats.remove(hookKey)
    }

    fun resetAll() {
        stats.clear()
    }
}
