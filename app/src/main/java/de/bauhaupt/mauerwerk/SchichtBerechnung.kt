package de.bauhaupt.mauerwerk

import kotlin.math.abs

// ============================================================
// MauerWerk – Berechnungslogik
// Diese Datei enthält KEINEN Android-Code.
// ============================================================

enum class SteinFormat { DF, NF, ZWEI_DF, DREI_DF, VIER_DF, FUENF_DF }
enum class Mauerwerksart(val toleranzMm: Double) {
    SICHTMAUERWERK(1.5),
    HINTERMAUERWERK(4.0)
}
enum class Hoehenart { BRUESTUNG, OEFFNUNG }
enum class SchnittPosition { OBEN, UNTEN }

data class SteinDaten(
    val format: SteinFormat,
    val steinhoeheMm: Int,
    val normfugeMm: Double
)

fun steinDaten(format: SteinFormat): SteinDaten = when (format) {
    SteinFormat.DF       -> SteinDaten(format, 52, 10.5)
    SteinFormat.NF       -> SteinDaten(format, 71, 12.3)
    SteinFormat.ZWEI_DF  -> SteinDaten(format, 113, 12.0)
    SteinFormat.DREI_DF  -> SteinDaten(format, 113, 12.0)
    SteinFormat.VIER_DF  -> SteinDaten(format, 113, 12.0)
    SteinFormat.FUENF_DF -> SteinDaten(format, 113, 12.0)
}

fun formateFuerWandstaerke(wandstaerkeMm: Int): List<SteinFormat> = when (wandstaerkeMm) {
    115  -> listOf(SteinFormat.DF, SteinFormat.NF, SteinFormat.ZWEI_DF)
    175  -> listOf(SteinFormat.DREI_DF)
    240  -> listOf(SteinFormat.DF, SteinFormat.NF, SteinFormat.ZWEI_DF,
        SteinFormat.DREI_DF, SteinFormat.VIER_DF, SteinFormat.FUENF_DF)
    300  -> listOf(SteinFormat.FUENF_DF)
    else -> emptyList()
}

data class BerechnungsEingabe(
    val wandstaerkeMm: Int,
    val format: SteinFormat,
    val hoehenart: Hoehenart,
    val zielhoeheMm: Int,
    val mauerwerksart: Mauerwerksart,
    val obereFugeMm: Int = 12,
    val schnittPosition: SchnittPosition = SchnittPosition.OBEN,
    val customToleranzMm: Double? = null,
    val customMindestSchnittMm: Int? = null
)

data class Schicht(
    val nummer: Int,
    val steinhoeheMm: Double,
    val fugendickeMm: Double,
    val geschnitten: Boolean,
    val schnittPosition: SchnittPosition?
)

data class Warnung(val text: String)

data class BerechnungsErgebnis(
    val schichten: List<Schicht>,
    val anzahlSchichten: Int,
    val schichthoeheMm: Double,
    val lagerfugeMm: Double,
    val normfugeMm: Double,
    val abweichungZurNormfugeMm: Double,
    val obereFugeMm: Int,
    val schnittStatus: Boolean,
    val schnittPosition: SchnittPosition?,
    val schnitthoeheMm: Double?,
    val reststueckMm: Double?,
    val warnungen: List<Warnung>
)

/** Fehlerhafte oder nicht lösbare Eingaben liefern niemals ein Ersatz-Ergebnis. */
enum class BerechnungsFehler {
    UNGUELTIGE_WAND_FORMAT_KOMBINATION,
    UNGUELTIGE_ZIELHOEHE,
    UNGUELTIGE_OBERE_FUGE,
    UNGUELTIGE_TOLERANZ,
    UNGUELTIGER_MINDESTSCHNITT,
    MINDESTSCHNITT_ZU_GROSS,
    KEINE_LOESUNG,
    UNGUELTIGER_SNAPSHOT
}

sealed class BerechnungsAusgang {
    data class Erfolg(val ergebnis: BerechnungsErgebnis) : BerechnungsAusgang()
    data class Fehler(val grund: BerechnungsFehler) : BerechnungsAusgang()
}

/** Zentimeter auf ganze Millimeter prüfen; keine stillschweigende Rundung. */
fun zentimeterAlsMillimeter(text: String): Int? {
    val wert = text.trim()
    if (wert.length > 32 || !wert.matches(Regex("(?:[0-9]+(?:[.,][0-9]*)?|[.,][0-9]+)"))) return null
    return try {
        java.math.BigDecimal(wert.replace(',', '.')).movePointRight(1).intValueExact()
    } catch (_: NumberFormatException) {
        null
    } catch (_: ArithmeticException) {
        null
    }
}

/** Eine gruppierte Formel entspricht den Schichten – einschließlich jeder Lagerfuge. */
data class FormelBaustein(val anzahl: Int, val steinMm: Double, val fugeMm: Double, val geschnitten: Boolean)
fun formelBausteine(ergebnis: BerechnungsErgebnis): List<FormelBaustein> =
    ergebnis.schichten.groupBy { Triple(it.steinhoeheMm, it.fugendickeMm, it.geschnitten) }
        .map { (daten, schichten) -> FormelBaustein(schichten.size, daten.first, daten.second, daten.third) }

object SchichtBerechnung {
    const val MINDEST_SCHNITT_MM = 30
    // Technische Eingabegrenze, keine baurechtliche oder normative Aussage.
    const val MAX_ZIELHOEHE_MM = 30_000
    private const val EPSILON = 0.0001

    fun pruefeUndBerechne(eingabe: BerechnungsEingabe): BerechnungsAusgang {
        fun fehler(grund: BerechnungsFehler) = BerechnungsAusgang.Fehler(grund)
        if (eingabe.format !in formateFuerWandstaerke(eingabe.wandstaerkeMm))
            return fehler(BerechnungsFehler.UNGUELTIGE_WAND_FORMAT_KOMBINATION)
        if (eingabe.zielhoeheMm !in 1..MAX_ZIELHOEHE_MM)
            return fehler(BerechnungsFehler.UNGUELTIGE_ZIELHOEHE)
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG &&
            (eingabe.obereFugeMm < 0 || eingabe.obereFugeMm >= eingabe.zielhoeheMm))
            return fehler(BerechnungsFehler.UNGUELTIGE_OBERE_FUGE)

        val daten = steinDaten(eingabe.format)
        val h = daten.steinhoeheMm.toDouble()
        val normfuge = daten.normfugeMm
        val toleranz = eingabe.customToleranzMm ?: eingabe.mauerwerksart.toleranzMm
        val mindestSchnitt = eingabe.customMindestSchnittMm ?: MINDEST_SCHNITT_MM
        if (!toleranz.isFinite() || toleranz < 0.0) return fehler(BerechnungsFehler.UNGUELTIGE_TOLERANZ)
        if (mindestSchnitt !in 10..70) return fehler(BerechnungsFehler.UNGUELTIGER_MINDESTSCHNITT)

        val fOben = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) eingabe.obereFugeMm.toDouble() else 0.0
        val nutzHoehe = eingabe.zielhoeheMm.toDouble() - fOben
        // Eine positive Lagerfuge ist für jede Schicht erforderlich. Die
        // abgeleitete Grenze erfasst auch einen einzelnen geschnittenen Stein.
        val maxN = kotlin.math.floor(nutzHoehe / h).toInt() + 1
        var besteVoll: Kandidat? = null
        var besteSchnitt: Kandidat? = null
        for (n in 1..maxN) {
            val f = (nutzHoehe - n * h) / n
            if (f > 0.0 && abs(f - normfuge) <= toleranz + EPSILON) {
                val k = Kandidat(n, f, abs(f - normfuge), null)
                if (besteVoll == null || k.abweichung < besteVoll.abweichung) besteVoll = k
            }
        }
        // Volle Schichten haben stets Vorrang. Schnittsuche nur bei Bedarf.
        if (besteVoll == null && mindestSchnitt < daten.steinhoeheMm) {
            for (n in 1..maxN) {
                for (schnitt in mindestSchnitt until daten.steinhoeheMm) {
                    val f = (nutzHoehe - (n - 1) * h - schnitt) / n
                    if (f <= 0.0) continue
                    val abweichung = abs(f - normfuge)
                    if (abweichung <= toleranz + EPSILON &&
                        (besteSchnitt == null || abweichung < besteSchnitt.abweichung)) {
                        besteSchnitt = Kandidat(n, f, abweichung, schnitt.toDouble())
                    }
                }
            }
        }
        val k = besteVoll ?: besteSchnitt ?: return fehler(
            if (mindestSchnitt >= daten.steinhoeheMm) BerechnungsFehler.MINDESTSCHNITT_ZU_GROSS
            else BerechnungsFehler.KEINE_LOESUNG
        )
        val geschnitten = k.schnittHoehe != null
        val schnittNr = if (!geschnitten) -1 else if (eingabe.schnittPosition == SchnittPosition.OBEN) k.n else 1
        val schichten = (1..k.n).map { nr ->
            val istSchnitt = nr == schnittNr
            Schicht(nr, if (istSchnitt) k.schnittHoehe!! else h, k.fuge,
                istSchnitt, if (istSchnitt) eingabe.schnittPosition else null)
        }
        val ergebnis = BerechnungsErgebnis(
            schichten = schichten,
            anzahlSchichten = k.n,
            schichthoeheMm = h + k.fuge,
            lagerfugeMm = k.fuge,
            normfugeMm = normfuge,
            abweichungZurNormfugeMm = abs(k.fuge - normfuge),
            obereFugeMm = if (eingabe.hoehenart == Hoehenart.OEFFNUNG) eingabe.obereFugeMm else 0,
            schnittStatus = geschnitten,
            schnittPosition = if (geschnitten) eingabe.schnittPosition else null,
            schnitthoeheMm = k.schnittHoehe,
            reststueckMm = k.schnittHoehe?.let { h - it },
            warnungen = emptyList()
        )
        return BerechnungsAusgang.Erfolg(ergebnis)
    }

    /** Kompatibilität für bestehende Aufrufer und Tests: Fehler sind ausdrücklich abzufangen. */
    fun berechne(eingabe: BerechnungsEingabe): BerechnungsErgebnis =
        when (val ausgang = pruefeUndBerechne(eingabe)) {
            is BerechnungsAusgang.Erfolg -> ausgang.ergebnis
            is BerechnungsAusgang.Fehler -> throw IllegalArgumentException(ausgang.grund.name)
        }

    /** Historische Snapshots nicht neu berechnen; fehlerhafte Platzhalter blockieren. */
    fun pruefeSnapshot(eingabe: BerechnungsEingabe, snapshot: BerechnungsErgebnis): BerechnungsAusgang {
        fun fehler() = BerechnungsAusgang.Fehler(BerechnungsFehler.UNGUELTIGER_SNAPSHOT)
        val schichten = snapshot.schichten
        val daten = steinDaten(eingabe.format)
        val steinhoehe = daten.steinhoeheMm.toDouble()
        val toleranz = 0.01 // Spielraum für historische Rundung, in mm.
        val erlaubteAbweichung = eingabe.customToleranzMm ?: eingabe.mauerwerksart.toleranzMm
        val mindestSchnitt = eingabe.customMindestSchnittMm ?: MINDEST_SCHNITT_MM
        if (!erlaubteAbweichung.isFinite() || erlaubteAbweichung < 0.0 || mindestSchnitt !in 10..70 ||
            abs(snapshot.lagerfugeMm - snapshot.normfugeMm) > erlaubteAbweichung + toleranz) return fehler()
        if (abs(snapshot.normfugeMm - daten.normfugeMm) > toleranz ||
            abs(snapshot.schichthoeheMm - (steinhoehe + snapshot.lagerfugeMm)) > toleranz ||
            abs(snapshot.abweichungZurNormfugeMm - abs(snapshot.lagerfugeMm - snapshot.normfugeMm)) > toleranz ||
            (eingabe.hoehenart == Hoehenart.BRUESTUNG && snapshot.obereFugeMm != 0)) return fehler()
        if (!snapshot.lagerfugeMm.isFinite() || snapshot.lagerfugeMm <= 0.0 ||
            !snapshot.normfugeMm.isFinite() || snapshot.normfugeMm <= 0.0 ||
            !snapshot.schichthoeheMm.isFinite() || snapshot.schichthoeheMm <= 0.0 ||
            !snapshot.abweichungZurNormfugeMm.isFinite() || snapshot.abweichungZurNormfugeMm < 0.0 ||
            eingabe.format !in formateFuerWandstaerke(eingabe.wandstaerkeMm) ||
            eingabe.zielhoeheMm <= 0 ||
            (eingabe.hoehenart == Hoehenart.OEFFNUNG &&
                (eingabe.obereFugeMm < 0 || eingabe.obereFugeMm >= eingabe.zielhoeheMm))) return fehler()
        if (schichten.isEmpty() || schichten.size != snapshot.anzahlSchichten ||
            schichten.withIndex().any { (i, s) -> s.nummer != i + 1 ||
                !s.steinhoeheMm.isFinite() || s.steinhoeheMm <= 0 ||
                !s.fugendickeMm.isFinite() || s.fugendickeMm <= 0 ||
                abs(s.fugendickeMm - snapshot.lagerfugeMm) > 0.0001 ||
                (!s.geschnitten && abs(s.steinhoeheMm - steinhoehe) > toleranz) ||
                (s.geschnitten && s.steinhoeheMm >= steinhoehe) }) return fehler()
        val summe = schichten.sumOf { it.steinhoeheMm + it.fugendickeMm } +
            if (eingabe.hoehenart == Hoehenart.OEFFNUNG) eingabe.obereFugeMm else 0
        if (abs(summe - eingabe.zielhoeheMm) > 0.01) return fehler()
        if (eingabe.hoehenart == Hoehenart.OEFFNUNG && snapshot.obereFugeMm != eingabe.obereFugeMm) return fehler()
        val schnitte = schichten.filter { it.geschnitten }
        if (schnitte.size > 1 || snapshot.schnittStatus != schnitte.isNotEmpty()) return fehler()
        if (schnitte.isEmpty()) {
            if (snapshot.schnitthoeheMm != null || snapshot.reststueckMm != null) return fehler()
            return BerechnungsAusgang.Erfolg(snapshot.copy(schnittPosition = null,
                schichten = schichten.map { it.copy(schnittPosition = null) }))
        }
        val schnitt = schnitte.single()
        if (snapshot.schnitthoeheMm == null || !snapshot.schnitthoeheMm.isFinite() ||
            abs(snapshot.schnitthoeheMm - schnitt.steinhoeheMm) > toleranz ||
            schnitt.steinhoeheMm < mindestSchnitt - toleranz ||
            snapshot.reststueckMm == null || !snapshot.reststueckMm.isFinite() ||
            abs(snapshot.reststueckMm - (steinhoehe - schnitt.steinhoeheMm)) > toleranz) return fehler()
        val position = when {
            schichten.size == 1 -> snapshot.schnittPosition ?: schnitt.schnittPosition ?: eingabe.schnittPosition
            schnitt.nummer == 1 -> SchnittPosition.UNTEN
            schnitt.nummer == schichten.size -> SchnittPosition.OBEN
            else -> return fehler()
        }
        // Ein früherer Positionswechsel konnte nur die Eingabe verändern.
        // Die wirkliche Schnittschicht im Snapshot bleibt maßgeblich.
        return BerechnungsAusgang.Erfolg(snapshot.copy(
            schnittPosition = position,
            schichten = schichten.map { if (it.geschnitten) it.copy(schnittPosition = position) else it }
        ))
    }

    private data class Kandidat(val n: Int, val fuge: Double, val abweichung: Double, val schnittHoehe: Double?)
}
