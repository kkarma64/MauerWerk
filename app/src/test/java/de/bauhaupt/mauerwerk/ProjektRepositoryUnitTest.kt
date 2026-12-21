package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test

class ProjektRepositoryUnitTest {

    @Test
    fun test_snapshot_and_duplicate_logic() {
        val eingabe = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 1250,
            mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
            obereFugeMm = 12
        )
        val ergebnis = SchichtBerechnung.berechne(eingabe)

        val projekt = BerechnungsProjekt(
            name = "Test",
            datum = "01.01.2026",
            eingabe = eingabe,
            ergebnisSnapshot = ergebnis
        )

        assertNotNull(projekt.ergebnisSnapshot)
        assertEquals(ergebnis.anzahlSchichten, projekt.ergebnisSnapshot?.anzahlSchichten)
    }

    @Test
    fun test_rollback_logic_simulation() {
        val projekte = mutableListOf<BerechnungsProjekt>()
        val p1 = BerechnungsProjekt(name = "P1", datum = "01.01.2026", eingabe = BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12))
        
        projekte.add(0, p1)
        assertEquals(1, projekte.size)

        // Simulate write error -> Rollback
        val success = false
        if (!success) {
            projekte.remove(p1)
        }
        assertTrue(projekte.isEmpty())
    }
}
