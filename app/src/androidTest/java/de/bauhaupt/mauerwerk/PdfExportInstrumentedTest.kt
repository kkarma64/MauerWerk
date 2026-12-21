package de.bauhaupt.mauerwerk

import android.content.Context
import android.content.ContextWrapper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

class PdfIsolatedContextWrapper(base: Context, private val isolatedCacheDir: File) : ContextWrapper(base) {
    override fun getCacheDir(): File = isolatedCacheDir
}

@RunWith(AndroidJUnit4::class)
class PdfExportInstrumentedTest {

    @Test
    fun generatePdfOnDevice() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(appContext.cacheDir, "export-test-${UUID.randomUUID()}")
        check(tempDir.mkdir())
        val isolatedContext = PdfIsolatedContextWrapper(appContext, tempDir)

        val eingabe = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 2187,
            mauerwerksart = Mauerwerksart.SICHTMAUERWERK,
            obereFugeMm = 12
        )
        val ergebnis = SchichtBerechnung.berechne(eingabe)

        try {
            val pdfFile = MauerWerkExporter.generierePdf(isolatedContext, eingabe, ergebnis)
            assertTrue(pdfFile.exists())
            assertTrue("PDF file must be inside tempDir", pdfFile.canonicalPath.startsWith(tempDir.canonicalPath))
            assertEquals("MauerWerk_Report.pdf", pdfFile.name)

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
