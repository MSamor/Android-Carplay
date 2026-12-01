package com.andplay.app.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneClusterServiceStartupTest {
    @Test
    fun retriesFiveSecondsAfterFailureAndUsesServiceAsSoonAsItIsReady() {
        val session = Session()
        assertTrue(
            session.awaitService {
                now += if (starts.size == 1) 6_000L else 4_000L
                if (starts.size == 2) state = PhoneClusterServiceState.READY
            },
        )
        assertEquals(listOf(0L, 11_000L), session.starts)
        assertEquals(15_000L, session.now)
    }

    @Test
    fun fallsBackToPairedHelperAfterShizukuBindingWait() {
        val session = Session(state = PhoneClusterServiceState.BINDING)
        assertTrue(session.awaitService { state = PhoneClusterServiceState.READY })
        assertEquals(listOf(8_000L), session.starts)
    }

    @Test
    fun shizukuThatBindsInTimeSkipsTheEmbeddedHelper() {
        val session = Session(state = PhoneClusterServiceState.BINDING, bindingCompletesAt = 3_000L)
        assertTrue(session.awaitService { error("External service is already available") })
        assertTrue(session.starts.isEmpty())
        assertEquals(3_000L, session.now)
    }

    @Test
    fun cancellationDuringStartupDiscardsReadiness() {
        val session = Session()
        assertFalse(
            session.awaitService {
                state = PhoneClusterServiceState.READY
                active = false
            },
        )
        assertEquals(listOf(0L), session.starts)
    }

    @Test
    fun cancellationDuringRetryDelayStopsFurtherStartup() {
        val session = Session(cancelAt = 2_000L)
        assertFalse(session.awaitService {})
        assertEquals(listOf(0L), session.starts)
    }

    private class Session(
        var state: PhoneClusterServiceState = PhoneClusterServiceState.WAITING,
        private val bindingCompletesAt: Long = Long.MAX_VALUE,
        private val cancelAt: Long = Long.MAX_VALUE,
    ) {
        var active = true
        var now = 0L
        val starts = mutableListOf<Long>()

        fun awaitService(start: Session.() -> Unit): Boolean =
            awaitPhoneClusterService(
                isActive = { active },
                nowMs = { now },
                sleep = { delay ->
                    now += delay
                    if (now >= cancelAt) active = false
                    active
                },
                serviceState = { if (now >= bindingCompletesAt) PhoneClusterServiceState.READY else state },
                helperPaired = { true },
                startHelper = {
                    starts += now
                    start()
                },
                log = {},
            )
    }
}
