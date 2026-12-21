package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class SnapshotEigenschaftTest {
    @Test fun generierteErgebnisseBestehenSnapshotPruefung() {
        val zufall = Random(421)
        val formate = listOf(115 to SteinFormat.DF, 115 to SteinFormat.NF, 115 to SteinFormat.ZWEI_DF,
            175 to SteinFormat.DREI_DF, 240 to SteinFormat.VIER_DF, 300 to SteinFormat.FUENF_DF)
        var erfolgreich = 0
        repeat(1200) {
            val (wand, format) = formate[zufall.nextInt(formate.size)]
            val hoehe = 20 + zufall.nextInt(29981)
            val art = Hoehenart.entries[zufall.nextInt(Hoehenart.entries.size)]
            val oben = if (art == Hoehenart.OEFFNUNG) zufall.nextInt(minOf(20, hoehe)) else 0
            val eingabe = BerechnungsEingabe(wand, format, art, hoehe,
                Mauerwerksart.entries[zufall.nextInt(Mauerwerksart.entries.size)], oben,
                SchnittPosition.entries[zufall.nextInt(SchnittPosition.entries.size)])
            val ausgang = SchichtBerechnung.pruefeUndBerechne(eingabe)
            if (ausgang is BerechnungsAusgang.Erfolg) {
                erfolgreich++
                assertTrue("Snapshot abgelehnt: $eingabe", SchichtBerechnung.pruefeSnapshot(eingabe, ausgang.ergebnis) is BerechnungsAusgang.Erfolg)
            }
        }
        assertTrue(erfolgreich > 100)
    }
}
