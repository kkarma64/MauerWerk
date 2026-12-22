package de.bauhaupt.mauerwerk

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.abs

object MauerWerkExporter {

    // Aus SOLL.pdf abgeleitete Farbkonstanten
    private val SOLL_GRUEN = Color.rgb(169, 239, 185)
    private val SOLL_HELLBLAU = Color.rgb(224, 242, 254)
    private val SOLL_BLAU_RAHMEN = Color.rgb(37, 99, 235)
    private val SOLL_BLAU_TEXT = Color.rgb(0, 0, 255)
    private val SOLL_ROT_TEXT = Color.rgb(239, 68, 68)

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val PAGE_BOTTOM_BUFFER = 80f

    private const val TABLE_LEFT = 30f
    private const val TABLE_WIDTH = 535f

    private const val FOOTER_GAP = 15f
    private const val FOOTER_LINE_HEIGHT = 10f

    private fun formatKurzName(format: SteinFormat): String = when (format) {
        SteinFormat.DF -> "DF"
        SteinFormat.NF -> "NF"
        SteinFormat.ZWEI_DF -> "2DF"
        SteinFormat.DREI_DF -> "3DF"
        SteinFormat.VIER_DF -> "4DF"
        SteinFormat.FUENF_DF -> "5DF"
    }

    private fun steinDimensionen(format: SteinFormat): String = ExportGrundlagen.steinDimensionen(format)

    private fun formatEingabeText(text: String): String {
        return text
            .replace("Oeffnungsmass", "Öffnungsmaß")
            .replace("Bruestungsmass", "Brüstungsmaß")
            .replace("Wandstaerke", "Wandstärke")
            .replace("Hoehenart", "Höhenart")
            .replace("Rohfussboden", "Rohfußboden")
            .replace("Schichthöhe", "Schichthöhe")
            .replace("Schichtenmass", "Schichtenmaß")
            .replace("Lagerfuge", "Lagerfuge")
    }

    private fun dezimalKomma(
        wert: Double,
        nachkommastellen: Int = 2
    ): String {
        val formatStr = "%.${nachkommastellen}f"
        return String.format(Locale.GERMANY, formatStr, wert)
            .replace('.', ',')
    }

    private fun wandstaerkeText(mm: Int): String {
        val cm = mm / 10.0
        return if (cm % 1.0 == 0.0) {
            "${cm.toInt()} cm"
        } else {
            "${dezimalKomma(cm, 1)} cm"
        }
    }

    fun generiereCsv(
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis
    ): String {
        // UTF-8-BOM: Excel erkennt beim direkten Öffnen die Unicode-Kodierung.
        val sb = StringBuilder("\uFEFF")

        // Titel entfernt
        sb.append(
            "Format;${formatKurzName(eingabe.format)} " +
                    "(${steinDimensionen(eingabe.format)})\n"
        )
        sb.append(
            formatEingabeText(
                "Wandstärke;${wandstaerkeText(eingabe.wandstaerkeMm)}\n"
            )
        )
        sb.append(
            formatEingabeText(
                "Mauerwerksart;${if (eingabe.mauerwerksart == Mauerwerksart.SICHTMAUERWERK) "Sichtmauerwerk" else "Hintermauerwerk"} " +
                        "(± ${ExportGrundlagen.toleranzText(eingabe)} mm)\n"
            )
        )
        sb.append(
            formatEingabeText(
                "Hoehenart;" +
                        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                            "Öffnungsmaß\n"
                        } else {
                            "Brüstungsmaß\n"
                        }
            )
        )
        sb.append(
            formatEingabeText(
                "Zielhöhe;${dezimalKomma(eingabe.zielhoeheMm / 10.0, 1)} cm\n"
            )
        )
        sb.append(
            formatEingabeText(
                "Lagerfuge;${dezimalKomma(ergebnis.lagerfugeMm / 10.0, 2)} cm\n"
            )
        )
        sb.append(
            formatEingabeText(
                "Schichtenmass;${dezimalKomma(ergebnis.schichthoeheMm / 10.0, 2)} cm\n\n"
            )
        )

        // Die obere Fuge erhält eine eigene Spalte und einen eigenen Zeilentyp.
        sb.append(
            "Zeilentyp;Schicht-Nr.;Schnittstatus;Schichthöhe [cm];" +
                    "Kumulativhöhe [cm];Obere Fuge [cm]\n"
        )

        var laufendeHoehe = 0.0
        val schichtenKumuliert = ergebnis.schichten.map { schicht ->
            val hoehe = schicht.steinhoeheMm + schicht.fugendickeMm
            laufendeHoehe += hoehe
            Triple(schicht, hoehe, laufendeHoehe)
        }

        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            val zielhoehe = dezimalKomma(eingabe.zielhoeheMm / 10.0, 1)
            val obereFuge = dezimalKomma(eingabe.obereFugeMm / 10.0, 2)

            // Keine Schichtnummer, kein Schnittstatus, keine Schichthöhe.
            sb.append("Obere Fuge;;;;$zielhoehe;$obereFuge\n")
        }

        schichtenKumuliert.reversed().forEach {
                (schicht, schichtHoehe, kumHoehe) ->
            val status = if (schicht.geschnitten) "geschnitten" else "voll"
            val gesH = dezimalKomma(schichtHoehe / 10.0, 2)
            val kumH = dezimalKomma(kumHoehe / 10.0, 1)

            sb.append("Schicht;${schicht.nummer};$status;$gesH;$kumH;\n")
        }

        if (abs(ergebnis.lagerfugeMm - ergebnis.normfugeMm) > 0.05) {
            sb.append(
                formatEingabeText(
                    "\nHINWEIS: Fugenanpassung durchgeführt\n"
                )
            )
            sb.append(formatEingabeText(hinweisText(eingabe, ergebnis)))
            sb.append('\n')
        }

        return sb.toString()
    }

    // API-Kompatibilität: der UI-Kontext beeinflusst die deutsche Exportsprache nicht.
    fun generiereSvgSkizze(eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis,
        @Suppress("UNUSED_PARAMETER") context: Context? = null): String =
        SvgExport.generiere(eingabe, ergebnis)

    fun generierePng(context: Context, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): File {
        val bytes = PngExport.generiere(eingabe, ergebnis)
        val datei = ExportDateien.neueDatei(context, "MauerWerk_Skizze.png")
        try {
            datei.writeBytes(bytes)
            return datei
        } catch (e: Exception) {
            datei.delete()
            throw e
        }
    }

    fun generiereXlsx(context: Context, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): File {
        val bytes = XlsxExport.generiere(eingabe, ergebnis)
        val datei = ExportDateien.neueDatei(context, "MauerWerk_Daten.xlsx")
        try {
            datei.writeBytes(bytes)
            return datei
        } catch (e: Exception) {
            datei.delete()
            throw e
        }
    }

    private fun drawHeaderBlock(
        canvas: Canvas,
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis,
        projektName: String?
    ) {
        val paint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val rightPaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textAlign = Paint.Align.RIGHT
        }
        val boldPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val centerBoldPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        // titlePaint entfernt
        val italicPaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textSkewX = -0.25f
            textAlign = Paint.Align.LEFT
        }
        val rightItalicPaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textSkewX = -0.25f
            textAlign = Paint.Align.RIGHT
        }
        val centerItalicPaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textSkewX = -0.25f
            textAlign = Paint.Align.CENTER
        }
        val rightBluePaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLUE
            textAlign = Paint.Align.RIGHT
        }
        val rightBlueBoldPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLUE
            textAlign = Paint.Align.RIGHT
        }

        val dateStr = java.text.SimpleDateFormat(
            "dd.MM.yyyy, HH:mm 'Uhr'",
            Locale.GERMANY
        ).format(java.util.Date())

        val metaX1 = 230f
        val metaX2 = 240f

        if (!projektName.isNullOrBlank()) {
            canvas.drawText("Projekt:", metaX1, 32f, rightPaint)
            val name = projektName.replace(Regex("[\\r\\n]+"), " ")
            val maxWidth = PAGE_WIDTH - metaX2 - 25f
            val count = boldPaint.breakText(name, true, maxWidth, null)
            canvas.drawText(if (count < name.length && count > 1) name.take(count - 1) + "…" else name.take(count), metaX2, 32f, boldPaint)
        }
        canvas.drawText("Erstellt am:", metaX1, 50f, rightPaint)
        canvas.drawText(dateStr, metaX2, 50f, boldPaint)

        val labelLeftX = 230f
        val valueLeftX = 240f
        val extraX = 266f
        val valueLeftRightEdgeX = 296f

        val formatStr = formatKurzName(eingabe.format)
        val dimStr = steinDimensionen(eingabe.format)
        val mauerartStr =
            if (eingabe.mauerwerksart == Mauerwerksart.SICHTMAUERWERK) {
                "Sichtmauerwerk (± ${ExportGrundlagen.toleranzText(eingabe)} mm)"
            } else {
                "Hintermauerwerk (± ${ExportGrundlagen.toleranzText(eingabe)} mm)"
            }

        canvas.drawText("Steinformat:", labelLeftX, 105f, rightPaint)
        canvas.drawText(formatStr, valueLeftX, 105f, boldPaint)
        canvas.drawText("($dimStr)", extraX, 105f, italicPaint)

        canvas.drawText("Mauerwerksart:", labelLeftX, 122f, rightPaint)
        canvas.drawText(mauerartStr, valueLeftX, 122f, paint)

        val hoehenartStr =
            if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
                "Öffnungsmaß"
            } else {
                "Brüstungsmaß"
            }
        val zielhoeheStr =
            dezimalKomma(eingabe.zielhoeheMm / 10.0, 1) + " cm"
        val obereFugeStr =
            dezimalKomma(eingabe.obereFugeMm / 10.0, 1) + " cm"

        canvas.drawText("Höhenart:", labelLeftX, 155f, rightPaint)
        canvas.drawText(
            hoehenartStr,
            valueLeftX,
            155f,
            Paint().apply {
                textSize = 9.5f
                isFakeBoldText = true
                color = Color.RED
                textAlign = Paint.Align.LEFT
            }
        )

        canvas.drawText("Zielhöhe:", labelLeftX, 172f, rightPaint)
        canvas.drawText(
            zielhoeheStr,
            valueLeftRightEdgeX,
            172f,
            rightBlueBoldPaint
        )

        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            canvas.drawText("Obere Fuge:", labelLeftX, 189f, rightBluePaint)
            canvas.drawText(
                obereFugeStr,
                valueLeftRightEdgeX,
                189f,
                rightBlueBoldPaint
            )
        }

        val rightLabelX = 495f
        val rightValueCenterX = 536f
        val normfugeStr =
            dezimalKomma(ergebnis.normfugeMm / 10.0, 2) + " cm"
        val wandstaerkeStr = wandstaerkeText(eingabe.wandstaerkeMm)

        canvas.drawText("Wandstärke:", rightLabelX, 105f, rightPaint)
        canvas.drawText(
            wandstaerkeStr,
            rightValueCenterX,
            105f,
            centerBoldPaint
        )

        canvas.drawText("Normfuge:", rightLabelX, 122f, rightItalicPaint)
        canvas.drawText(
            normfugeStr,
            rightValueCenterX,
            122f,
            centerItalicPaint
        )
    }

    private fun drawKennwerteBox(
        canvas: Canvas,
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis
    ) {
        val rightPaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textAlign = Paint.Align.RIGHT
        }
        val rightBoldPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.RIGHT
        }

        val daten = steinDaten(eingabe.format)
        val boxX = 420f
        val boxY = 142f
        val boxW = 145f
        val boxH = 64f

        val boxBorderPaint = Paint().apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val greenBoxBg = Paint().apply {
            color = SOLL_GRUEN
            style = Paint.Style.FILL
        }

        canvas.drawRect(
            boxX,
            boxY,
            boxX + boxW,
            boxY + boxH,
            Paint().apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
        )
        canvas.drawRect(
            boxX,
            boxY + 38f,
            boxX + boxW,
            boxY + boxH,
            greenBoxBg
        )
        canvas.drawRect(
            boxX,
            boxY,
            boxX + boxW,
            boxY + boxH,
            boxBorderPaint
        )
        canvas.drawLine(
            boxX,
            boxY + 38f,
            boxX + boxW,
            boxY + 38f,
            boxBorderPaint
        )

        val schichthoeheStr =
            dezimalKomma(daten.steinhoeheMm / 10.0, 2) + " cm"
        val lagerfugeStr =
            dezimalKomma(ergebnis.lagerfugeMm / 10.0, 2) + " cm"
        val schichtenmassStr =
            dezimalKomma(ergebnis.schichthoeheMm / 10.0, 2) + " cm"

        val labelRightX = 495f
        val valueRightX = 558f

        canvas.drawText("Höhe:", labelRightX, boxY + 15f, rightPaint)
        canvas.drawText(schichthoeheStr, valueRightX, boxY + 15f, rightBoldPaint)

        canvas.drawText("Lagerfuge:", labelRightX, boxY + 28f, rightPaint)
        canvas.drawText(lagerfugeStr, valueRightX, boxY + 28f, rightBoldPaint)

        canvas.drawText("Schichtenmaß:", labelRightX, boxY + 52f, rightBoldPaint)
        canvas.drawText(schichtenmassStr, valueRightX, boxY + 52f, rightBoldPaint)
    }

    /**
     * Zeichnet alle Tabellenzeilen, bei Bedarf auf mehreren Seiten.
     *
     * Rückgabe: geometrische Unterkante der letzten Zeile auf der aktuellen
     * Seite. Bei einer Tabelle ohne Zeilen ist es die Unterkante des Kopfes.
     */
    private fun drawTableBlock(
        initialCanvas: Canvas,
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis,
        nextPage: () -> Canvas,
        onContinuation: (Canvas) -> Unit
    ): Float {
        var canvas = initialCanvas

        val boldPaint = Paint().apply {
            textSize = 10f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val subtitlePaint = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }
        val headerFontPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        val headerItalicPaint = Paint().apply {
            textSize = 8f
            color = Color.BLACK
            textSkewX = -0.25f
            textAlign = Paint.Align.CENTER
        }

        val yStart = 212f
        canvas.drawText(
            "Detaillierte Schichtverteilung (Schichttabelle)",
            30f,
            yStart,
            boldPaint.apply { textSize = 12f }
        )
        canvas.drawText(
            "Vollständige Aufstellung aller Schichten inklusive " +
                    "Fugenmaßen, Kumulativhöhen und Passschichten",
            30f,
            yStart + 14f,
            subtitlePaint
        )

        val tableWidth = TABLE_WIDTH
        val tableLeft = TABLE_LEFT

        val gridPaint = Paint().apply {
            color = SOLL_BLAU_RAHMEN
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val zebraBlue = Paint().apply {
            color = SOLL_HELLBLAU
            style = Paint.Style.FILL
        }
        val tableHeaderFill = Paint().apply {
            color = SOLL_GRUEN
            style = Paint.Style.FILL
        }
        val tableHeaderStroke = Paint().apply {
            color = SOLL_BLAU_RAHMEN
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }

        val colX = floatArrayOf(88f, 156f, 255f, 324f, 381f, 464f)

        fun drawTableHeader(headerY: Float) {
            canvas.drawRect(
                tableLeft,
                headerY - 12f,
                tableLeft + tableWidth,
                headerY + 12f,
                tableHeaderFill
            )
            canvas.drawRect(
                tableLeft,
                headerY - 12f,
                tableLeft + tableWidth,
                headerY + 12f,
                tableHeaderStroke
            )

            canvas.drawText("Schicht-Nr.", colX[0], headerY + 3f, headerFontPaint)
            canvas.drawText("Schichtenmaß", colX[1], headerY - 3f, headerFontPaint)
            canvas.drawText("[cm]", colX[1], headerY + 9f, headerItalicPaint)

            canvas.drawText("Stein", colX[2], headerY - 3f, headerFontPaint)
            canvas.drawText("[cm]", colX[2], headerY + 9f, headerItalicPaint)

            canvas.drawText("Fuge", colX[3], headerY - 3f, headerFontPaint)
            canvas.drawText("[cm]", colX[3], headerY + 9f, headerItalicPaint)

            canvas.drawText("Schichthöhe", colX[4], headerY - 3f, headerFontPaint)
            canvas.drawText("[cm]", colX[4], headerY + 9f, headerItalicPaint)

            canvas.drawText("Schnittstatus", colX[5], headerY + 3f, headerFontPaint)
        }

        var headerY = 243f
        drawTableHeader(headerY)

        var y = headerY + 24f
        var tableEndY = headerY + 12f
        val rowHeight = 18f

        val rowPaintCenter = Paint().apply {
            textSize = 9.5f
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        val rowBoldCenter = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
        }
        val redCenter = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = SOLL_ROT_TEXT
            textAlign = Paint.Align.CENTER
        }
        val blueCenter = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = true
            color = SOLL_BLAU_TEXT
            textAlign = Paint.Align.CENTER
        }

        fun ensureRowFits() {
            val rowBottom = y + 6f + gridPaint.strokeWidth / 2f
            if (rowBottom > PAGE_HEIGHT.toFloat() - PAGE_BOTTOM_BUFFER) {
                canvas = nextPage()
                onContinuation(canvas)

                headerY = 70f
                drawTableHeader(headerY)
                y = headerY + 24f
                tableEndY = headerY + 12f
            }
        }

        var laufendeHoehe = 0.0
        val schichtenKumuliert = ergebnis.schichten.map { schicht ->
            val hoehe = schicht.steinhoeheMm + schicht.fugendickeMm
            laufendeHoehe += hoehe
            Triple(schicht, hoehe, laufendeHoehe)
        }.reversed()

        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            ensureRowFits()

            canvas.drawRect(
                tableLeft,
                y - 12f,
                tableLeft + tableWidth,
                y + 6f,
                zebraBlue
            )
            canvas.drawRect(
                tableLeft,
                y - 12f,
                tableLeft + tableWidth,
                y + 6f,
                gridPaint
            )

            val zielStr = dezimalKomma(eingabe.zielhoeheMm / 10.0, 1)
            val fugeStr = dezimalKomma(eingabe.obereFugeMm / 10.0, 2)

            canvas.drawText(zielStr, colX[1], y, blueCenter)
            canvas.drawText("obere Fuge", colX[4], y, blueCenter)
            canvas.drawText(fugeStr, colX[3], y, blueCenter)

            tableEndY = y + 6f
            y += rowHeight
        }

        var index = 0

        schichtenKumuliert.forEach {
                (schicht, schichtHoehe, kumHoehe) ->
            ensureRowFits()

            if (index % 2 == 1) {
                canvas.drawRect(
                    tableLeft,
                    y - 12f,
                    tableLeft + tableWidth,
                    y + 6f,
                    zebraBlue
                )
            }
            canvas.drawRect(
                tableLeft,
                y - 12f,
                tableLeft + tableWidth,
                y + 6f,
                gridPaint
            )

            val rPaint = if (schicht.geschnitten) redCenter else rowBoldCenter
            val vPaint = if (schicht.geschnitten) redCenter else rowPaintCenter
            val status = if (schicht.geschnitten) "geschnitten" else "voll"
            val gesH = schichtHoehe / 10.0
            val kumH = kumHoehe / 10.0

            canvas.drawText("${schicht.nummer}", colX[0], y, rPaint)
            canvas.drawText(dezimalKomma(kumH, 1), colX[1], y, rPaint)
            canvas.drawText(
                dezimalKomma(schicht.steinhoeheMm / 10.0, 1),
                colX[2],
                y,
                vPaint
            )
            canvas.drawText(
                dezimalKomma(schicht.fugendickeMm / 10.0, 2),
                colX[3],
                y,
                vPaint
            )
            canvas.drawText(dezimalKomma(gesH, 2), colX[4], y, vPaint)
            canvas.drawText(status, colX[5], y, vPaint)

            tableEndY = y + 6f
            y += rowHeight
            index++
        }

        return tableEndY
    }

    /**
     * Bricht Text anhand von Paint.measureText um.
     *
     * Einzelne Wörter, die breiter als maxWidth sind, werden an
     * Unicode-Codepoint-Grenzen geteilt.
     */
    private fun wrapText(
        text: String,
        paint: Paint,
        maxWidth: Float
    ): List<String> {
        require(maxWidth > 0f)

        val result = mutableListOf<String>()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return result

        var line = ""

        for (word in trimmed.split(Regex("\\s+"))) {
            val candidate = if (line.isEmpty()) word else "$line $word"

            if (paint.measureText(candidate) <= maxWidth) {
                line = candidate
                continue
            }

            if (line.isNotEmpty()) {
                result.add(line)
                line = ""
            }

            if (paint.measureText(word) <= maxWidth) {
                line = word
                continue
            }

            var part = ""
            var offset = 0

            while (offset < word.length) {
                val codePoint = word.codePointAt(offset)
                val nextOffset = offset + Character.charCount(codePoint)
                val character = word.substring(offset, nextOffset)
                val nextPart = part + character

                if (part.isNotEmpty() && paint.measureText(nextPart) > maxWidth) {
                    result.add(part)
                    part = character
                } else {
                    part = nextPart
                }

                offset = nextOffset
            }

            line = part
        }

        if (line.isNotEmpty()) {
            result.add(line)
        }

        return result
    }

    /**
     * startY bezeichnet die Grundlinie der ersten Zeile.
     */
    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        x: Float,
        startY: Float,
        maxWidth: Float,
        lineHeight: Float,
        paint: Paint
    ) {
        val lines = wrapText(text, paint, maxWidth)

        lines.forEachIndexed { index, line ->
            canvas.drawText(
                line,
                x,
                startY + index * lineHeight,
                paint
            )
        }
    }

    private fun hinweisText(
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis
    ): String {
        val diffMm = ergebnis.lagerfugeMm - ergebnis.normfugeMm

        val vorzeichen = if (diffMm > 0) {
            "+${dezimalKomma(diffMm, 1)}"
        } else {
            dezimalKomma(diffMm, 1)
        }

        val normfugeCmStr =
            dezimalKomma(ergebnis.normfugeMm / 10.0, 2) + " cm"
        val lagerfugeCmStr =
            dezimalKomma(ergebnis.lagerfugeMm / 10.0, 2) + " cm"

        val artText = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            "lichte Öffnungshöhe"
        } else {
            "Zielhöhe"
        }

        return "Die Berechnungslogik wählte eine geringfügige " +
                "Fugenanpassung um $vorzeichen mm gegenüber der Normfuge " +
                "($lagerfugeCmStr statt $normfugeCmStr), um die $artText " +
                "maßhaltig zu erreichen."
    }

    private fun footerTextPaint(): Paint = Paint().apply {
        textSize = 8.5f
        color = Color.BLACK
        textAlign = Paint.Align.LEFT
    }

    /**
     * startY ist die Tabellenunterkante bzw. die Bezugskante auf einer
     * neuen Seite. startY + FOOTER_GAP ist die Grundlinie der Überschrift.
     */
    private fun drawFooterBlock(
        canvas: Canvas,
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis,
        startY: Float
    ) {
        val paint = footerTextPaint()
        val normalHeadPaint = Paint().apply {
            textSize = 9.5f
            isFakeBoldText = false
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
        }

        if (abs(ergebnis.lagerfugeMm - ergebnis.normfugeMm) > 0.05) {
            val y = startY + FOOTER_GAP

            canvas.drawText(
                "HINWEIS: Fugenanpassung durchgeführt",
                TABLE_LEFT,
                y,
                normalHeadPaint
            )

            drawWrappedText(
                canvas = canvas,
                text = hinweisText(eingabe, ergebnis),
                x = TABLE_LEFT,
                startY = y + 13f,
                maxWidth = TABLE_WIDTH,
                lineHeight = FOOTER_LINE_HEIGHT,
                paint = paint
            )
        }
    }

    fun generierePdf(
        context: Context,
        eingabe: BerechnungsEingabe,
        ergebnis: BerechnungsErgebnis,
        zieldatei: File = ExportDateien.neueDatei(context, "MauerWerk_Report.pdf"),
        projektName: String? = null
    ): File {
        val pdfDocument = PdfDocument()

        try {
            var pageNumber = 1

            // Das Flag gilt ausschließlich für die jeweils aktuelle Seite.
            var continuationDrawnOnCurrentPage = false

            fun startPage(): PdfDocument.Page {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH,
                    PAGE_HEIGHT,
                    pageNumber++
                ).create()

                continuationDrawnOnCurrentPage = false
                return pdfDocument.startPage(pageInfo)
            }

            var page = startPage()

            fun nextPage(): Canvas {
                pdfDocument.finishPage(page)
                page = startPage()
                return page.canvas
            }

            fun drawContinuation(canvas: Canvas) {
                if (!continuationDrawnOnCurrentPage) {
                    val continuationPaint = Paint().apply {
                        textSize = 12f
                        isFakeBoldText = true
                        color = Color.BLACK
                        textAlign = Paint.Align.LEFT
                    }

                    canvas.drawText(
                        "Fortsetzung",
                        30f,
                        35f,
                        continuationPaint
                    )
                    continuationDrawnOnCurrentPage = true
                }
            }

            drawHeaderBlock(page.canvas, eingabe, ergebnis, projektName)
            drawKennwerteBox(page.canvas, eingabe, ergebnis)

            val tableEndY = drawTableBlock(
                page.canvas,
                eingabe,
                ergebnis,
                ::nextPage,
                ::drawContinuation
            )

            val hasFooter =
                abs(ergebnis.lagerfugeMm - ergebnis.normfugeMm) > 0.05

            if (hasFooter) {
                val paint = footerTextPaint()
                val lineCount = wrapText(
                    hinweisText(eingabe, ergebnis),
                    paint,
                    TABLE_WIDTH
                ).size

                // Unterkante der letzten Textzeile einschließlich Descent.
                val footerBottom =
                    tableEndY +
                            FOOTER_GAP +
                            13f +
                            (lineCount - 1).coerceAtLeast(0) * FOOTER_LINE_HEIGHT +
                            paint.fontMetrics.descent

                if (footerBottom > PAGE_HEIGHT.toFloat() - PAGE_BOTTOM_BUFFER) {
                    val canvas = nextPage()
                    drawContinuation(canvas)
                    drawFooterBlock(canvas, eingabe, ergebnis, 60f)
                } else {
                    drawFooterBlock(
                        page.canvas,
                        eingabe,
                        ergebnis,
                        tableEndY
                    )
                }
            }

            pdfDocument.finishPage(page)

            FileOutputStream(zieldatei).use { output ->
                pdfDocument.writeTo(output)
            }
            return zieldatei
        } catch (e: Exception) {
            zieldatei.delete()
            throw e
        } finally {
            pdfDocument.close()
        }
    }
}
