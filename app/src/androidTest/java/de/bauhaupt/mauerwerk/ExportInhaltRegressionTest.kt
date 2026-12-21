package de.bauhaupt.mauerwerk

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class ExportInhaltRegressionTest {
    @Test fun csvUndSvgBleibenDeutschUndVerwendenEffektiveWerte() {
        val original = Locale.getDefault()
        try {
            for (locale in listOf(Locale.GERMAN, Locale.ENGLISH, Locale.forLanguageTag("tr"))) {
                Locale.setDefault(locale)
                for (format in listOf(SteinFormat.VIER_DF, SteinFormat.FUENF_DF)) {
                    val e = BerechnungsEingabe(240, format, Hoehenart.BRUESTUNG, 1250,
                        Mauerwerksart.SICHTMAUERWERK, customToleranzMm = 2.12345)
                    val r = SchichtBerechnung.berechne(e)
                    val csv = MauerWerkExporter.generiereCsv(e, r)
                    val svg = MauerWerkExporter.generiereSvgSkizze(e, r)
                    assertTrue(csv.contains("x 113 mm"))
                    assertTrue(csv.contains("± 2,12345 mm"))
                    assertTrue(csv.contains("Wandstärke"))
                    assertTrue(svg.contains("Wand-Skizze"))
                    assertFalse(svg.contains("Upper joint"))
                }
            }
        } finally { Locale.setDefault(original) }
    }
}
