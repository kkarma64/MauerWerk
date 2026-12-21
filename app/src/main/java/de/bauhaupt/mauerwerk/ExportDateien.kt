package de.bauhaupt.mauerwerk

import android.content.Context
import java.io.File
import java.util.UUID

/** Jeder Export erhält einen eigenen Ordner. Bereitgestellte URIs werden nie überschrieben. */
object ExportDateien {
    private var bereinigungGestartet = false

    // Freigegebene Dateien mindestens 90 Tage nicht bewusst löschen; Android
    // darf Cache-Dateien allerdings jederzeit selbst entfernen.
    @Synchronized
    private fun alteDateienBereinigen(context: Context) {
        if (bereinigungGestartet) return
        bereinigungGestartet = true
        val grenze = System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000
        File(context.cacheDir, "mauerwerk_export").listFiles()?.forEach { ordner ->
            if (ordner.isDirectory && ordner.lastModified() in 1 until grenze) ordner.deleteRecursively()
        }
    }

    fun neueDatei(context: Context, name: String): File {
        alteDateienBereinigen(context)
        require(name == File(name).name && name.isNotBlank())
        val ordner = File(context.cacheDir, "mauerwerk_export/${UUID.randomUUID()}")
        check(ordner.mkdirs()) { "Export-Verzeichnis konnte nicht angelegt werden" }
        return File(ordner, name)
    }
}
