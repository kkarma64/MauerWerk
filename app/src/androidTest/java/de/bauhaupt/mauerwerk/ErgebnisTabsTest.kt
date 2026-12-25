package de.bauhaupt.mauerwerk

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/**
 * Phase 4: Alle vier Ergebnis-Tabs (Uebersicht, Schichtliste, Skizze,
 * PDF-Vorschau) sind vorhanden, anwaehlbar und schalten den Inhalt um
 * (geprueft ueber den Selected-Zustand des jeweiligen Tabs).
 */
class ErgebnisTabsTest {
    @get:Rule val compose = createComposeRule()

    private fun string(id: Int): String =
        InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun alleVierTabsSindAnwaehlbar() {
        val eingabe = BerechnungsEingabe(
            wandstaerkeMm = 240,
            format = SteinFormat.DREI_DF,
            hoehenart = Hoehenart.OEFFNUNG,
            zielhoeheMm = 1250,
            mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
            obereFugeMm = 12
        )
        val ergebnis = SchichtBerechnung.berechne(eingabe)
        val pdfLabel = string(R.string.tab_pdf_preview)

        compose.setContent {
            MaterialTheme {
                ErgebnisScreen(
                    eingabe = eingabe,
                    ergebnisSnapshot = ergebnis,
                    onZurueckClick = {},
                    onNeueBerechnungClick = {}
                )
            }
        }

        val uebersicht = compose.onNodeWithText(string(R.string.tab_overview))
        uebersicht.assertIsDisplayed()
        uebersicht.assertIsSelected()

        val schichtliste = compose.onNodeWithText(string(R.string.tab_layer_list))
        schichtliste.assertExists()
        schichtliste.performScrollTo().performClick()
        schichtliste.assertIsSelected()

        val skizze = compose.onNodeWithText(string(R.string.tab_sketch))
        skizze.assertExists()
        skizze.performScrollTo().performClick()
        skizze.assertIsSelected()

        val pdfVorschau = compose.onNodeWithText(pdfLabel, substring = false)
        pdfVorschau.assertExists()
        pdfVorschau.performScrollTo().performClick()
        pdfVorschau.assertIsSelected()
    }
}
