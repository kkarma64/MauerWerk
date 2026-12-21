package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class BerechnungsSicherheitTest {
    private fun eingabe(
        hoehe: Int = 1187,
        hoehenart: Hoehenart = Hoehenart.OEFFNUNG,
        position: SchnittPosition = SchnittPosition.OBEN
    ) = BerechnungsEingabe(240, SteinFormat.DREI_DF, hoehenart, hoehe,
        Mauerwerksart.SICHTMAUERWERK,
        obereFugeMm = if (hoehenart == Hoehenart.OEFFNUNG) 12 else 0,
        schnittPosition = position)

    private fun ergebnis(e: BerechnungsEingabe) =
        (SchichtBerechnung.pruefeUndBerechne(e) as BerechnungsAusgang.Erfolg).ergebnis

    private fun fehler(e: BerechnungsEingabe) =
        (SchichtBerechnung.pruefeUndBerechne(e) as BerechnungsAusgang.Fehler).grund

    @Test fun schnittformel_enthaelt_jede_lagerfuge() {
        for (position in SchnittPosition.entries) for (art in Hoehenart.entries) {
            val e = eingabe(hoehe = if (art == Hoehenart.OEFFNUNG) 1187 else 1175,
                hoehenart = art, position = position)
            val r = ergebnis(e)
            assertTrue(r.schnittStatus)
            assertEquals(10, r.anzahlSchichten)
            assertEquals(38.0, r.schnitthoeheMm!!, 0.0001)
            val summe = formelBausteine(r).sumOf { it.anzahl * (it.steinMm + it.fugeMm) } + e.obereFugeMm
            assertEquals(e.zielhoeheMm.toDouble(), summe, 0.0001)
            assertEquals(10, formelBausteine(r).sumOf { it.anzahl })
        }
    }

    @Test fun einzelner_schnitt_ist_masshaltig() {
        val e = eingabe(80, Hoehenart.BRUESTUNG)
        val r = ergebnis(e)
        assertEquals(1, r.anzahlSchichten)
        assertTrue(r.schnittStatus)
        assertEquals(68.0, r.schnitthoeheMm!!, 0.0001)
        assertEquals(80.0, r.schichten.sumOf { it.steinhoeheMm + it.fugendickeMm }, 0.0001)
    }

    @Test fun unloesbar_erzeugt_keine_ersatzschicht() {
        val e = eingabe(20, Hoehenart.BRUESTUNG)
        assertEquals(BerechnungsFehler.KEINE_LOESUNG, fehler(e))
        try {
            SchichtBerechnung.berechne(e)
            fail("berechne darf kein Platzhalter-Ergebnis liefern")
        } catch (expected: IllegalArgumentException) {
            assertEquals(BerechnungsFehler.KEINE_LOESUNG.name, expected.message)
        }
    }

    @Test fun zentimeter_parse_ohne_verdeckte_rundung_oder_ueberlauf() {
        assertEquals(1250, zentimeterAlsMillimeter("125,0"))
        assertEquals(12, zentimeterAlsMillimeter("1.20"))
        assertEquals(5, zentimeterAlsMillimeter(",5"))
        assertEquals(0, zentimeterAlsMillimeter("0"))
        for (wert in listOf("", "-1", "NaN", "Infinity", "1e100", "125,09", "9999999999999999999999")) {
            assertNull(wert, zentimeterAlsMillimeter(wert))
        }
    }

    @Test fun zielhoehe_und_obere_fuge_werden_validiert() {
        assertEquals(BerechnungsFehler.UNGUELTIGE_ZIELHOEHE, fehler(eingabe(0)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_ZIELHOEHE, fehler(eingabe(30_001)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_OBERE_FUGE, fehler(eingabe().copy(obereFugeMm = -1)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_OBERE_FUGE, fehler(eingabe().copy(obereFugeMm = 1187)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_OBERE_FUGE, fehler(eingabe().copy(obereFugeMm = 1188)))
        assertTrue(SchichtBerechnung.pruefeUndBerechne(eingabe().copy(obereFugeMm = 0)) is BerechnungsAusgang.Erfolg)
    }

    @Test fun mehr_als_200_schichten_werden_gefunden() {
        val e = eingabe(26_000, Hoehenart.BRUESTUNG)
        val r = ergebnis(e)
        assertEquals(208, r.anzahlSchichten)
        assertEquals(12.0, r.lagerfugeMm, 0.0001)
        assertFalse(r.schnittStatus)
    }

    @Test fun mindestschnitt_formatbedingt_kein_schnitt_volle_schichten_bleiben_moeglich() {
        val e = BerechnungsEingabe(115, SteinFormat.DF, Hoehenart.BRUESTUNG, 100,
            Mauerwerksart.SICHTMAUERWERK, 0, customMindestSchnittMm = 70)
        assertEquals(BerechnungsFehler.MINDESTSCHNITT_ZU_GROSS, fehler(e))
        val voll = ergebnis(e.copy(zielhoeheMm = 125))
        assertFalse(voll.schnittStatus)
        assertEquals(2, voll.anzahlSchichten)
    }

    @Test fun unzulaessige_kombination_und_parameter_werden_abgewiesen() {
        assertEquals(BerechnungsFehler.UNGUELTIGE_WAND_FORMAT_KOMBINATION,
            fehler(eingabe().copy(wandstaerkeMm = 115, format = SteinFormat.VIER_DF)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_TOLERANZ, fehler(eingabe().copy(customToleranzMm = Double.NaN)))
        assertEquals(BerechnungsFehler.UNGUELTIGE_TOLERANZ, fehler(eingabe().copy(customToleranzMm = -1.0)))
        assertEquals(BerechnungsFehler.UNGUELTIGER_MINDESTSCHNITT, fehler(eingabe().copy(customMindestSchnittMm = 0)))
    }

    @Test fun snapshot_position_kommt_aus_tatsaechlicher_schicht() {
        val unten = eingabe(position = SchnittPosition.UNTEN)
        val snap = ergebnis(unten)
        val falsch = unten.copy(schnittPosition = SchnittPosition.OBEN)
        val validiert = (SchichtBerechnung.pruefeSnapshot(falsch, snap) as BerechnungsAusgang.Erfolg).ergebnis
        assertEquals(SchnittPosition.UNTEN, validiert.schnittPosition)
        assertTrue(validiert.schichten.first().geschnitten)
        assertEquals(SchnittPosition.UNTEN, validiert.schichten.first().schnittPosition)
        assertEquals(snap.schnitthoeheMm, validiert.schnitthoeheMm)
    }

    @Test fun historischer_snapshot_mit_vertauschter_metadatenposition_wird_konsistent() {
        val e = eingabe(position = SchnittPosition.OBEN)
        val snap = ergebnis(e)
        val falsch = snap.copy(schnittPosition = SchnittPosition.UNTEN,
            schichten = snap.schichten.map {
                if (it.geschnitten) it.copy(schnittPosition = SchnittPosition.UNTEN) else it
            })
        val validiert = (SchichtBerechnung.pruefeSnapshot(e, falsch) as BerechnungsAusgang.Erfolg).ergebnis
        assertEquals(SchnittPosition.OBEN, validiert.schnittPosition)
        assertTrue(validiert.schichten.last().geschnitten)
        assertEquals(SchnittPosition.OBEN, validiert.schichten.last().schnittPosition)
    }

    @Test fun nicht_masshaltiger_snapshot_wird_abgewiesen() {
        val e = eingabe()
        val snap = ergebnis(e)
        val falsch = snap.copy(schichten = snap.schichten.mapIndexed { i, s ->
            if (i == 0) s.copy(steinhoeheMm = s.steinhoeheMm + 3.0) else s
        })
        val ausgang = SchichtBerechnung.pruefeSnapshot(e, falsch) as BerechnungsAusgang.Fehler
        assertEquals(BerechnungsFehler.UNGUELTIGER_SNAPSHOT, ausgang.grund)
    }

    @Test fun eigenschaft_alle_gefundenen_loesungen_sind_masshaltig_und_toleriert() {
        for (hoehenart in Hoehenart.entries) for (hoehe in 30..1500 step 7) {
            val e = eingabe(hoehe, hoehenart)
            val ausgang = SchichtBerechnung.pruefeUndBerechne(e)
            if (ausgang is BerechnungsAusgang.Erfolg) {
                val r = ausgang.ergebnis
                val summe = r.schichten.sumOf { it.steinhoeheMm + it.fugendickeMm } +
                    if (hoehenart == Hoehenart.OEFFNUNG) e.obereFugeMm else 0
                assertEquals(hoehe.toDouble(), summe, 0.0001)
                assertTrue(abs(r.lagerfugeMm - r.normfugeMm) <= e.mauerwerksart.toleranzMm + 0.0001)
                assertTrue(r.schichten.all { it.fugendickeMm > 0.0 && it.steinhoeheMm > 0.0 })
                assertTrue(r.schichten.count { it.geschnitten } <= 1)
            }
        }
    }
}
