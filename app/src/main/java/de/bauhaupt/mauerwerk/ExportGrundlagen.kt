package de.bauhaupt.mauerwerk

/** Gemeinsame, sprachunabhängig deutsche Exportangaben. */
object ExportGrundlagen {
    fun steinDimensionen(format: SteinFormat): String {
        val grundflaeche = when (format) {
            SteinFormat.DF, SteinFormat.NF -> "240 x 115"
            SteinFormat.ZWEI_DF, SteinFormat.DREI_DF -> "240 x 175"
            SteinFormat.VIER_DF -> "240 x 240"
            SteinFormat.FUENF_DF -> "300 x 240"
        }
        return "$grundflaeche x ${steinDaten(format).steinhoeheMm} mm"
    }

    fun toleranzText(eingabe: BerechnungsEingabe): String {
        val wert = eingabe.customToleranzMm ?: eingabe.mauerwerksart.toleranzMm
        require(wert.isFinite() && wert >= 0)
        val text = java.math.BigDecimal.valueOf(wert).stripTrailingZeros().toPlainString().replace('.', ',')
        return if (',' in text) text else "$text,0"
    }
}
