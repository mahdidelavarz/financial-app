package ir.finosha.data.sms

import org.junit.Assert.*
import org.junit.Test

class LiveWindowTest {
    @Test fun activationNeverBackfillsHistory() {
        val live = LiveWindow(500_000, 500_000)
        assertFalse(live.accepts(499_999, 100))
        assertTrue(live.accepts(500_000, 100))
    }

    @Test fun openingCanBeLaterThanConsent() {
        val live = LiveWindow(500_000, 500_000)
        assertFalse(live.accepts(599_999, 600_000))
        assertTrue(live.accepts(600_000, 600_000))
    }

    @Test fun overlapCoversDelayedInsertionWithoutCrossingConsent() {
        val live = LiveWindow(500_000, 900_000)
        assertEquals(780_000L, live.from(0))
        assertTrue(live.accepts(899_999, 0))
        assertEquals(500_000L, live.copy(checkpoint = 510_000).from(0))
    }
}
