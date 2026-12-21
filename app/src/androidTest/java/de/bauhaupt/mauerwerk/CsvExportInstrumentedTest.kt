package de.bauhaupt.mauerwerk

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class CsvExportInstrumentedTest {

    @Test
    fun test_generiere_csv_invariance_across_locales() {
        val eingabe = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 1250,
            mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
            obereFugeMm = 12
        )
        val ergebnis = SchichtBerechnung.berechne(eingabe)

        val originalLocale = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            val csvGerman = MauerWerkExporter.generiereCsv(eingabe, ergebnis)

            Locale.setDefault(Locale.ENGLISH)
            val csvEnglish = MauerWerkExporter.generiereCsv(eingabe, ergebnis)

            assertEquals(csvGerman, csvEnglish)
            assertTrue("CSV must start with UTF-8 BOM and Format", csvGerman.startsWith("\uFEFFFormat;"))
            val bytes = csvGerman.toByteArray(Charsets.UTF_8)
            assertTrue("UTF-8 BOM bytes", bytes.take(3) == listOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            assertTrue(csvGerman.contains("Wandstärke;"))
            assertTrue(csvGerman.contains("Höhenart;Öffnungsmaß"))
            assertTrue(csvGerman.contains("Zielhöhe;"))
            assertTrue(csvGerman.contains("Schichtenmaß;"))
            assertTrue(csvGerman.contains("±"))
            assertTrue("CSV must contain German decimal comma", csvGerman.contains(","))

            Log.d("CsvExportTest", "--- CSV EXPORT START ---\n$csvGerman\n--- CSV EXPORT END ---")

        } finally {
            Locale.setDefault(originalLocale)
        }
    }
}
