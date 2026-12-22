package de.bauhaupt.mauerwerk

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportPngXlsxInstrumentedTest {

    @Test
    fun pngUndXlsxErzeugen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val eingabe = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 1250,
            mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
            obereFugeMm = 12
        )
        val ergebnis = SchichtBerechnung.berechne(eingabe)

        val png = PngExport.generiere(eingabe, ergebnis)
        assertTrue(png.size > 1000)
        assertArrayEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47),
            png.copyOfRange(0, 4)
        )

        val xlsxDatei = MauerWerkExporter.generiereXlsx(context, eingabe, ergebnis)
        assertTrue(xlsxDatei.exists() && xlsxDatei.length() > 500)
        assertEquals("MauerWerk_Daten.xlsx", xlsxDatei.name)

        val pngDatei = MauerWerkExporter.generierePng(context, eingabe, ergebnis)
        assertTrue(pngDatei.exists() && pngDatei.length() > 1000)
        assertEquals("MauerWerk_Skizze.png", pngDatei.name)
    }
}
