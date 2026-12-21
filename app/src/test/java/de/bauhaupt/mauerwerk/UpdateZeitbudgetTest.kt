package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class UpdateZeitbudgetTest {
    private class Dummy : HttpURLConnection(URI("http://example.invalid").toURL()) {
        val beendet = CountDownLatch(1)
        override fun disconnect() { beendet.countDown() }
        override fun usingProxy() = false
        override fun connect() {}
    }
    @Test fun zeitbudgetSchliesstAktiveVerbindung() {
        val conn = Dummy()
        UpdateZeitbudget(100).use { budget ->
            budget.registriere(conn)
            assertTrue(conn.beendet.await(2, TimeUnit.SECONDS))
            try { budget.verbleibendeMillis(); fail("Zeitlimit muss überschritten sein") } catch (_: SocketTimeoutException) { }
        }
    }
    @Test fun fruehesSchliessenBeendetVerbindung() {
        val conn = Dummy()
        UpdateZeitbudget(10000).use { it.registriere(conn) }
        assertTrue(conn.beendet.await(1, TimeUnit.SECONDS))
    }
}
