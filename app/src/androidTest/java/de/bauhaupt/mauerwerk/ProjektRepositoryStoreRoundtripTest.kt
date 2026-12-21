package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreRoundtripTest {

    @Test
    fun test_snapshot_roundtrip_explicit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        try {
            val store1 = ProjektRepositoryStore(tempDir)
            val eingabe = BerechnungsEingabe(
                wandstaerkeMm = 240,
                format = SteinFormat.DREI_DF,
                hoehenart = Hoehenart.OEFFNUNG,
                zielhoeheMm = 1100,
                mauerwerksart = Mauerwerksart.SICHTMAUERWERK,
                obereFugeMm = 15,
                schnittPosition = SchnittPosition.UNTEN,
                customToleranzMm = 2.0,
                customMindestSchnittMm = 40
            )

            // Ein real berechneter, in sich konsistenter Snapshot.
            val expectedErgebnis = SchichtBerechnung.berechne(eingabe).copy(
                warnungen = listOf(Warnung("Test Warnung"))
            )

            assertTrue(expectedErgebnis.schnittStatus)
            val saveResult = store1.speichereProjekt("Explicit Roundtrip", eingabe, expectedErgebnis)
            assertEquals(SaveResult.SUCCESS, saveResult)
            assertEquals(1, store1.projekte.size)
            val originalProjekt = store1.projekte.first()
            assertNotNull(originalProjekt.ergebnisSnapshot)

            val store2 = ProjektRepositoryStore(tempDir)
            store2.init()

            assertNull(store2.loadError)
            assertEquals(1, store2.projekte.size)
            val reloadedProjekt = store2.projekte.first()

            assertEquals(originalProjekt.id, reloadedProjekt.id)
            assertEquals(originalProjekt.name, reloadedProjekt.name)
            assertEquals(originalProjekt.datum, reloadedProjekt.datum)
            assertEquals(eingabe, reloadedProjekt.eingabe)

            val reloadedErgebnis = reloadedProjekt.ergebnisSnapshot
            assertNotNull(reloadedErgebnis)
            assertEquals(expectedErgebnis, reloadedErgebnis)

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
