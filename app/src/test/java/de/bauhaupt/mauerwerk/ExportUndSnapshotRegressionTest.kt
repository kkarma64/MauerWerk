package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

class ExportUndSnapshotRegressionTest {
    private fun eingabe(hoehe: Int = 1250, art: Hoehenart = Hoehenart.BRUESTUNG) = BerechnungsEingabe(
        175, SteinFormat.DREI_DF, art, hoehe, Mauerwerksart.SICHTMAUERWERK, obereFugeMm = 12)

    @Test fun widerspruechlicheKennwerteWerdenAbgelehnt() {
        val e = eingabe()
        val r = SchichtBerechnung.berechne(e)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r) is BerechnungsAusgang.Erfolg)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r.copy(schichthoeheMm = 999.0, normfugeMm = 80.0,
            abweichungZurNormfugeMm = 300.0)) is BerechnungsAusgang.Fehler)
    }

    @Test fun gegenlaeufigFalscheVollsteinHoehenWerdenAbgelehnt() {
        val e = eingabe(); val r = SchichtBerechnung.berechne(e)
        val liste = r.schichten.toMutableList()
        liste[0] = liste[0].copy(steinhoeheMm = 133.0)
        liste[1] = liste[1].copy(steinhoeheMm = 93.0)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r.copy(schichten = liste)) is BerechnungsAusgang.Fehler)
    }

    @Test fun restUndBrustfugeMuessenStimmen() {
        val e = eingabe(1375); val r = SchichtBerechnung.berechne(e)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r.copy(obereFugeMm = 12)) is BerechnungsAusgang.Fehler)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r.copy(reststueckMm = 10.0)) is BerechnungsAusgang.Fehler)
        val mitSchnitt = eingabe(1100)
        val schnitt = SchichtBerechnung.berechne(mitSchnitt)
        assertTrue(schnitt.schnittStatus)
        assertTrue(SchichtBerechnung.pruefeSnapshot(mitSchnitt, schnitt) is BerechnungsAusgang.Erfolg)
        assertTrue(SchichtBerechnung.pruefeSnapshot(mitSchnitt, schnitt.copy(reststueckMm = 0.0)) is BerechnungsAusgang.Fehler)
    }

    @Test fun snapshotMussGespeicherteGrenzenEinhalten() {
        val e = eingabe(1100).copy(customToleranzMm = 4.0, customMindestSchnittMm = 30)
        val r = SchichtBerechnung.berechne(e)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e, r) is BerechnungsAusgang.Erfolg)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e.copy(customToleranzMm = Double.NaN), r) is BerechnungsAusgang.Fehler)
        assertTrue(SchichtBerechnung.pruefeSnapshot(e.copy(customMindestSchnittMm = 999), r) is BerechnungsAusgang.Fehler)
        val toleranzEingabe = eingabe(1252).copy(customToleranzMm = 4.0)
        val toleranzSnapshot = SchichtBerechnung.berechne(toleranzEingabe)
        assertTrue(toleranzSnapshot.abweichungZurNormfugeMm > 0.01)
        assertTrue(SchichtBerechnung.pruefeSnapshot(toleranzEingabe.copy(customToleranzMm = 0.0), toleranzSnapshot) is BerechnungsAusgang.Fehler)
        val schnittEingabe = eingabe(1200)
        val schnitt = SchichtBerechnung.berechne(schnittEingabe)
        assertTrue(schnitt.schnittStatus && schnitt.schnitthoeheMm!! < 70.0)
        assertTrue(SchichtBerechnung.pruefeSnapshot(schnittEingabe.copy(customMindestSchnittMm = 70), schnitt) is BerechnungsAusgang.Fehler)
    }

    @Test fun exportAbmessungenUndIndividuelleToleranz() {
        SteinFormat.entries.forEach { format ->
            assertTrue(ExportGrundlagen.steinDimensionen(format).endsWith("x ${steinDaten(format).steinhoeheMm} mm"))
        }
        assertEquals("240 x 240 x 113 mm", ExportGrundlagen.steinDimensionen(SteinFormat.VIER_DF))
        assertEquals("300 x 240 x 113 mm", ExportGrundlagen.steinDimensionen(SteinFormat.FUENF_DF))
        assertEquals("2,12345", ExportGrundlagen.toleranzText(eingabe().copy(customToleranzMm = 2.12345)))
    }

    @Test fun svgIstDeutschGueltigUndPasstAufDieSeite() {
        val alteLocale = Locale.getDefault()
        try {
            for (locale in listOf(Locale.GERMANY, Locale.US, Locale.forLanguageTag("tr"))) {
                Locale.setDefault(locale)
                for (hoehe in listOf(1250, 15000, 29938)) {
                    val e = BerechnungsEingabe(115, SteinFormat.DF, Hoehenart.BRUESTUNG, hoehe,
                        Mauerwerksart.HINTERMAUERWERK, customToleranzMm = 20.0)
                    val r = SchichtBerechnung.berechne(e)
                    val svg = SvgExport.generiere(e, r)
                    assertTrue(svg.contains("Wand-Skizze")); assertTrue(svg.contains("OK Rohfußboden"))
                    assertFalse(svg.contains("Upper joint"))
                    val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(svg)))
                    val rects = doc.getElementsByTagName("rect")
                    val schichtRects = (0 until rects.length).map { rects.item(it) as org.w3c.dom.Element }
                        .filter { it.hasAttribute("data-typ") }
                    assertEquals("stein", schichtRects[0].getAttribute("data-typ"))
                    assertEquals(r.anzahlSchichten.toString(), schichtRects[0].getAttribute("data-schicht"))
                    assertEquals("lagerfuge", schichtRects[1].getAttribute("data-typ"))
                    val viewHeight = doc.documentElement.getAttribute("viewBox").split(" ").last().toDouble()
                    schichtRects.forEach { rect ->
                        val y = rect.getAttribute("y").toDouble()
                        val h = rect.getAttribute("height").toDouble()
                        assertTrue("außerhalb: $y + $h", y >= 0 && y + h <= viewHeight)
                    }
                    assertTrue(svg.contains("1. Schicht"))
                    assertFalse(svg.contains("Maß:"))
                    assertTrue(svg.contains("Voller Stein"))
                }
            }
        } finally { Locale.setDefault(alteLocale) }
    }

    @Test fun svgSchnittlagenUndNullFuge() {
        for (position in SchnittPosition.entries) {
            val e = eingabe(1100).copy(schnittPosition = position)
            val r = SchichtBerechnung.berechne(e)
            assertTrue(r.schnittStatus)
            val svg = SvgExport.generiere(e, r)
            val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(InputSource(StringReader(svg)))
            val rects = doc.getElementsByTagName("rect")
            val steine = (0 until rects.length).map { rects.item(it) as org.w3c.dom.Element }
                .filter { it.getAttribute("data-typ") == "stein" }
            assertEquals(r.schichten.asReversed().map { it.nummer.toString() }, steine.map { it.getAttribute("data-schicht") })
            val cut = steine.single { it.getAttribute("fill") == "#ffc66d" }
            assertEquals(if (position == SchnittPosition.OBEN) r.anzahlSchichten.toString() else "1", cut.getAttribute("data-schicht"))
            assertTrue(svg.contains("(Geschnitten)"))
            assertFalse(svg.contains("data-typ=\"obere-fuge\""))
        }
        val e = eingabe(1250, Hoehenart.OEFFNUNG).copy(obereFugeMm = 0)
        assertTrue(SvgExport.generiere(e, SchichtBerechnung.berechne(e)).contains("data-typ=\"obere-fuge\""))
    }

    @Test fun svgZeigtObereFuge() {
        val e = eingabe(1262, Hoehenart.OEFFNUNG); val r = SchichtBerechnung.berechne(e)
        assertTrue(SvgExport.generiere(e, r).contains("data-typ=\"obere-fuge\""))
        assertTrue(SvgExport.generiere(e, r).contains("Obere Fuge"))
        assertTrue(SvgExport.generiere(e, r).contains("1,20 cm"))
        assertTrue(SvgExport.generiere(e, r).contains("Gesamthöhe: 126,2 cm"))
    }
}
