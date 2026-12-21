package de.bauhaupt.mauerwerk

import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsManagerTest {

    @Test
    fun test_resolve_toleranz_original_masonry() {
        val tol = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = Mauerwerksart.SICHTMAUERWERK,
            originalToleranzMm = 2.0,
            customToleranzMm = null,
            currentSettingsTol = 5.0,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(2.0, tol, 0.001)
    }

    @Test
    fun test_resolve_toleranz_stored_standard_with_changed_global() {
        val tol = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = Mauerwerksart.SICHTMAUERWERK,
            originalToleranzMm = 1.5,
            customToleranzMm = null,
            currentSettingsTol = 3.5,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(1.5, tol, 0.001)
    }

    @Test
    fun test_resolve_toleranz_original_null_uses_standard() {
        val tol = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = Mauerwerksart.SICHTMAUERWERK,
            originalToleranzMm = null,
            customToleranzMm = null,
            currentSettingsTol = 4.0,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(1.5, tol, 0.001) // Standard for Sichtmauerwerk is 1.5
    }

    @Test
    fun test_resolve_toleranz_switch_sicht_to_hinter_and_back() {
        val originalArt = Mauerwerksart.SICHTMAUERWERK
        val originalTol = 2.0
        val globalSettingSicht = 3.5
        val globalSettingHinter = 5.0

        // Switch to Hintermauerwerk -> should use current global setting for Hintermauerwerk (5.0)
        val tolHinter = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = originalArt,
            originalToleranzMm = originalTol,
            customToleranzMm = null,
            currentSettingsTol = globalSettingHinter,
            targetMauerwerksart = Mauerwerksart.HINTERMAUERWERK
        )
        assertEquals(5.0, tolHinter, 0.001)

        // Switch back to Sichtmauerwerk -> should restore original project value (2.0)
        val tolSichtBack = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = originalArt,
            originalToleranzMm = originalTol,
            customToleranzMm = null,
            currentSettingsTol = globalSettingSicht,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(2.0, tolSichtBack, 0.001)
    }

    @Test
    fun test_resolve_toleranz_switch_hinter_to_sicht_and_back() {
        val originalArt = Mauerwerksart.HINTERMAUERWERK
        val originalTol = 3.0
        val globalSettingSicht = 2.0
        val globalSettingHinter = 5.0

        val tolSicht = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = originalArt,
            originalToleranzMm = originalTol,
            customToleranzMm = null,
            currentSettingsTol = globalSettingSicht,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(2.0, tolSicht, 0.001)

        val tolHinterBack = SettingsManager.resolveToleranz(
            isEditing = true,
            originalMauerwerksart = originalArt,
            originalToleranzMm = originalTol,
            customToleranzMm = null,
            currentSettingsTol = globalSettingHinter,
            targetMauerwerksart = Mauerwerksart.HINTERMAUERWERK
        )
        assertEquals(3.0, tolHinterBack, 0.001)
    }

    @Test
    fun test_resolve_mindest_schnitt_custom_stored() {
        val minSchnitt = SettingsManager.resolveMindestSchnitt(
            isEditing = true,
            originalMindestSchnittMm = 45,
            customMindestSchnittMm = null,
            currentSettingsMinSchnitt = 30
        )
        assertEquals(45, minSchnitt)
    }

    @Test
    fun test_resolve_mindest_schnitt_edit_mode_standard_fallback() {
        val minSchnitt = SettingsManager.resolveMindestSchnitt(
            isEditing = true,
            originalMindestSchnittMm = null,
            customMindestSchnittMm = null,
            currentSettingsMinSchnitt = 50
        )
        assertEquals(30, minSchnitt) // Standard fallback 30 even if global is 50
    }

    @Test
    fun test_subsequent_new_calculation_after_reset() {
        val viewModel = MauerWerkViewModel(androidx.lifecycle.SavedStateHandle()).apply {
            isEditing = true
            originalMauerwerksart = Mauerwerksart.SICHTMAUERWERK
            originalToleranzMm = 2.5
            customToleranzMm = 1.8
        }

        viewModel.reset()

        val tolNew = SettingsManager.resolveToleranz(
            isEditing = viewModel.isEditing,
            originalMauerwerksart = viewModel.originalMauerwerksart,
            originalToleranzMm = viewModel.originalToleranzMm,
            customToleranzMm = viewModel.customToleranzMm,
            currentSettingsTol = 4.0,
            targetMauerwerksart = Mauerwerksart.SICHTMAUERWERK
        )
        assertEquals(4.0, tolNew, 0.001)

        val minSchnittNew = SettingsManager.resolveMindestSchnitt(
            isEditing = viewModel.isEditing,
            originalMindestSchnittMm = viewModel.originalMindestSchnittMm,
            customMindestSchnittMm = viewModel.customMindestSchnittMm,
            currentSettingsMinSchnitt = 40
        )
        assertEquals(40, minSchnittNew)
    }
}
