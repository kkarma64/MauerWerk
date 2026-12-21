package de.bauhaupt.mauerwerk

import java.io.Closeable
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/** Ein Budget für die gesamte Updateprüfung, inklusive aller Redirects und pCloud-Auflösungen. */
internal class UpdateZeitbudget(private val dauerMs: Long) : Closeable {
    init { require(dauerMs > 0) }
    private val ende = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(dauerMs)
    private val abgelaufen = AtomicBoolean(false)
    private val verbindung = AtomicReference<HttpURLConnection?>(null)
    private val timer = Executors.newSingleThreadScheduledExecutor { runnable ->
        Thread(runnable, "MauerWerk-UpdateTimeout").apply { isDaemon = true }
    }
    private val timeout = timer.schedule({
        abgelaufen.set(true)
        verbindung.get()?.disconnect()
    }, dauerMs, TimeUnit.MILLISECONDS)

    fun verbleibendeMillis(): Int {
        val rest = ende - System.nanoTime()
        if (abgelaufen.get() || rest <= 0 || Thread.currentThread().isInterrupted) throw SocketTimeoutException("Update-Zeitbudget überschritten")
        return TimeUnit.NANOSECONDS.toMillis(rest).coerceIn(1, Int.MAX_VALUE.toLong()).toInt()
    }
    fun registriere(connection: HttpURLConnection) {
        verbindung.set(connection)
        try { verbleibendeMillis() } catch (e: Exception) {
            verbindung.compareAndSet(connection, null)
            connection.disconnect()
            throw e
        }
    }
    fun freigeben(connection: HttpURLConnection) { verbindung.compareAndSet(connection, null) }
    override fun close() {
        timeout.cancel(false)
        timer.shutdownNow()
        verbindung.getAndSet(null)?.disconnect()
    }
}
