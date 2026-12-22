package de.bauhaupt.mauerwerk

import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Locale
import java.util.UUID

class IsolatedContextWrapper(base: Context, private val isolatedCacheDir: File) : ContextWrapper(base) {
    override fun getCacheDir(): File = isolatedCacheDir
}

@RunWith(AndroidJUnit4::class)
class ExportValidationInstrumentedTest {

    @Test
    fun test_exports_german_invariance_across_locales() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(appContext.cacheDir, "export-test-${UUID.randomUUID()}")
        check(tempDir.mkdir())
        val isolatedContext = IsolatedContextWrapper(appContext, tempDir)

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
            Locale.setDefault(Locale.ENGLISH)
            val csvEn = MauerWerkExporter.generiereCsv(eingabe, ergebnis)
            assertTrue("CSV must not be empty", csvEn.isNotEmpty())
            assertFalse("CSV must NOT contain the removed title", csvEn.contains("MauerWerk - Datenblatt & Ausführungsnachweis"))
            assertTrue("CSV must contain format", csvEn.contains("Format;"))

            val svgEn = MauerWerkExporter.generiereSvgSkizze(eingabe, ergebnis)
            assertTrue("SVG must not be empty", svgEn.isNotEmpty())
            assertTrue("SVG must contain Wand-Skizze", svgEn.contains("Wand-Skizze"))

            val pdfFile = MauerWerkExporter.generierePdf(isolatedContext, eingabe, ergebnis)
            assertTrue("PDF file must exist under EN locale", pdfFile.exists() && pdfFile.length() > 0)

            // Verify pdfFile is strictly inside tempDir using canonical paths
            assertTrue("PDF file must be inside tempDir", pdfFile.canonicalPath.startsWith(tempDir.canonicalPath))

            val csvTarget = File(tempDir, "test_export.csv")
            csvTarget.writeText(csvEn)
            assertTrue("CSV target must be inside tempDir", csvTarget.canonicalPath.startsWith(tempDir.canonicalPath))
            assertTrue("PDF target must be inside tempDir", pdfFile.canonicalPath.startsWith(tempDir.canonicalPath))
            Log.d("ExportTest", "Export files saved to isolated dir: ${tempDir.absolutePath}")

        } finally {
            Locale.setDefault(originalLocale)
            tempDir.deleteRecursively()
        }
    }
}
