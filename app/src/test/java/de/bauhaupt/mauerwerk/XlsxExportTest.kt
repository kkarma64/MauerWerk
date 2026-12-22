package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream

class XlsxExportTest {

    @Test
    fun xlsxAusCsvEnthaeltZeilenUndEscapetXml() {
        val csv = "\uFEFFFormat;3DF\nWandst\u00e4rke;24,0 cm\nHinweis;Granit & <Stein> \"roh\"\n"
        val bytes = XlsxExport.generiereAusCsv(csv)
        assertTrue(bytes.size > 2)
        assertEquals(0x50.toByte(), bytes[0])
        assertEquals(0x4B.toByte(), bytes[1])

        val eintraege = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var eintrag = zip.nextEntry
            while (eintrag != null) {
                eintraege[eintrag.name] = zip.readBytes().toString(Charsets.UTF_8)
                eintrag = zip.nextEntry
            }
        }
        assertTrue(eintraege.containsKey("[Content_Types].xml"))
        assertTrue(eintraege.containsKey("xl/workbook.xml"))
        val blatt = eintraege.getValue("xl/worksheets/sheet1.xml")
        assertTrue(blatt.contains("Wandst\u00e4rke"))
        assertTrue(blatt.contains("24,0 cm"))
        assertTrue(blatt.contains("Granit &amp; &lt;Stein&gt; &quot;roh&quot;"))
        assertFalse(blatt.contains("\uFEFF"))
    }
}
