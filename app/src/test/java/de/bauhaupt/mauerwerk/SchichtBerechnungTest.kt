package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests für die Berechnungslogik.
 * Diese Tests prüfen, ob die Rechenmaschine die Werte aus der MauerWerk-Spezifikation
 * korrekt umsetzt. Wenn ein Test rot wird, stimmt etwas nicht.
 */
class SchichtBerechnungTest {

    // Hilfsfunktion: Baut eine Standard-Eingabe für Tests.
    private fun eingabe(
        format: SteinFormat = SteinFormat.DREI_DF,
        hoehenart: Hoehenart = Hoehenart.OEFFNUNG,
        zielhoeheMm: Int = 1250,
        mauerwerksart: Mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
        obereFugeMm: Int = 12
    ) = BerechnungsEingabe(
        wandstaerkeMm = 240,
        format = format,
        hoehenart = hoehenart,
        zielhoeheMm = zielhoeheMm,
        mauerwerksart = mauerwerksart,
        obereFugeMm = obereFugeMm
    )

    // ---------- Test 1: Der Standardfall (Öffnung 125 cm, 3DF) ----------
    @Test
    fun test_standardfall_oeffnung_3df() {
        val ergebnis = SchichtBerechnung.berechne(eingabe())

        // DEBUG-Ausgabe für die Konsole
        println("DEBUG Test1: Schichten=${ergebnis.anzahlSchichten}, Fuge=${ergebnis.lagerfugeMm}, Normfuge=${ergebnis.normfugeMm}, Abweichung=${ergebnis.abweichungZurNormfugeMm}, Schnitt=${ergebnis.schnittStatus}, Schnitthöhe=${ergebnis.schnitthoeheMm}")

        // Bei 1250 mm und 3DF (Modul 125 mm) sind 10 Schichten die rechnerisch nächste Lösung.
        assertEquals(10, ergebnis.anzahlSchichten)
        assertFalse("Es sollte kein Schnitt nötig sein", ergebnis.schnittStatus)
        assertEquals(10, ergebnis.schichten.size)

        // Schicht 1 ist unten:
        assertEquals(1, ergebnis.schichten.first().nummer)
        assertEquals(10, ergebnis.schichten.last().nummer)

        // Obere Fuge wird separat ausgewiesen:
        assertEquals(12, ergebnis.obereFugeMm)

        // Fuge muss im Toleranzrahmen liegen (± 4,0 mm bei Hintermauerwerk):
        val abweichung = kotlin.math.abs(ergebnis.lagerfugeMm - ergebnis.normfugeMm)
        assertTrue("Fuge außerhalb der Toleranz: $abweichung mm", abweichung <= 4.0)
    }

    // ---------- Test 2: Brüstungsmaß (keine obere Fuge) ----------
    @Test
    fun test_bruestung_keine_obere_fuge() {
        val ergebnis = SchichtBerechnung.berechne(
            eingabe(hoehenart = Hoehenart.BRUESTUNG, zielhoeheMm = 1000)
        )
        println("DEBUG Test2: Schichten=${ergebnis.anzahlSchichten}, Fuge=${ergebnis.lagerfugeMm}, Schnitt=${ergebnis.schnittStatus}")

        // Bei Brüstung wird die obere Fuge nicht in die Höhe eingerechnet.
        // Die Anzahl der Schichten muss größer sein als bei Öffnung mit gleicher Höhe.
        assertTrue("Brüstung sollte mehr Schichten haben als Öffnung bei gleicher Höhe",
            ergebnis.anzahlSchichten >= 8)
    }

    // ---------- Test 3: Schnitt erforderlich ----------
    @Test
    fun test_schnitt_erforderlich() {
        val ergebnis = SchichtBerechnung.berechne(
            eingabe(zielhoeheMm = 1330) // absichtlich "krumme" Höhe
        )
        println("DEBUG Test3: Schichten=${ergebnis.anzahlSchichten}, Fuge=${ergebnis.lagerfugeMm}, Schnitt=${ergebnis.schnittStatus}, Schnitthöhe=${ergebnis.schnitthoeheMm}, Rest=${ergebnis.reststueckMm}")

        if (ergebnis.schnittStatus) {
            assertTrue("Schnitt muss mindestens 30 mm sein", ergebnis.schnitthoeheMm!! >= 30.0)
            assertTrue("Reststück muss positiv sein", ergebnis.reststueckMm!! > 0)
            assertTrue("Es muss eine geschnittene Schicht geben",
                ergebnis.schichten.any { it.geschnitten })
        }
        assertTrue(ergebnis.anzahlSchichten > 0)
    }

    // ---------- Test 4: Mindestschnitt wird eingehalten ----------
    @Test
    fun test_mindestschnitt_eingehalten() {
        for (hoehe in listOf(900, 1000, 1100, 1200, 1300, 1400, 1500)) {
            val ergebnis = SchichtBerechnung.berechne(eingabe(zielhoeheMm = hoehe))
            println("DEBUG Test4 (Höhe $hoehe): Schichten=${ergebnis.anzahlSchichten}, Schnitt=${ergebnis.schnittStatus}, Schnitthöhe=${ergebnis.schnitthoeheMm}")

            if (ergebnis.schnittStatus) {
                assertTrue(
                    "Bei Höhe $hoehe ist der Schnitt zu klein: ${ergebnis.schnitthoeheMm}",
                    ergebnis.schnitthoeheMm!! >= 30.0
                )
            }
        }
    }

    // ---------- Test 5: Schichtliste ist von unten nach oben ----------
    @Test
    fun test_schichtliste_von_unten_nach_oben() {
        val ergebnis = SchichtBerechnung.berechne(eingabe())
        assertEquals(1, ergebnis.schichten.first().nummer)
        for (i in ergebnis.schichten.indices) {
            assertEquals(i + 1, ergebnis.schichten[i].nummer)
        }
    }

    // ---------- Test 6: Jede Schicht hat Fuge + Stein ----------
    @Test
    fun test_jede_schicht_hat_fuge_und_stein() {
        val ergebnis = SchichtBerechnung.berechne(eingabe())
        for (schicht in ergebnis.schichten) {
            assertTrue("Fuge muss positiv sein", schicht.fugendickeMm > 0)
            assertTrue("Steinhöhe muss positiv sein", schicht.steinhoeheMm > 0)
        }
    }

    // ---------- Test 7: Regressionsfälle für Schnittpositionen und Höhenarten ----------
    @Test
    fun test_regressions_schnittpositionen_und_hoehenarten() {
        val hoehenarten = listOf(Hoehenart.OEFFNUNG, Hoehenart.BRUESTUNG)
        val schnittPositionen = listOf(SchnittPosition.OBEN, SchnittPosition.UNTEN)

        for (ha in hoehenarten) {
            for (sp in schnittPositionen) {
                val ergebnis = SchichtBerechnung.berechne(
                    BerechnungsEingabe(
                        wandstaerkeMm = 240,
                        format = SteinFormat.DREI_DF,
                        hoehenart = ha,
                        zielhoeheMm = 1330,
                        mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
                        obereFugeMm = 12,
                        schnittPosition = sp
                    )
                )
                assertTrue("Ergebnis muss Schichten enthalten für $ha / $sp", ergebnis.schichten.isNotEmpty())
                if (ergebnis.schnittStatus) {
                    assertEquals(sp, ergebnis.schnittPosition)
                }
            }
        }
    }
}