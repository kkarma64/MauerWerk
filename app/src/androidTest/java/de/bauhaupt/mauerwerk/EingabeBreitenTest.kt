package de.bauhaupt.mauerwerk

import android.content.pm.ActivityInfo
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume
import org.junit.Rule
import org.junit.Test

/**
 * Phase 4: Die Eingabe ist unter 680 dp einspaltig (ohne Ergebnis-Vorschau)
 * und ab 680 dp zweispaltig mit Live-Vorschau (Ueberschrift ergebnis_title
 * kommt nur in der Vorschau vor). Die Fensterbreite wird ueber die
 * Ausrichtung gesetzt: Hochformat = schmal, Querformat = breit.
 * Ist das Querformat eines Emulators trotzdem < 680 dp, wird der
 * Breiten-Test als nicht anwendbar uebersprungen statt rot zu faerben;
 * die Grenze selbst sichert AdaptivGrenzenTest (Unit-Test) ab.
 */
class EingabeBreitenTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var gemesseneBreiteDp = -1

    private fun eingabeSetzen() {
        // Vor setContent erzeugen: Lint verbietet ViewModel-Konstruktion
        // in Composables (ViewModelConstructorInComposable, Phase-4-Fix 2).
        val viewModel = MauerWerkViewModel(SavedStateHandle(emptyMap()))
        compose.setContent {
            gemesseneBreiteDp = LocalConfiguration.current.screenWidthDp
            MaterialTheme {
                Box(Modifier.width(720.dp).height(1000.dp)) {
                    EingabeScreen(
                        wandstaerkeMm = 240,
                        format = SteinFormat.DREI_DF,
                        hoehenart = Hoehenart.OEFFNUNG,
                        viewModel = viewModel,
                        onZurueckClick = {},
                        onBerechnenClick = { _, _, _ -> }
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun schmalZeigtKeineErgebnisVorschau() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }
        compose.waitForIdle()
        eingabeSetzen()
        val titel = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.ergebnis_title)
        compose.onNodeWithText(titel).assertDoesNotExist()
    }

    @Test
    fun breitZeigtErgebnisVorschau() {
        compose.activityRule.scenario.onActivity {
            it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
        compose.waitForIdle()
        eingabeSetzen()
        Assume.assumeTrue(
            "Fenster im Querformat ist nur $gemesseneBreiteDp dp breit (< 680 dp)",
            gemesseneBreiteDp >= 680
        )
        val titel = InstrumentationRegistry.getInstrumentation().targetContext
            .getString(R.string.ergebnis_title)
        compose.onNodeWithText(titel).assertIsDisplayed()
    }
}
