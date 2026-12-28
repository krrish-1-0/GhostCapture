package com.ghostcapture.app.util

/**
 * Executes [block] and ignores any [Throwable] without returning an unused [Result].
 */
inline fun runSafely(block: () -> Unit) {
    try {
        block()
    } catch (_: Throwable) {
        // Intentionally ignored for best-effort cleanup and OS calls.
    }
}
