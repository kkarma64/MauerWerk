package de.bauhaupt.mauerwerk

import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Minimales XLSX (Office Open XML) ohne neue Abhaengigkeit: Inhalte wie
 * der CSV-Export (deutsch). Die Zahlenspalten B (Schicht-Nr.), D
 * (Schichthoehe) und E (Kumulativhoehe) der Datenzeilen sind echte
 * Zahlen mit den Formaten 0 / 0.00 / 0.0 statt Text (Anzeige wie im
 * CSV); alle uebrigen Zellen bleiben Text (inlineStr). Optisch
 * aufbereitet:
 * - Titelbalken (Zeile 1, Format + Dimensionen) dunkelbraun, weiss,
 *   16 pt fett, ueber die Tabellenbreite zusammengefasst,
 * - Stammdaten-Zeilen (Wandstaerke, Mauerwerksart, ...) mit fetter
 *   Beschriftung auf Sand in Spalte A; der Wert ist von Spalte B bis
 *   zum Tabellenende zusammengefasst, damit lange Werte nicht aus der
 *   schmalen Spalte B ragen,
 * - Tabellenkopf (Zeile "Zeilentyp;...") fett weiss auf Primaerocher,
 *   zentriert mit Zeilenumbruch und dunkler Unterkante,
 * - Datenzeilen mit Rahmen, Zahlen-Spalten rechtsbuendig, dezentes
 *   Zeilenband in warmem Sand; die Zeile "Obere Fuge" ist darueber
 *   fett auf Sand hervorgehoben,
 * - HINWEIS-Zeilen am Ende breit zusammengefasst mit Zeilenumbruch
 *   (erste fett, folgende kursiv) auf hellem Sand,
 * - Spaltenbreiten aus Kopf-/Datenzeilen (die Stammdaten darin lassen
 *   Spalte B nicht mehr aufblaehen), Kopfzeile als AutoFilter,
 *   Titel+Stammdaten+Kopfzeile eingefroren (Freeze-Pane),
 * - Druck-Setup A4 quer, fit-to-page, Kopfzeile als Drucktitel auf
 *   jeder Seite wiederholt, Druckbereich gesetzt, Fusszeile mit
 *   "Seite X von Y", ohne Gitternetzlinien.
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
        val kopfIndex = zeilen.indexOfFirst { it.firstOrNull() == "Zeilentyp" }
        val spalten = zeilen.maxOfOrNull { it.size } ?: 0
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
            eintrag("xl/workbook.xml", workbookXml(kopfIndex, spalten, zeilen.size))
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

    private fun workbookXml(kopfIndex: Int, spalten: Int, zeilenAnzahl: Int): String {
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets><sheet name=\"MauerWerk\" sheetId=\"1\" r:id=\"rId1\"/></sheets>")
        if (kopfIndex >= 0 && spalten > 0 && zeilenAnzahl > 0) {
            sb.append("<definedNames>")
            sb.append("<definedName name=\"_xlnm.Print_Titles\" localSheetId=\"0\">'MauerWerk'!\$")
                .append(kopfIndex + 1).append(":\$").append(kopfIndex + 1).append("</definedName>")
            sb.append("<definedName name=\"_xlnm.Print_Area\" localSheetId=\"0\">'MauerWerk'!\$A\$1:\$")
                .append(spaltenName(spalten - 1)).append("\$").append(zeilenAnzahl).append("</definedName>")
            sb.append("</definedNames>")
        }
        sb.append("</workbook>")
        return sb.toString()
    }

    // Zellformate (cellXfs): 0=Standard, 1=Tabellenkopf, 2=Schluessel-
    // Beschriftung, 3=Schluessel-Wert, 4=Daten links, 5=Daten rechts,
    // 6=Band links, 7=Band rechts, 8=Titel, 9=bes. Zeile links,
    // 10=bes. Zeile rechts, 11=Hinweis fett, 12=Hinweis kursiv,
    // 13=Daten links Zahlformat 0, 14=Daten rechts 0.00,
    // 15=Daten rechts 0.0, 16=Band links 0, 17=Band rechts 0.00,
    // 18=Band rechts 0.0, 19=bes. Zeile links 0,
    // 20=bes. Zeile rechts 0.00, 21=bes. Zeile rechts 0.0.
    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><numFmts count="3"><numFmt numFmtId="164" formatCode="0"/><numFmt numFmtId="165" formatCode="0.00"/><numFmt numFmtId="166" formatCode="0.0"/></numFmts><fonts count="6"><font><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font><font><b/><sz val="16"/><name val="Calibri"/><color rgb="FFFFFFFF"/></font><font><b/><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font><font><i/><sz val="11"/><name val="Calibri"/><color rgb="FF17212A"/></font></fonts><fills count="7"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FF8B5C00"/><bgColor rgb="FF8B5C00"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF0E4CF"/><bgColor rgb="FFF0E4CF"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFF7F0DF"/><bgColor rgb="FFF7F0DF"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FF543800"/><bgColor rgb="FF543800"/></patternFill></fill><fill><patternFill patternType="solid"><fgColor rgb="FFFBF7EE"/><bgColor rgb="FFFBF7EE"/></patternFill></fill></fills><borders count="3"><border><left/><right/><top/><bottom/><diagonal/></border><border><left style="thin"><color rgb="FFD6CBB8"/></left><right style="thin"><color rgb="FFD6CBB8"/></right><top style="thin"><color rgb="FFD6CBB8"/></top><bottom style="thin"><color rgb="FFD6CBB8"/></bottom><diagonal/></border><border><left style="thin"><color rgb="FFD6CBB8"/></left><right style="thin"><color rgb="FFD6CBB8"/></right><top style="thin"><color rgb="FFD6CBB8"/></top><bottom style="medium"><color rgb="FF543800"/></bottom><diagonal/></border></borders><cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs><cellXfs count="22"><xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/><xf numFmtId="0" fontId="1" fillId="2" borderId="2" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf><xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="0" fillId="4" borderId="1" xfId="0" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="0" fontId="3" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf><xf numFmtId="0" fontId="5" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf><xf numFmtId="164" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="165" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="166" fontId="0" fillId="0" borderId="1" xfId="0" applyNumberFormat="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="164" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="165" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="166" fontId="0" fillId="4" borderId="1" xfId="0" applyNumberFormat="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="164" fontId="2" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf><xf numFmtId="165" fontId="2" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf><xf numFmtId="166" fontId="2" fillId="3" borderId="1" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center"/></xf></cellXfs><cellStyles count="1"><cellStyle name="Normal" xfId="0" builtinId="0"/></cellStyles></styleSheet>"""

    private fun blattXml(zeilen: List<List<String>>): String {
        val kopfIndex = zeilen.indexOfFirst { it.firstOrNull() == "Zeilentyp" }
        val spalten = zeilen.maxOfOrNull { it.size } ?: 0
        val hinweisIndex = if (kopfIndex >= 0) {
            (kopfIndex + 1 until zeilen.size).firstOrNull { index ->
                zeilen[index].firstOrNull()?.startsWith("HINWEIS") == true
            } ?: -1
        } else {
            -1
        }
        // Tabellenende fuer den AutoFilter: vor einer etwaigen HINWEIS-Zeile.
        val tabellenEnde = if (hinweisIndex >= 0) hinweisIndex else zeilen.size
        // Spaltenbreiten: Spalte A darf die Schluessel-Beschriftungen
        // mitzaehlen, alle anderen Spalten nur Kopf- und Datenzeilen,
        // damit z. B. "Schicht-Nr." schmal bleibt.
        val breiten = List(spalten) { spalte ->
            val start = if (spalte == 0 || kopfIndex < 0) 0 else kopfIndex
            var maxLaenge = 0
            for (index in start until tabellenEnde) {
                val laenge = zeilen[index].getOrNull(spalte)?.length ?: 0
                if (laenge > maxLaenge) maxLaenge = laenge
            }
            (maxLaenge + 2).coerceIn(11, 44)
        }
        val merges = mutableListOf<String>()
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n")
        sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
        sb.append("<sheetPr><tabColor rgb=\"FF8B5C00\"/><pageSetUpPr fitToPage=\"1\"/></sheetPr>")
        if (zeilen.isNotEmpty() && spalten > 0) {
            sb.append("<dimension ref=\"A1:").append(spaltenName(spalten - 1))
                .append(zeilen.size).append("\"/>")
        }
        sb.append("<sheetViews><sheetView workbookViewId=\"0\" showGridLines=\"0\"")
        if (kopfIndex >= 0) {
            sb.append("><pane ySplit=\"").append(kopfIndex + 1)
                .append("\" topLeftCell=\"A").append(kopfIndex + 2)
                .append("\" activePane=\"bottomLeft\" state=\"frozen\"/>")
            sb.append("<selection pane=\"bottomLeft\" activeCell=\"A").append(kopfIndex + 2)
                .append("\" sqref=\"A").append(kopfIndex + 2).append("\"/></sheetView>")
        } else {
            sb.append("/>")
        }
        sb.append("</sheetViews>")
        sb.append("<cols>")
        breiten.forEachIndexed { spalte, breite ->
            sb.append("<col min=\"").append(spalte + 1).append("\" max=\"").append(spalte + 1)
                .append("\" width=\"").append(breite).append("\" customWidth=\"1\"/>")
        }
        sb.append("</cols><sheetData>\n")
        zeilen.forEachIndexed { zeilenIndex, felder ->
            val zeileNr = zeilenIndex + 1
            val istKopf = kopfIndex >= 0 && zeilenIndex == kopfIndex
            val istTitel = kopfIndex > 0 && zeilenIndex == 0
            val istSchluessel = kopfIndex > 0 && zeilenIndex in 1 until kopfIndex
            val istHinweis = hinweisIndex >= 0 && zeilenIndex >= hinweisIndex
            val istObereFuge = kopfIndex >= 0 && zeilenIndex > kopfIndex && !istHinweis &&
                felder.firstOrNull() == "Obere Fuge"
            val istBand = kopfIndex >= 0 && zeilenIndex > kopfIndex && !istHinweis &&
                !istObereFuge && (zeilenIndex - kopfIndex) % 2 == 0
            sb.append("<row r=\"").append(zeileNr).append("\"")
            if (istTitel) {
                sb.append(" ht=\"26\" customHeight=\"1\"")
            } else if (istKopf) {
                sb.append(" ht=\"30\" customHeight=\"1\"")
            } else if (istHinweis) {
                val textLaenge = felder.joinToString(" ").length
                val verfuegbar = breiten.sum().coerceAtLeast(20)
                val linien = ((textLaenge + verfuegbar - 1) / verfuegbar).coerceAtLeast(1)
                if (linien > 1) {
                    sb.append(" ht=\"").append(linien * 15).append("\" customHeight=\"1\"")
                }
            }
            sb.append(">")
            when {
                istTitel -> {
                    val titelText = if (felder.size >= 2) {
                        felder[0] + ": " + felder.drop(1).joinToString("; ")
                    } else {
                        felder.joinToString("; ")
                    }
                    zelle(sb, zellRef(0, zeileNr), 8, titelText)
                    for (spalte in 1 until spalten) {
                        leereZelle(sb, spalte, zeileNr, 8)
                    }
                    if (spalten > 1) {
                        merges.add(zellRef(0, zeileNr) + ":" + zellRef(spalten - 1, zeileNr))
                    }
                }
                istSchluessel -> {
                    zelle(sb, zellRef(0, zeileNr), 2, felder.firstOrNull() ?: "")
                    if (spalten >= 2) {
                        val wertText = if (felder.size >= 2) {
                            felder.drop(1).joinToString("; ")
                        } else {
                            ""
                        }
                        zelle(sb, zellRef(1, zeileNr), 3, wertText)
                        for (spalte in 2 until spalten) {
                            leereZelle(sb, spalte, zeileNr, 3)
                        }
                        merges.add(zellRef(1, zeileNr) + ":" + zellRef(spalten - 1, zeileNr))
                    }
                }
                istHinweis -> {
                    val stil = if (zeilenIndex == hinweisIndex) 11 else 12
                    zelle(sb, zellRef(0, zeileNr), stil, felder.joinToString(" "))
                    for (spalte in 1 until spalten) {
                        leereZelle(sb, spalte, zeileNr, stil)
                    }
                    if (spalten > 1) {
                        merges.add(zellRef(0, zeileNr) + ":" + zellRef(spalten - 1, zeileNr))
                    }
                }
                else -> {
                    felder.forEachIndexed { feldIndex, feld ->
                        val stil = when {
                            istKopf -> 1
                            kopfIndex < 0 -> if (feldIndex == 0) 2 else 3
                            istObereFuge -> if (feldIndex == 0) 9 else 10
                            istBand -> if (feldIndex >= 3) 7 else 6
                            else -> if (feldIndex >= 3) 5 else 4
                        }
                        // Spalten B (1), D (3) und E (4) der Datenzeilen als
                        // echte Zahlen; Kopfzeile und Textspalten bleiben
                        // Text (inlineStr), Anzeige via Zahlenformat.
                        val zahlStil = if (istKopf || kopfIndex < 0) -1 else when (feldIndex) {
                            1 -> if (istObereFuge) 19 else if (istBand) 16 else 13
                            3 -> if (istObereFuge) 20 else if (istBand) 17 else 14
                            4 -> if (istObereFuge) 21 else if (istBand) 18 else 15
                            else -> -1
                        }
                        if (zahlStil >= 0) {
                            zahlOderText(sb, zellRef(feldIndex, zeileNr), stil, zahlStil, feld, feldIndex, zeileNr)
                        } else {
                            zelle(sb, zellRef(feldIndex, zeileNr), stil, feld)
                        }
                    }
                }
            }
            sb.append("</row>\n")
        }
        sb.append("</sheetData>")
        if (kopfIndex >= 0 && spalten > 0 && tabellenEnde > kopfIndex) {
            sb.append("<autoFilter ref=\"A").append(kopfIndex + 1).append(":")
                .append(spaltenName(spalten - 1)).append(tabellenEnde).append("\"/>")
        }
        if (merges.isNotEmpty()) {
            sb.append("<mergeCells count=\"").append(merges.size).append("\">")
            merges.forEach { bereich ->
                sb.append("<mergeCell ref=\"").append(bereich).append("\"/>")
            }
            sb.append("</mergeCells>")
        }
        sb.append("<printOptions horizontalCentered=\"1\"/>")
        sb.append("<pageMargins left=\"0.4\" right=\"0.4\" top=\"0.5\" bottom=\"0.5\" header=\"0.3\" footer=\"0.3\"/>")
        sb.append("<pageSetup orientation=\"landscape\" paperSize=\"9\" fitToWidth=\"1\" fitToHeight=\"0\"/>")
        sb.append("<headerFooter><oddFooter><C>MauerWerk \u2013 Seite &amp;P von &amp;N</C></oddFooter></headerFooter>")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun zelle(sb: StringBuilder, referenz: String, stil: Int, text: String) {
        sb.append("<c r=\"").append(referenz)
            .append("\" s=\"").append(stil)
            .append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
            .append(xmlText(text))
            .append("</t></is></c>")
    }

    // Echte Zahlzelle fuer die Spalten B/D/E: Wert mit Dezimalpunkt in
    // <v> (deutsches Dezimalkomma aus dem CSV wird zu "."). Leer ergibt
    // eine formatierte leere Zelle (Rahmen/Fuellung bleiben), ein nicht
    // parsebarer Inhalt faellt auf die Textzelle zurueck.
    private fun zahlOderText(
        sb: StringBuilder, referenz: String, stilText: Int, stilZahl: Int,
        feld: String, spalte: Int, zeileNr: Int
    ) {
        val roh = feld.trim()
        if (roh.isEmpty()) {
            leereZelle(sb, spalte, zeileNr, stilZahl)
            return
        }
        val normalisiert = roh.replace(",", ".")
        if (normalisiert.matches(Regex("-?\\d+(\\.\\d+)?"))) {
            sb.append("<c r=\"").append(referenz)
                .append("\" s=\"").append(stilZahl)
                .append("\"><v>").append(normalisiert).append("</v></c>")
        } else {
            zelle(sb, referenz, stilText, feld)
        }
    }

    private fun leereZelle(sb: StringBuilder, spalte: Int, zeilenNr: Int, stil: Int) {
        sb.append("<c r=\"").append(zellRef(spalte, zeilenNr))
            .append("\" s=\"").append(stil).append("\"/>")
    }

    private fun zellRef(spalte: Int, zeile: Int): String = spaltenName(spalte) + zeile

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
