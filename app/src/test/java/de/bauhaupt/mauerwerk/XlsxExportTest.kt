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

    @Test
    fun xlsxIstOptischGestaltet() {
        val csv = "Format;3DF (240 x 175)\nWandst\u00e4rke;24,0 cm\n" +
            "Zeilentyp;Schicht-Nr.;Schnittstatus;Schichth\u00f6he [cm];Kumulativh\u00f6he [cm];Obere Fuge [cm]\n" +
            "Schicht;1;voll;1,20;1,2;\nSchicht;2;geschnitten;0,80;2,0;\n"
        val bytes = XlsxExport.generiereAusCsv(csv)

        val eintraege = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var eintrag = zip.nextEntry
            while (eintrag != null) {
                eintraege[eintrag.name] = zip.readBytes().toString(Charsets.UTF_8)
                eintrag = zip.nextEntry
            }
        }

        // Styles mit Vorlage-Farben sind enthalten und verdrahtet.
        val styles = eintraege.getValue("xl/styles.xml")
        assertTrue(styles.contains("FF8B5C00")) // Primaerocher (Kopfzeile)
        assertTrue(styles.contains("FFF0E4CF")) // Sand (Schluessel-Beschriftungen)
        assertTrue(eintraege.getValue("[Content_Types].xml").contains("/xl/styles.xml"))
        assertTrue(eintraege.getValue("xl/_rels/workbook.xml.rels").contains("styles.xml"))

        val blatt = eintraege.getValue("xl/worksheets/sheet1.xml")
        assertTrue(blatt.contains("<cols>")) // Spaltenbreiten
        assertTrue(blatt.contains("s=\"1\"")) // Kopfzeilen-Format
        assertTrue(blatt.contains("s=\"2\"")) // Beschriftungs-Format
        assertTrue(blatt.contains("<autoFilter ref=\"A3:F5\"/>"))
        assertTrue(blatt.contains("orientation=\"landscape\""))
    }
}
