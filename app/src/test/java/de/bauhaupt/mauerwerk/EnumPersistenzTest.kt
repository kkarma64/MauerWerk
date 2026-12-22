package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Phase 4 (B08): Die Projekt-JSON persistiert Enum-Konstantennamen
 * (`.name` beim Schreiben, `valueOf` beim Lesen). Diese Namen sind damit
 * ein Dateiformat: Umbenennen oder Umordnen wuerde alte Projektdateien
 * unlesbar machen. Der Test pinnt die Namen und die Roundtrip-Faehigkeit.
 * Zusaetzlich stehen die Klassen in keepRules/rules.keep, damit R8 sie
 * im Release-Build nicht umbenennt.
 */
class EnumPersistenzTest {

    @Test
    fun steinFormatNamenSindStabil() {
        assertEquals(
            listOf("DF", "NF", "ZWEI_DF", "DREI_DF", "VIER_DF", "FUENF_DF"),
            SteinFormat.entries.map { it.name }
        )
        SteinFormat.entries.forEach { assertEquals(it, SteinFormat.valueOf(it.name)) }
    }

    @Test
    fun hoehenartNamenSindStabil() {
        assertEquals(
            listOf("BRUESTUNG", "OEFFNUNG"),
            Hoehenart.entries.map { it.name }
        )
        Hoehenart.entries.forEach { assertEquals(it, Hoehenart.valueOf(it.name)) }
    }

    @Test
    fun mauerwerksartNamenSindStabil() {
        assertEquals(
            listOf("SICHTMAUERWERK", "HINTERMAUERWERK"),
            Mauerwerksart.entries.map { it.name }
        )
        Mauerwerksart.entries.forEach { assertEquals(it, Mauerwerksart.valueOf(it.name)) }
    }

    @Test
    fun schnittPositionNamenSindStabil() {
        assertEquals(
            listOf("OBEN", "UNTEN"),
            SchnittPosition.entries.map { it.name }
        )
        SchnittPosition.entries.forEach { assertEquals(it, SchnittPosition.valueOf(it.name)) }
    }
}
