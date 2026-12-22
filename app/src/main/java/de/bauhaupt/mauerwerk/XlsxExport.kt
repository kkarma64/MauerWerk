package de.bauhaupt.mauerwerk

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimales XLSX (Office Open XML) ohne neue Abhaengigkeit: fester
 * Tabellenaufbau Bezeichnung | Wert, Inhalte exakt wie der CSV-Export
 * (deutsch, Dezimalkomma als Text). Alle Zellen inlineStr.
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
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>"""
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
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>"""
            )
            eintrag("xl/worksheets/sheet1.xml", blattXml(zeilen))
        }
        return ausgabe.toByteArray()
    }

    private fun blattXml(zeilen: List<List<String>>): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>\n")
        zeilen.forEachIndexed { zeilenIndex, felder ->
            val zeileNr = zeilenIndex + 1
            sb.append("<row r=\"").append(zeileNr).append("\">")
            felder.forEachIndexed { feldIndex, feld ->
                sb.append("<c r=\"").append(spaltenName(feldIndex)).append(zeileNr)
                    .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                    .append(xmlText(feld))
                    .append("</t></is></c>")
            }
            sb.append("</row>\n")
        }
        sb.append("</sheetData></worksheet>")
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
