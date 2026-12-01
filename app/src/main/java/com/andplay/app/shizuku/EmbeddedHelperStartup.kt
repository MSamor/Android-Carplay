package com.andplay.app.shizuku

import java.util.concurrent.FutureTask

/** Concurrent callers share one startup result, while a later call can retry a failure. */
internal class EmbeddedHelperStartup {
    private var running: FutureTask<Boolean>? = null

    fun run(
        onJoining: () -> Unit,
        start: () -> Boolean,
    ): Boolean {
        val requested = FutureTask { start() }
        val attempt = synchronized(this) { running ?: requested.also { running = it } }
        val ownsAttempt = attempt === requested
        return try {
            if (ownsAttempt) attempt.run() else onJoining()
            attempt.get()
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            false
        } finally {
            if (ownsAttempt) synchronized(this) { running = null }
        }
    }
}
