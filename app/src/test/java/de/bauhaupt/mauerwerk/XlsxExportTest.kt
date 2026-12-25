package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class XlsxExportTest {

    private fun eintraegeVon(bytes: ByteArray): Map<String, String> {
        val eintraege = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            var eintrag = zip.nextEntry
            while (eintrag != null) {
                eintraege[eintrag.name] = zip.readBytes().toString(Charsets.UTF_8)
                eintrag = zip.nextEntry
            }
        }
        return eintraege
    }

    private fun istWohlgeformtesXml(xml: String): Boolean {
        DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)))
        return true
    }

    @Test
    fun xlsxAusCsvEnthaeltZeilenUndEscapetXml() {
        val csv = "\uFEFFFormat;3DF\nWandst\u00e4rke;24,0 cm\nHinweis;Granit & <Stein> \"roh\"\n"
        val bytes = XlsxExport.generiereAusCsv(csv)
        assertTrue(bytes.size > 2)
        assertEquals(0x50.toByte(), bytes[0])
        assertEquals(0x4B.toByte(), bytes[1])

        val eintraege = eintraegeVon(bytes)
        assertTrue(eintraege.containsKey("[Content_Types].xml"))
        assertTrue(eintraege.containsKey("xl/workbook.xml"))
        val blatt = eintraege.getValue("xl/worksheets/sheet1.xml")
        assertTrue(blatt.contains("Wandst\u00e4rke"))
        assertTrue(blatt.contains("24,0 cm"))
        assertTrue(blatt.contains("Granit &amp; &lt;Stein&gt; &quot;roh&quot;"))
        assertFalse(blatt.contains("\uFEFF"))
    }

    @Test
    fun xlsxMitKopfzeileHatTitelFreezeMergesUndDrucktitel() {
        val csv = "Format;3DF (24,0 \u00d7 11,3 \u00d7 7,1 cm)\n" +
            "Wandst\u00e4rke;24,0 cm\n" +
            "Zeilentyp;Schicht-Nr.;Schnittstatus;Schichth\u00f6he [cm];" +
            "Kumulativh\u00f6he [cm];Obere Fuge [cm]\n" +
            "Schicht;1;voll;11,30;11,3;\n" +
            "Obere Fuge;;;;125,0;1,20\n" +
            "HINWEIS: Fugenanpassung durchgef\u00fchrt\n" +
            "Die Berechnungslogik w\u00e4hlte eine geringf\u00fcgige Fugenanpassung, " +
            "um die lichte \u00d6ffnungsh\u00f6he ma\u00dfhaltig zu erreichen.\n"
        val eintraege = eintraegeVon(XlsxExport.generiereAusCsv(csv))
        val blatt = eintraege.getValue("xl/worksheets/sheet1.xml")
        val workbook = eintraege.getValue("xl/workbook.xml")
        val styles = eintraege.getValue("xl/styles.xml")

        // Inhalte bleiben erhalten, Titel ist zusammengefasst.
        assertTrue(blatt.contains("Format: 3DF"))
        assertTrue(blatt.contains("Wandst\u00e4rke"))
        assertTrue(blatt.contains("24,0 cm"))
        assertTrue(blatt.contains("Obere Fuge"))
        assertTrue(blatt.contains("HINWEIS: Fugenanpassung durchgef\u00fchrt"))

        // Titel, Stammdaten-Wert und HINWEIS-Zeilen sind zusammengefasst.
        assertTrue(blatt.contains("<mergeCell ref=\"A1:F1\""))
        assertTrue(blatt.contains("<mergeCell ref=\"B2:F2\""))
        assertTrue(blatt.contains("<mergeCell ref=\"A6:F6\""))

        // Kopfzeile (Zeile 3) ist eingefroren, Gitternetz aus.
        assertTrue(blatt.contains("<pane ySplit=\"3\" topLeftCell=\"A4\""))
        assertTrue(blatt.contains("showGridLines=\"0\""))

        // Dunkler Titelbalken mit 16-pt-Schrift in den Styles.
        assertTrue(styles.contains("FF543800"))
        assertTrue(styles.contains("<sz val=\"16\""))

        // Zahlenformate 0 / 0.00 / 0.0 fuer die Spalten B/D/E.
        assertTrue(styles.contains("<numFmt numFmtId=\"164\" formatCode=\"0\""))
        assertTrue(styles.contains("<numFmt numFmtId=\"165\" formatCode=\"0.00\""))
        assertTrue(styles.contains("<numFmt numFmtId=\"166\" formatCode=\"0.0\""))
        assertTrue(styles.contains("<cellXfs count=\"22\""))

        // Spalten B/D/E der Datenzeilen sind echte Zahlen (kein Text mehr):
        // Schicht-Zeile (Zeile 4) ohne Band, Obere-Fuge-Zeile (Zeile 5).
        assertTrue(blatt.contains("<c r=\"B4\" s=\"13\"><v>1</v></c>"))
        assertTrue(blatt.contains("<c r=\"D4\" s=\"14\"><v>11.30</v></c>"))
        assertTrue(blatt.contains("<c r=\"E4\" s=\"15\"><v>11.3</v></c>"))
        assertTrue(blatt.contains("<c r=\"E5\" s=\"21\"><v>125.0</v></c>"))
        assertFalse(blatt.contains(">11,30</t>"))
        assertFalse(blatt.contains(">11,3</t>"))
        // Spalte F bleibt Text.
        assertTrue(blatt.contains(">1,20</t>"))

        // Drucktitel (Kopfzeile Zeile 3) und Druckbereich in der Arbeitsmappe.
        assertTrue(workbook.contains("_xlnm.Print_Titles"))
        assertTrue(workbook.contains("\$3:\$3"))
        assertTrue(workbook.contains("_xlnm.Print_Area"))

        // Beide XML-Dokumente sind wohlgeformt (parse wirft sonst).
        assertTrue(istWohlgeformtesXml(blatt))
        assertTrue(istWohlgeformtesXml(workbook))
        assertTrue(istWohlgeformtesXml(styles))
    }
}
