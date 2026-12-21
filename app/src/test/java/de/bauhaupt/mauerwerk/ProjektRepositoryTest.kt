package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ProjektRepositoryTest {

    @Test
    fun test_berechnungs_projekt_snapshot_and_copy() {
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
            name = "Mein Projekt",
            datum = "01.01.2026 10:00",
            eingabe = eingabe,
            ergebnisSnapshot = ergebnis
        )

        assertEquals("Mein Projekt", projekt.name)
        assertNotNull(projekt.ergebnisSnapshot)
        assertEquals(ergebnis.anzahlSchichten, projekt.ergebnisSnapshot?.anzahlSchichten)

        // Test renaming via copy
        val umbenannt = projekt.copy(name = "Neuer Projektname")
        assertEquals("Neuer Projektname", umbenannt.name)
        assertEquals(projekt.id, umbenannt.id)
        assertEquals(projekt.eingabe, umbenannt.eingabe)
        assertEquals(projekt.ergebnisSnapshot, umbenannt.ergebnisSnapshot)
    }

    @Test
    fun test_duplicate_prevention_logic() {
        val eingabe1 = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 1250,
            mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
            obereFugeMm = 12
        )
        val eingabe2 = BerechnungsEingabe(
            wandstaerkeMm = 115,
            format = SteinFormat.DF,
            hoehenart = Hoehenart.BRUESTUNG,
            zielhoeheMm = 1000,
            mauerwerksart = Mauerwerksart.SICHTMAUERWERK,
            obereFugeMm = 0
        )

        val projekte = mutableListOf(
            BerechnungsProjekt(name = "P1", datum = "01.01.2026", eingabe = eingabe1)
        )

        // Same input should be recognized as duplicate
        val isDuplicate1 = projekte.none { it.eingabe == eingabe1 }
        assertEquals(false, isDuplicate1)

        // Different input should not be duplicate
        val isDuplicate2 = projekte.none { it.eingabe == eingabe2 }
        assertEquals(true, isDuplicate2)
    }
}
