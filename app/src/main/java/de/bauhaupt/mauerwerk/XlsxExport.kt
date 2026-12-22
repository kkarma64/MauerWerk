package de.bauhaupt.mauerwerk

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimales XLSX (Office Open XML) ohne neue Abhaengigkeit: Inhalte exakt
 * wie der CSV-Export (deutsch, Dezimalkomma als Text, alle Zellen
 * inlineStr), aber optisch aufbereitet (Phase 3b):
 * - Tabellenkopf (Zeile "Zeilentyp;...") fett weiss auf Primaerocher,
 *   zentriert mit Zeilenumbruch,
 * - Schluessel-Zeilen (Format, Wandstaerke, ...) Beschriftung fett auf
 *   Sand, Wert daneben, beide mit duennem Rahmen,
 * - Datenzeilen mit Rahmen, Zahlen-Spalten rechtsbuendig, dezentes
 *   Zeilenband im Hintergrund,
 * - Spaltenbreiten aus dem laengsten Inhalt, Kopfzeile als AutoFilter,
 *   Druck-Setup A4 quer, fit-to-page.
 */
object XlsxExport {

    fun generiere(eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): ByteArray =
        generiereAusCsv(MauerWerkExporter.generiereCsv(eingabe, ergebnis))

    fun generiereAusCsv(csvText: String): ByteArray {
        val zeilen = csvText.trimStart('\uFEFF')
            .lineSequence()
            .filter { it.isNotEmpty() }
            .map { zeile -> zeile.split(";") }
            .toList()
        val ausgabe = ByteArrayOutputStream()
        ZipOutputStream(ausgabe).use { zip ->
            fun eintrag(name: String, inhalt: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(inhalt.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            eintrag(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/></Types>"""
            )
            eintrag(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>"""
            )
            eintrag(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="MauerWerk" sheetId="1" r:id="rId1"/></sheets></workbook>"""
            )
            eintrag(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/></Relationships>"""
            )
            eintrag("xl/styles.xml", stylesXml())
            eintrag("xl/worksheets/sheet1.xml", blattXml(zeilen))
        }
        return ausgabe.toByteArray()
    }

    // Zellformate (cellXfs): 0=Standard, 1=Tabellenkopf, 2=Schluessel,
    // 3=Wert, 4=Daten links, 5=Daten rechts, 6=Band links, 7=Band rechts.
    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><fonts count="3"><font><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font></fonts><fills count="5"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF8B5C00"/><bgColor rgb="FF8B5C00"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF0E4CF"/><bgColor rgb="FFF0E4CF"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF4F6F8"/><bgColor rgb="FFF4F6F8"/></patternFill></fill></fills><borders count="2"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style="thin"><color rgb="FFC6CDD3"/></left><right style="thin"><color rgb="FFC6CDD3"/></right><top style="thin"><color rgb="FFC6CDD3"/></top><bottom style="thin"><color rgb="FFC6CDD3"/></bottom><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="8"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf><xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""

    private fun blattXml(zeilen: List<List<String>>): String {
        val kopfIndex = zeilen.indexOfFirst { it.firstOrNull() == "Zeilentyp" }
        val spalten = zeilen.maxOfOrNull { it.size } ?: 0
        // Tabellenende fuer den AutoFilter: vor einer etwaigen HINWEIS-Zeile.
        var tabellenEnde = zeilen.size
        if (kopfIndex >= 0) {
            for (i in kopfIndex + 1 until zeilen.size) {
                if (zeilen[i].firstOrNull()?.startsWith("HINWEIS") == true) {
                    tabellenEnde = i
                    break
                }
            }
        }
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetPr><pageSetUpPr fitToPage=\"1\"/></sheetPr>")
        if (zeilen.isNotEmpty() && spalten > 0) {
            sb.append("<dimension ref=\"A1:").append(spaltenName(spalten - 1))
                .append(zeilen.size).append("\"/>")
        }
        sb.append("<sheetViews><sheetView workbookViewId=\"0\"/></sheetViews>")
        sb.append("<cols>")
        for (spalte in 0 until spalten) {
            val maxLaenge = zeilen.maxOfOrNull { zeile -> zeile.getOrNull(spalte)?.length ?: 0 } ?: 0
            val breite = (maxLaenge + 2).coerceIn(11, 44)
            sb.append("<col min=\"").append(spalte + 1).append("\" max=\"").append(spalte + 1)
                .append("\" width=\"").append(breite).append("\" customWidth=\"1\"/>")
        }
        sb.append("</cols><sheetData>\n")
        zeilen.forEachIndexed { zeilenIndex, felder ->
            val zeileNr = zeilenIndex + 1
            val istKopf = kopfIndex >= 0 && zeilenIndex == kopfIndex
            val istBand = kopfIndex >= 0 && zeilenIndex > kopfIndex && (zeilenIndex - kopfIndex) % 2 == 0
            sb.append("<row r=\"").append(zeileNr).append("\"")
            if (istKopf) sb.append(" ht=\"30\" customHeight=\"1\"")
            sb.append(">")
            felder.forEachIndexed { feldIndex, feld ->
                val stil = when {
                    istKopf -> 1
                    kopfIndex < 0 || zeilenIndex < kopfIndex ->
                        if (feldIndex == 0) 2 else 3
                    istBand -> if (feldIndex >= 3) 7 else 6
                    else -> if (feldIndex >= 3) 5 else 4
                }
                sb.append("<c r=\"").append(spaltenName(feldIndex)).append(zeileNr)
                    .append("\" s=\"").append(stil)
                    .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    .append(xmlText(feld))
                    .append("</t></is></c>")
            }
            sb.append("</row>\n")
        }
        sb.append("</sheetData>")
        if (kopfIndex >= 0 && spalten > 0 && tabellenEnde > kopfIndex) {
            sb.append("<autoFilter ref=\"A").append(kopfIndex + 1).append(":")
                .append(spaltenName(spalten - 1)).append(tabellenEnde).append("\"/>")
        }
        sb.append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.5\" bottom=\"0.5\" header=\"0.3\" footer=\"0.3\"/>")
        sb.append("<pageSetup orientation=\"landscape\" paperSize=\"9\" fitToWidth=\"1\" fitToHeight=\"0\"/>")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun spaltenName(index: Int): String {
        var n = index
        val sb = StringBuilder()
        do {
            sb.append('A' + (n % 26))
            n = n / 26 - 1
        } while (n >= 0)
        return sb.reverse().toString()
    }

    private fun xmlText(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
}
