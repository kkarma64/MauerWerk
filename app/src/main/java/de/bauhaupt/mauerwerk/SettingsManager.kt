package de.bauhaupt.mauerwerk

import android.content.Context

enum class Erscheinungsbild { SYSTEM, HELL, DUNKEL }

object SettingsManager {
    private const val PREF_NAME = "mauerwerk_settings"
    private const val KEY_SICHT_TOL = "sicht_tol"
    private const val KEY_HINTER_TOL = "hinter_tol"
    private const val KEY_MIN_SCHNITT = "min_schnitt"
    private const val KEY_ERSCHEINUNGSBILD = "erscheinungsbild"

    fun getErscheinungsbild(context: Context): Erscheinungsbild {
        val value = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ERSCHEINUNGSBILD, Erscheinungsbild.SYSTEM.name)
        return Erscheinungsbild.entries.firstOrNull { it.name == value } ?: Erscheinungsbild.SYSTEM
    }

    fun setErscheinungsbild(context: Context, value: Erscheinungsbild) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_ERSCHEINUNGSBILD, value.name).apply()
    }

    fun nightMode(value: Erscheinungsbild): Int = when (value) {
        Erscheinungsbild.SYSTEM -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        Erscheinungsbild.HELL -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
        Erscheinungsbild.DUNKEL -> androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
    }

    fun getToleranz(context: Context, mauerwerksart: Mauerwerksart): Double {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        val defaultVal = mauerwerksart.toleranzMm
        val key = when (mauerwerksart) {
            Mauerwerksart.SICHTMAUERWERK -> KEY_SICHT_TOL
            Mauerwerksart.HINTERMAUERWERK -> KEY_HINTER_TOL
        }
        val gespeicherterWert = if (prefs.contains(key)) {
            try {
                val bits = prefs.getLong(key, -1L)
                if (bits != -1L) {
                    Double.fromBits(bits)
                } else {
                    prefs.getFloat(key, defaultVal.toFloat()).toDouble()
                }
            } catch (_: Exception) {
                try {
                    prefs.getFloat(key, defaultVal.toFloat()).toDouble()
                } catch (_: Exception) {
                    defaultVal
                }
            }
        } else {
            defaultVal
        }
        return gespeicherterWert.takeIf { it.isFinite() && it >= 0.0 } ?: defaultVal
    }

    fun setSichtToleranz(context: Context, value: Double) {
        require(value.isFinite() && value >= 0.0) { "Invalid tolerance" }
        val bits = value.toRawBits()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putLong(KEY_SICHT_TOL, bits).apply()
    }

    fun setHinterToleranz(context: Context, value: Double) {
        require(value.isFinite() && value >= 0.0) { "Invalid tolerance" }
        val bits = value.toRawBits()
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putLong(KEY_HINTER_TOL, bits).apply()
    }

    fun getMindestSchnitt(context: Context): Int {
        val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return try { prefs.getInt(KEY_MIN_SCHNITT, 30).takeIf { it in 10..70 } ?: 30 } catch (_: Exception) { 30 }
    }

    fun setMindestSchnitt(context: Context, value: Int) {
        require(value in 10..70) { "Invalid minimum cut" }
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putInt(KEY_MIN_SCHNITT, value).apply()
    }

    // Reine Produktivfunktion ohne Android-Context für Unit-Tests & gemeinsame Wertermittlung
    fun resolveToleranz(
        isEditing: Boolean,
        originalMauerwerksart: Mauerwerksart?,
        originalToleranzMm: Double?,
        customToleranzMm: Double?,
        currentSettingsTol: Double,
        targetMauerwerksart: Mauerwerksart
    ): Double {
        return if (isEditing && targetMauerwerksart == originalMauerwerksart) {
            originalToleranzMm ?: targetMauerwerksart.toleranzMm
        } else if (isEditing) {
            currentSettingsTol
        } else {
            customToleranzMm ?: currentSettingsTol
        }
    }

    // Reine Produktivfunktion ohne Android-Context für Unit-Tests & gemeinsame Wertermittlung
    fun resolveMindestSchnitt(
        isEditing: Boolean,
        originalMindestSchnittMm: Int?,
        customMindestSchnittMm: Int?,
        currentSettingsMinSchnitt: Int
    ): Int {
        return if (isEditing) {
            originalMindestSchnittMm ?: SchichtBerechnung.MINDEST_SCHNITT_MM
        } else {
            customMindestSchnittMm ?: currentSettingsMinSchnitt
        }
    }

    fun ermittleToleranz(context: Context, viewModel: MauerWerkViewModel, mauerwerksart: Mauerwerksart): Double {
        val currentSettingsTol = getToleranz(context, mauerwerksart)
        return resolveToleranz(
            isEditing = viewModel.isEditing,
            originalMauerwerksart = viewModel.originalMauerwerksart,
            originalToleranzMm = viewModel.originalToleranzMm,
            customToleranzMm = viewModel.customToleranzMm,
            currentSettingsTol = currentSettingsTol,
            targetMauerwerksart = mauerwerksart
        )
    }

    fun ermittleMindestSchnitt(context: Context, viewModel: MauerWerkViewModel): Int {
        val currentSettingsMinSchnitt = getMindestSchnitt(context)
        return resolveMindestSchnitt(
            isEditing = viewModel.isEditing,
            originalMindestSchnittMm = viewModel.originalMindestSchnittMm,
            customMindestSchnittMm = viewModel.customMindestSchnittMm,
            currentSettingsMinSchnitt = currentSettingsMinSchnitt
        )
    }
}
