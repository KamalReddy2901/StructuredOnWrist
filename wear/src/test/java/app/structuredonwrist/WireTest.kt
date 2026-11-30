package app.structuredonwrist

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

class WireTest {
    private val now = Instant.parse("2026-11-30T12:00:00Z")

    @Test fun retryAfterHandlesSecondsAndHttpDates() {
        assertEquals(now.plusSeconds(45), retryNotBefore("45", now))
        assertEquals(now.plusSeconds(60), retryNotBefore("Mon, 30 Nov 2026 12:01:00 GMT", now))
        assertEquals(now, retryNotBefore("Mon, 30 Nov 2026 11:59:00 GMT", now))
        assertEquals(now.plusSeconds(30), retryNotBefore("bad header", now))
    }
}
