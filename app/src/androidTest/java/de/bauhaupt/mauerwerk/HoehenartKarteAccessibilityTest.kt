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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HoehenartKarteAccessibilityTest {
    @get:Rule val compose = createComposeRule()

    @Test fun langeBeschreibungBeiGrosserSchriftBleibtSichtbarUndKlickbar() {
        var clicked = false
        val title = "Test card"
        val detail = "Long explanatory text with multiple lines for a narrow layout and enlarged font"
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 2f)) {
                MaterialTheme {
                    Box(Modifier.width(240.dp)) {
                        HoehenartKarte(title, detail, false) { clicked = true }
                    }
                }
            }
        }
        compose.onNodeWithText(detail).assertIsDisplayed()
        compose.onNodeWithText(title).performClick()
        assertTrue(clicked)
    }
}
