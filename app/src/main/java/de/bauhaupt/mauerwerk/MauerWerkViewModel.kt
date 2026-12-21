package de.bauhaupt.mauerwerk

import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Kleine, Bundle-kompatible Wizard-Daten; große Projektsnapshots liegen im Repository. */
class MauerWerkViewModel(private val savedState: SavedStateHandle) : ViewModel() {
    private fun <T> gespeichert(key: String, standard: T): ReadWriteProperty<Any?, T> {
        val zustand = mutableStateOf(savedState.get<T>(key) ?: standard)
        return object : ReadWriteProperty<Any?, T> {
            override fun getValue(thisRef: Any?, property: KProperty<*>): T = zustand.value
            override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
                savedState[key] = value
                zustand.value = value
            }
        }
    }

    var wandstaerkeMm by gespeichert<Int?>("wandstaerkeMm", null)
    var steinFormat by gespeichert<SteinFormat?>("steinFormat", null)
    var hoehenart by gespeichert<Hoehenart?>("hoehenart", null)
    var zielhoeheText by gespeichert("zielhoeheText", "")
    var mauerwerksart by gespeichert("mauerwerksart", Mauerwerksart.SICHTMAUERWERK)
    var obereFugeText by gespeichert("obereFugeText", "1,2")
    var schnittPosition by gespeichert("schnittPosition", SchnittPosition.OBEN)

    var customToleranzMm by gespeichert<Double?>("customToleranzMm", null)
    var customMindestSchnittMm by gespeichert<Int?>("customMindestSchnittMm", null)
    var isEditing by gespeichert("isEditing", false)
    var originalMauerwerksart by gespeichert<Mauerwerksart?>("originalMauerwerksart", null)
    var originalToleranzMm by gespeichert<Double?>("originalToleranzMm", null)
    var originalMindestSchnittMm by gespeichert<Int?>("originalMindestSchnittMm", null)
    var bearbeitetesProjektId by gespeichert<String?>("bearbeitetesProjektId", null)
    var geoeffnetesProjektId by gespeichert<String?>("geoeffnetesProjektId", null)

    fun reset() {
        wandstaerkeMm = null
        steinFormat = null
        hoehenart = null
        zielhoeheText = ""
        mauerwerksart = Mauerwerksart.SICHTMAUERWERK
        obereFugeText = "1,2"
        schnittPosition = SchnittPosition.OBEN
        customToleranzMm = null
        customMindestSchnittMm = null
        isEditing = false
        originalMauerwerksart = null
        originalToleranzMm = null
        originalMindestSchnittMm = null
        bearbeitetesProjektId = null
        geoeffnetesProjektId = null
    }
}
