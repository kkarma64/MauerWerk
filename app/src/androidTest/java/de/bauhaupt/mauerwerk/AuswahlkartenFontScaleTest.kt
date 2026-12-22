package de.bauhaupt.mauerwerk

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Phase 4: Alle Auswahlkarten bleiben bei FontScale 2.0 in schmaler
 * Breite sichtbar und klickbar (Muster: HoehenartKarteAccessibilityTest).
 */
class AuswahlkartenFontScaleTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun wandstaerkeKarteBeiGrosserSchriftSichtbarUndKlickbar() {
        var clicked = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                MaterialTheme {
                    Box(Modifier.width(240.dp)) {
                        WandstaerkeKarte(240, true) { clicked = true }
                    }
                }
            }
        }
        compose.onNodeWithText("24,0 cm").assertIsDisplayed()
        compose.onNodeWithText("24,0 cm").performClick()
        assertTrue(clicked)
    }

    @Test
    fun steinformatKarteBeiGrosserSchriftSichtbarUndKlickbar() {
        var clicked = false
        val langName = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.format_dreifach_duennformat)
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                MaterialTheme {
                    Box(Modifier.width(320.dp)) {
                        SteinformatListenKarte(SteinFormat.DREI_DF, false) { clicked = true }
                    }
                }
            }
        }
        compose.onNodeWithText(langName, substring = true).assertIsDisplayed()
        compose.onNodeWithText(langName, substring = true).performClick()
        assertTrue(clicked)
    }
}
