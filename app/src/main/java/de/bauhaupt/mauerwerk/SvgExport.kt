package de.bauhaupt.mauerwerk

import java.util.Locale

/** Statische, deutschsprachige Darstellung analog zur Ergebnis-Skizze:
 * halbsteiniger Verband, Masslinie mit Masshilfslinien links (OK
 * Rohfussboden bis OK jeder Schicht, Masszahl nur Wert + cm) und
 * Schichtnummern rechts. Die festen Zeilenhoehen entsprechen dem Screen;
 * die Zeichnung ist daher schematisch und nicht massstaeblich.
 * Die ViewBox waechst mit der Schichtzahl.
 */
object SvgExport {
    fun generiere(eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): String {
        require(ergebnis.schichten.isNotEmpty())
        var kumuliert = 0.0
        val zeilen = ergebnis.schichten.map { schicht ->
            kumuliert += schicht.steinhoeheMm + schicht.fugendickeMm
            schicht to kumuliert
        }.asReversed()
        val obereFuge = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) ergebnis.obereFugeMm else 0
        val gesamthoehe = kumuliert + obereFuge
        require(gesamthoehe.isFinite() && gesamthoehe > 0)

        val width = 720
        val cardX = 24
        val dimX = 112
        val dimLabelX = dimX - 10
        val wallX = 174
        val wallW = 378
        val brickW = wallW / 3
        val labelX = wallX + wallW + 12
        val cardY = 84
        val jointHeight = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) 24 else 0
        val steinHeight = 38
        val lagerHeight = 6
        val wallY = cardY + 16
        val topY = wallY + jointHeight
        val groundY = topY + zeilen.size * (steinHeight + lagerHeight)
        val cardHeight = groundY - cardY + 28 + 16
        val legendY = cardY + cardHeight + 24
        val height = legendY + 70
        fun cm(mm: Double, stellen: Int = 1) = String.format(Locale.GERMANY, "%.${stellen}f cm", mm / 10.0)
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" width=\"$width\" height=\"$height\" role=\"img\" aria-labelledby=\"titel beschreibung\">\n")
        sb.append("<title id=\"titel\">Wand-Skizze – Wand-Querschnitt</title>\n")
        sb.append("<desc id=\"beschreibung\">Schematische Darstellung der Schichten und Fugen mit Masslinie links; nicht maßstäblich.</desc>\n")
        sb.append("<rect width=\"$width\" height=\"$height\" fill=\"#ffffff\"/>\n")
        sb.append("<g font-family=\"sans-serif\" fill=\"#17212a\">\n")
        sb.append("<text x=\"32\" y=\"32\" font-size=\"18\" font-weight=\"bold\" fill=\"#8b5c00\">Wand-Querschnitt</text>\n")
        sb.append("<text x=\"32\" y=\"54\" font-size=\"12\">Gesamthöhe: ${cm(gesamthoehe)}</text>\n")
        sb.append("<rect x=\"$cardX\" y=\"$cardY\" width=\"672\" height=\"$cardHeight\" rx=\"12\" fill=\"#f4f6f8\"/>\n")

        // Masslinie links: von OK Rohfussboden bis zur obersten Kante
        sb.append("<line x1=\"$dimX\" y1=\"$wallY\" x2=\"$dimX\" y2=\"$groundY\" stroke=\"#444f58\" stroke-width=\"1.5\"/>\n")
        fun massZuLinie(y: Int, wertMm: Double, segmentHoehe: Int) {
            sb.append("<line x1=\"${dimX - 6}\" y1=\"$y\" x2=\"${dimX + 6}\" y2=\"$y\" stroke=\"#444f58\" stroke-width=\"1.5\"/>\n")
            sb.append("<line x1=\"${dimX + 8}\" y1=\"$y\" x2=\"${wallX - 6}\" y2=\"$y\" stroke=\"#8a9199\" stroke-width=\"1\" stroke-dasharray=\"5 4\"/>\n")
            sb.append("<text x=\"$dimLabelX\" y=\"${y + segmentHoehe / 2 + 4}\" font-size=\"11\" text-anchor=\"end\" fill=\"#444f58\">${cm(wertMm)}</text>\n")
        }

        var y = wallY
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            massZuLinie(wallY, gesamthoehe, jointHeight)
            sb.append("<rect data-typ=\"obere-fuge\" x=\"$wallX\" y=\"$y\" width=\"$wallW\" height=\"24\" fill=\"#376748\" stroke=\"#444f58\"/>\n")
            sb.append("<text x=\"${wallX + 8}\" y=\"${y + 16}\" font-size=\"11\" font-weight=\"bold\" fill=\"#ffffff\">Obere Fuge</text>\n")
            sb.append("<text x=\"${wallX + wallW - 8}\" y=\"${y + 16}\" font-size=\"11\" font-weight=\"bold\" fill=\"#ffffff\" text-anchor=\"end\">${cm(obereFuge.toDouble(), 2)}</text>\n")
            y += jointHeight
        }
        zeilen.forEach { (schicht, kumHoehe) ->
            massZuLinie(y, kumHoehe, steinHeight + lagerHeight)
            val color = if (schicht.geschnitten) "#ffc66d" else "#c6cdd3"
            val nummer = String.format(Locale.ROOT, "%02d", schicht.nummer)
            sb.append("<rect data-typ=\"stein\" data-schicht=\"${schicht.nummer}\" x=\"$wallX\" y=\"$y\" width=\"$wallW\" height=\"$steinHeight\" fill=\"$color\" stroke=\"#444f58\"/>\n")
            // Halbsteiniger Verband: Stossfugen je nach Schicht versetzt
            val grenzen = if (schicht.nummer % 2 == 0) listOf(0.5, 1.5, 2.5) else listOf(1.0, 2.0)
            grenzen.forEach { anteil ->
                val gx = (wallX + brickW * anteil).toInt()
                sb.append("<line x1=\"$gx\" y1=\"$y\" x2=\"$gx\" y2=\"${y + steinHeight}\" stroke=\"#444f58\" stroke-width=\"1.5\"/>\n")
            }
            sb.append("<text x=\"$labelX\" y=\"${y + 20}\" font-size=\"12\" font-weight=\"500\">${schicht.nummer}. Schicht</text>\n")
            if (schicht.geschnitten) {
                sb.append("<text x=\"$labelX\" y=\"${y + 34}\" font-size=\"10\" fill=\"#8b5c00\">(Geschnitten)</text>\n")
            }
            y += steinHeight
            sb.append("<rect data-typ=\"lagerfuge\" data-schicht=\"${schicht.nummer}\" x=\"$wallX\" y=\"$y\" width=\"$wallW\" height=\"$lagerHeight\" fill=\"#8b5c00\" stroke=\"#444f58\" stroke-width=\"0.5\"/>\n")
            y += lagerHeight
        }
        massZuLinie(groundY, 0.0, 28)
        sb.append("<rect data-typ=\"rohfussboden\" x=\"${wallX - 24}\" y=\"$groundY\" width=\"${wallW + 48}\" height=\"28\" fill=\"#17212a\"/>\n")
        sb.append("<text x=\"${wallX + wallW / 2}\" y=\"${groundY + 18}\" font-size=\"10\" font-weight=\"bold\" fill=\"#ffffff\" text-anchor=\"middle\">OK Rohfußboden (0,0 cm)</text>\n")
        fun legende(x: Int, ly: Int, color: String, text: String) {
            sb.append("<rect x=\"$x\" y=\"${ly - 10}\" width=\"12\" height=\"12\" rx=\"2\" fill=\"$color\"/>\n")
            sb.append("<text x=\"${x + 18}\" y=\"$ly\" font-size=\"11\">$text</text>\n")
        }
        legende(40, legendY, "#c6cdd3", "Voller Stein")
        legende(372, legendY, "#ffc66d", "Geschnittener Stein")
        legende(40, legendY + 24, "#8b5c00", "Lagerfuge")
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) legende(372, legendY + 24, "#376748", "Obere Fuge")
        sb.append("</g>\n</svg>")
        return sb.toString()
    }
}
