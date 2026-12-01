package com.andplay.app.shizuku

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class EmbeddedHelperStartupTest {
    @Test
    fun manualStartWaitsForTheInFlightAutomaticStart() {
        val startup = EmbeddedHelperStartup()
        val executor = Executors.newFixedThreadPool(2)
        val automaticStarted = CountDownLatch(1)
        val manualJoined = CountDownLatch(1)
        val helperReady = CountDownLatch(1)
        try {
            val automatic =
                executor.submit<Boolean> {
                    startup.run(onJoining = { error("Automatic caller should start the attempt") }) {
                        automaticStarted.countDown()
                        helperReady.await(5, TimeUnit.SECONDS)
                    }
                }
            assertTrue(automaticStarted.await(5, TimeUnit.SECONDS))
            val manual =
                executor.submit<Boolean> {
                    startup.run(onJoining = { manualJoined.countDown() }) {
                        error("Manual caller must share the automatic attempt")
                    }
                }
            assertTrue(manualJoined.await(5, TimeUnit.SECONDS))
            assertFalse(manual.isDone)
            helperReady.countDown()
            assertTrue(automatic.get(5, TimeUnit.SECONDS))
            assertTrue(manual.get(5, TimeUnit.SECONDS))
        } finally {
            helperReady.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun subsequentAttemptCanRecoverFromFailure() {
        val startup = EmbeddedHelperStartup()
        assertFalse(startup.run(onJoining = { error("First attempt must start") }) { false })
        assertTrue(startup.run(onJoining = { error("Failed attempt should have finished") }) { true })
    }
}
