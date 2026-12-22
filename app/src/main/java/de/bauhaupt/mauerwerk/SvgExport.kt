package de.bauhaupt.mauerwerk

import java.util.Locale

/** Statische, deutschsprachige Darstellung analog zur Ergebnis-Skizze.
 * Die festen Zeilenhöhen entsprechen dem Screen; die Zeichnung ist daher
 * schematisch und nicht maßstäblich. Die ViewBox wächst mit der Schichtzahl.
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

        val width = 600
        val cardY = 84
        val jointHeight = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) 24 else 0
        val steinHeight = 38
        val lagerHeight = 6
        val wallY = cardY + 16
        val groundY = wallY + jointHeight + zeilen.size * (steinHeight + lagerHeight)
        val cardHeight = groundY - cardY + 28 + 16
        val legendY = cardY + cardHeight + 24
        val height = legendY + 70
        fun cm(mm: Double, stellen: Int = 1) = String.format(Locale.GERMANY, "%.${stellen}f cm", mm / 10.0)
        val sb = StringBuilder()
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 $width $height\" width=\"$width\" height=\"$height\" role=\"img\" aria-labelledby=\"titel beschreibung\">\n")
        sb.append("<title id=\"titel\">Wand-Skizze – Wand-Querschnitt</title>\n")
        sb.append("<desc id=\"beschreibung\">Schematische Darstellung der Schichten und Fugen; nicht maßstäblich.</desc>\n")
        sb.append("<rect width=\"$width\" height=\"$height\" fill=\"#ffffff\"/>\n")
        sb.append("<g font-family=\"sans-serif\" fill=\"#17212a\">\n")
        sb.append("<text x=\"32\" y=\"32\" font-size=\"18\" font-weight=\"bold\" fill=\"#8b5c00\">Wand-Querschnitt</text>\n")
        sb.append("<text x=\"32\" y=\"54\" font-size=\"12\">Gesamthöhe: ${cm(gesamthoehe)}</text>\n")
        sb.append("<rect x=\"24\" y=\"$cardY\" width=\"552\" height=\"$cardHeight\" rx=\"12\" fill=\"#f4f6f8\"/>\n")

        var y = wallY
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) {
            sb.append("<rect data-typ=\"obere-fuge\" x=\"80\" y=\"$y\" width=\"440\" height=\"24\" fill=\"#376748\" stroke=\"#444f58\"/>\n")
            sb.append("<text x=\"88\" y=\"${y + 16}\" font-size=\"11\" font-weight=\"bold\" fill=\"#ffffff\">Obere Fuge</text>\n")
            sb.append("<text x=\"512\" y=\"${y + 16}\" font-size=\"11\" font-weight=\"bold\" fill=\"#ffffff\" text-anchor=\"end\">${cm(obereFuge.toDouble(), 2)}</text>\n")
            y += jointHeight
        }
        zeilen.forEach { (schicht, kumHoehe) ->
            val color = if (schicht.geschnitten) "#ffc66d" else "#c6cdd3"
            val nummer = String.format(Locale.ROOT, "%02d", schicht.nummer)
            val schnittText = if (schicht.geschnitten) " (Geschnitten)" else ""
            sb.append("<rect data-typ=\"stein\" data-schicht=\"${schicht.nummer}\" x=\"80\" y=\"$y\" width=\"440\" height=\"$steinHeight\" fill=\"$color\" stroke=\"#444f58\"/>\n")
            sb.append("<text x=\"88\" y=\"${y + 24}\" font-size=\"12\" font-weight=\"500\">Schicht $nummer$schnittText</text>\n")
            sb.append("<text x=\"512\" y=\"${y + 24}\" font-size=\"12\" font-weight=\"bold\" text-anchor=\"end\">Maß: ${cm(kumHoehe)}</text>\n")
            y += steinHeight
            sb.append("<rect data-typ=\"lagerfuge\" data-schicht=\"${schicht.nummer}\" x=\"80\" y=\"$y\" width=\"440\" height=\"$lagerHeight\" fill=\"#8b5c00\" stroke=\"#444f58\" stroke-width=\"0.5\"/>\n")
            y += lagerHeight
        }
        sb.append("<rect data-typ=\"rohfussboden\" x=\"54\" y=\"$groundY\" width=\"492\" height=\"28\" fill=\"#17212a\"/>\n")
        sb.append("<text x=\"300\" y=\"${groundY + 14}\" font-size=\"10\" font-weight=\"bold\" fill=\"#ffffff\" text-anchor=\"middle\">OK Rohfußboden (0,0 cm)</text>\n")
        fun legende(x: Int, ly: Int, color: String, text: String) {
            sb.append("<rect x=\"$x\" y=\"${ly - 10}\" width=\"12\" height=\"12\" rx=\"2\" fill=\"$color\"/>\n")
            sb.append("<text x=\"${x + 18}\" y=\"$ly\" font-size=\"11\">$text</text>\n")
        }
        legende(40, legendY, "#c6cdd3", "Voller Stein")
        legende(300, legendY, "#ffc66d", "Geschnittener Stein")
        legende(40, legendY + 24, "#8b5c00", "Lagerfuge")
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG) legende(300, legendY + 24, "#376748", "Obere Fuge")
        sb.append("</g>\n</svg>")
        return sb.toString()
    }
}
