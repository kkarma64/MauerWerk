package de.bauhaupt.mauerwerk

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import androidx.core.util.AtomicFile
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

enum class SaveResult {
    SUCCESS,
    DUPLICATE,
    ERROR
}

data class BerechnungsProjekt(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    val datum: String,
    val eingabe: BerechnungsEingabe,
    val ergebnisSnapshot: BerechnungsErgebnis? = null
)

data class SicherungsKandidat(
    val id: String, val sha256: String, val zeit: Long, val groesse: Long,
    val anzahlProjekte: Int?, val ungueltigeSnapshots: Int?
)

/**
 * Ergebnis der Vorpruefung eines Backup-Imports: Wie viele Projekte die
 * Datei enthaelt und wie viele davon beim Zusammenfuehren neu waeren.
 */
data class BackupVorschau(
    val gesamt: Int,
    val neueProjekte: Int,
    val bereitsVorhanden: Int,
    val ohneSnapshot: Int
)

data class BackupImportErgebnis(
    val erfolgreich: Boolean,
    val importiert: Int,
    val uebersprungen: Int
)

class ProjektRepositoryStore(private val rootDir: File) {
    // Das Store wird ausschließlich seriell auf dem IO-Dispatcher verwendet.
    val projekte = mutableListOf<BerechnungsProjekt>()
    var isLoaded = false
        private set
    var loadError: String? = null
        private set

    private fun getFile(): File {
        return File(rootDir, "mauerwerk_projekte.json")
    }

    private fun getBackupFile(): File {
        return File(rootDir, "mauerwerk_projekte.json.bak")
    }

    private fun getTempFile(): File = File(rootDir, "mauerwerk_projekte.json.tmp")
    private fun getNewFile(): File = File(rootDir, "mauerwerk_projekte.json.new")
    private val originalObjekte = mutableMapOf<String, String>()
    private val sicherungsOrdner: File get() = File(rootDir, "mauerwerk_recovery")

    // Vor AtomicFile-Recovery Kopien aller Kandidaten anlegen: openRead kann
    // .bak wiederherstellen und .new verwerfen. Niemals auf In-Place-Recovery
    // vertrauen, bevor die ursprünglichen Dateien gesichert sind.
    private fun sichereKandidaten() {
        val kandidaten = listOf(getFile(), getBackupFile(), getNewFile(), getTempFile()).filter { it.isFile }
        if (kandidaten.isEmpty()) return
        // Unveränderte Kandidatensätze nicht bei jedem App-Start erneut archivieren.
        // Bei jedem inhaltlichen Unterschied bleibt die neue Kopie bestehen.
        val vorhandenesArchiv = sicherungsOrdner.listFiles()?.filter { it.isDirectory }.orEmpty().any { dir ->
            val dateien = dir.listFiles()?.filter { it.isFile }.orEmpty()
            dateien.size == kandidaten.size && kandidaten.all { original ->
                val kopie = File(dir, original.name)
                kopie.isFile && kopie.length() == original.length() && kopie.readBytes().contentEquals(original.readBytes())
            }
        }
        if (vorhandenesArchiv) return
        val ordner = File(sicherungsOrdner, "${System.currentTimeMillis()}_${UUID.randomUUID()}")
        check(ordner.mkdirs())
        kandidaten.forEach { it.copyTo(File(ordner, it.name), overwrite = false) }
    }

    private fun leseProjekte(jsonString: String): Pair<List<BerechnungsProjekt>, Map<String, String>> {
        val jsonArray = JSONArray(jsonString)
        val tempProjekte = mutableListOf<BerechnungsProjekt>()
        val original = mutableMapOf<String, String>()
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.getJSONObject(i)
            val id = obj.optString("id", UUID.nameUUIDFromBytes("$i:${obj}".toByteArray(Charsets.UTF_8)).toString())
            require(id.isNotBlank() && !original.containsKey(id)) { "Ungültige oder doppelte Projekt-ID" }
            val name = obj.getString("name")
            val datum = obj.getString("datum")
            val e = obj.getJSONObject("eingabe")
            val eingabe = BerechnungsEingabe(
                wandstaerkeMm = e.getInt("wandstaerkeMm"),
                format = SteinFormat.valueOf(e.getString("format")),
                hoehenart = Hoehenart.valueOf(e.getString("hoehenart")),
                zielhoeheMm = e.getInt("zielhoeheMm"),
                mauerwerksart = Mauerwerksart.valueOf(e.getString("mauerwerksart")),
                obereFugeMm = e.optInt("obereFugeMm", 12),
                schnittPosition = SchnittPosition.valueOf(e.optString("schnittPosition", "OBEN")),
                customToleranzMm = if (e.has("customToleranzMm") && !e.isNull("customToleranzMm")) e.getDouble("customToleranzMm") else null,
                customMindestSchnittMm = if (e.has("customMindestSchnittMm") && !e.isNull("customMindestSchnittMm")) e.getInt("customMindestSchnittMm") else null
            )
            // Fehlende/defekte Snapshots isolieren; das rohe JSON bleibt für
            // spätere Schreibvorgänge erhalten und wird nicht neu berechnet.
            val snapshot = try {
                if (!obj.has("snapshot") || obj.isNull("snapshot")) null else {
                    val gelesen = leseSnapshot(obj.getJSONObject("snapshot"))
                    (SchichtBerechnung.pruefeSnapshot(eingabe, gelesen) as? BerechnungsAusgang.Erfolg)?.ergebnis
                }
            } catch (_: Exception) { null }
            tempProjekte.add(BerechnungsProjekt(id = id, name = name, datum = datum, eingabe = eingabe, ergebnisSnapshot = snapshot))
            original[id] = obj.toString()
        }
        return tempProjekte to original
    }

    private fun leseSnapshot(o: JSONObject): BerechnungsErgebnis {
        // Nicht versionierte bisherige Snapshots entsprechen Version 1.
        // Unbekannte künftige Schemata niemals als aktuelle Daten interpretieren.
        require(!o.has("schemaVersion") || o.opt("schemaVersion") == 1) { "Unbekannte Snapshot-Version" }
        val array = o.getJSONArray("schichten")
        val schichten = (0 until array.length()).map { i ->
            val s = array.getJSONObject(i)
            val pos = if (s.has("schnittPosition") && !s.isNull("schnittPosition"))
                s.getString("schnittPosition").takeUnless { it == "null" }?.let { SchnittPosition.valueOf(it) } else null
            Schicht(s.getInt("nummer"), s.getDouble("steinhoeheMm"), s.getDouble("fugendickeMm"), s.getBoolean("geschnitten"), pos)
        }
        val warnings = if (o.has("warnungen")) o.getJSONArray("warnungen") else JSONArray()
        return BerechnungsErgebnis(
            schichten = schichten,
            anzahlSchichten = o.getInt("anzahlSchichten"),
            schichthoeheMm = o.getDouble("schichthoeheMm"),
            lagerfugeMm = o.getDouble("lagerfugeMm"),
            normfugeMm = o.getDouble("normfugeMm"),
            abweichungZurNormfugeMm = o.getDouble("abweichungZurNormfugeMm"),
            obereFugeMm = o.getInt("obereFugeMm"),
            schnittStatus = o.getBoolean("schnittStatus"),
            schnittPosition = if (o.has("schnittPosition") && !o.isNull("schnittPosition")) o.getString("schnittPosition").takeUnless { it == "null" }?.let { SchnittPosition.valueOf(it) } else null,
            schnitthoeheMm = if (o.has("schnitthoeheMm") && !o.isNull("schnitthoeheMm")) o.getDouble("schnitthoeheMm") else null,
            reststueckMm = if (o.has("reststueckMm") && !o.isNull("reststueckMm")) o.getDouble("reststueckMm") else null,
            warnungen = (0 until warnings.length()).map { Warnung(warnings.getJSONObject(it).getString("text")) }
        )
    }

    fun init() {
        if (!isLoaded) {
            ladeProjekte()
            isLoaded = true
        }
    }

    fun ladeProjekte() {
        loadError = null
        var bereitsGesichert = false
        try {
            val file = getFile()
            val legacyBackup = getBackupFile()
            val newFile = getNewFile()
            val tmp = getTempFile()
            if (!file.exists() && !legacyBackup.exists() && !newFile.exists() && !tmp.exists()) return
            if (legacyBackup.exists() || newFile.exists() || tmp.exists()) {
                // AtomicFile.openRead könnte .bak automatisch übernehmen bzw. .new
                // verwerfen. Zuerst archivieren, dann bewusste Auswahl erzwingen.
                sichereKandidaten()
                bereitsGesichert = true
                error("Sicherungsauswahl erforderlich")
            }
            if (!file.isFile) error("Hauptdatei fehlt; Sicherung kann wiederhergestellt werden")
            leseProjekte(file.readText())
            val bytes = AtomicFile(file).openRead().use { it.readBytes() }
            val (loaded, raw) = leseProjekte(bytes.toString(Charsets.UTF_8))
            projekte.clear()
            projekte.addAll(loaded)
            originalObjekte.clear()
            originalObjekte.putAll(raw)
        } catch (e: Exception) {
            // Auch bei beschädigter Hauptdatei ein unverändertes Beweisstück sichern.
            if (!bereitsGesichert) try { sichereKandidaten() } catch (_: Exception) { }
            loadError = "Ladefehler: ${e.localizedMessage}"
        }
    }

    private val kandidatNamen = listOf("mauerwerk_projekte.json", "mauerwerk_projekte.json.bak", "mauerwerk_projekte.json.new", "mauerwerk_projekte.json.tmp")

    private fun kandidatDateien(): List<File> {
        val direkt = kandidatNamen.map { File(rootDir, it) }
        val archive = sicherungsOrdner.listFiles()?.filter { it.isDirectory && it.canonicalFile.parentFile == sicherungsOrdner.canonicalFile && it.canonicalFile.name == it.name }
            ?.flatMap { dir -> kandidatNamen.map { File(dir, it) } }.orEmpty()
        return (direkt + archive).filter { it.isFile && it.canonicalFile.parentFile == it.parentFile.canonicalFile && it.canonicalFile.name == it.name }
    }

    private fun digest(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Auch unlesbare Kandidaten sichtbar machen; nie automatisch auswählen. */
    fun sicherungskandidaten(): List<SicherungsKandidat> = kandidatDateien().mapNotNull { file ->
        try {
            val bytes = file.readBytes()
            val parsed = try { leseProjekte(bytes.toString(Charsets.UTF_8)).first } catch (_: Exception) { null }
            SicherungsKandidat(file.relativeTo(rootDir).invariantSeparatorsPath, digest(bytes), file.lastModified(),
                bytes.size.toLong(), parsed?.size, parsed?.count { it.ergebnisSnapshot == null })
        } catch (_: Exception) { null }
    }.sortedByDescending { it.zeit }

    /** Nur den ausdrücklich gewählten, unveränderten Kandidaten wiederherstellen. */
    fun stelleSicherungWiederHer(kandidat: SicherungsKandidat): Boolean {
        return try {
            val file = kandidatDateien().singleOrNull { it.relativeTo(rootDir).invariantSeparatorsPath == kandidat.id }
                ?: return false
            val bytes = file.readBytes()
            if (digest(bytes) != kandidat.sha256) return false
            leseProjekte(bytes.toString(Charsets.UTF_8)) // vor dem Schreiben vollständig prüfen
            sichereKandidaten() // aktuelle Dateien unverändert sichern, bevor Sidecars entfernt werden
            listOf(getBackupFile(), getNewFile(), getTempFile()).filter { it.exists() }.forEach {
                check(it.delete()) { "Sicherungsdatei konnte nicht freigegeben werden" }
            }
            val atomic = AtomicFile(getFile())
            val stream = atomic.startWrite()
            try {
                stream.write(bytes)
                atomic.finishWrite(stream)
            } catch (e: Exception) {
                atomic.failWrite(stream)
                throw e
            }
            ladeProjekte()
            loadError == null
        } catch (_: Exception) { false }
    }

    /** Nur Archivkopie löschen und nur, wenn dieselben Bytes anderswo erhalten bleiben. */
    fun loescheArchivkopie(kandidat: SicherungsKandidat): Boolean = try {
        val dateien = kandidatDateien()
        val datei = dateien.singleOrNull { it.relativeTo(rootDir).invariantSeparatorsPath == kandidat.id }
        if (datei == null || datei.parentFile.parentFile.canonicalFile != sicherungsOrdner.canonicalFile) false
        else {
            val bytes = datei.readBytes()
            if (digest(bytes) != kandidat.sha256) false
            else if (dateien.none { it != datei && try { it.readBytes().contentEquals(bytes) } catch (_: Exception) { false } }) false
            else datei.delete().also { if (it) datei.parentFile.delete() }
        }
    } catch (_: Exception) { false }

    fun speichereAufFestplatte(): Boolean {
        if (loadError != null) return false
        return try {
            val jsonArray = JSONArray()
            for (p in projekte) {
                val obj = (originalObjekte[p.id]?.let { JSONObject(it) } ?: JSONObject()).apply {
                    put("id", p.id)
                    put("name", p.name)
                    put("datum", p.datum)
                    val eingObj = (optJSONObject("eingabe") ?: JSONObject()).apply {
                        put("wandstaerkeMm", p.eingabe.wandstaerkeMm)
                        put("format", p.eingabe.format.name)
                        put("hoehenart", p.eingabe.hoehenart.name)
                        put("zielhoeheMm", p.eingabe.zielhoeheMm)
                        put("mauerwerksart", p.eingabe.mauerwerksart.name)
                        put("obereFugeMm", p.eingabe.obereFugeMm)
                        put("schnittPosition", p.eingabe.schnittPosition.name)
                        if (p.eingabe.customToleranzMm != null) put("customToleranzMm", p.eingabe.customToleranzMm) else remove("customToleranzMm")
                        if (p.eingabe.customMindestSchnittMm != null) put("customMindestSchnittMm", p.eingabe.customMindestSchnittMm) else remove("customMindestSchnittMm")
                    }
                    put("eingabe", eingObj)

                    if (p.ergebnisSnapshot != null) {
                        val snap = p.ergebnisSnapshot
                        val originalSnapshot = optJSONObject("snapshot")
                        val originalErgebnis = try {
                            originalSnapshot?.let { (SchichtBerechnung.pruefeSnapshot(p.eingabe, leseSnapshot(it)) as? BerechnungsAusgang.Erfolg)?.ergebnis }
                        } catch (_: Exception) { null }
                        // Unveränderte Snapshots einschließlich unbekannter verschachtelter Felder erhalten.
                        if (originalSnapshot == null || originalErgebnis != snap) {
                        val snapObj = JSONObject().apply {
                            put("schemaVersion", 1)
                            put("anzahlSchichten", snap.anzahlSchichten)
                            put("schichthoeheMm", snap.schichthoeheMm)
                            put("lagerfugeMm", snap.lagerfugeMm)
                            put("normfugeMm", snap.normfugeMm)
                            put("abweichungZurNormfugeMm", snap.abweichungZurNormfugeMm)
                            put("obereFugeMm", snap.obereFugeMm)
                            put("schnittStatus", snap.schnittStatus)
                            snap.schnittPosition?.let { put("schnittPosition", it.name) }
                            snap.schnitthoeheMm?.let { put("schnitthoeheMm", it) }
                            snap.reststueckMm?.let { put("reststueckMm", it) }

                            val schichtenArray = JSONArray()
                            for (s in snap.schichten) {
                                val sObj = JSONObject().apply {
                                    put("nummer", s.nummer)
                                    put("steinhoeheMm", s.steinhoeheMm)
                                    put("fugendickeMm", s.fugendickeMm)
                                    put("geschnitten", s.geschnitten)
                                    s.schnittPosition?.let { put("schnittPosition", it.name) }
                                }
                                schichtenArray.put(sObj)
                            }
                            put("schichten", schichtenArray)

                            val warnungenArray = JSONArray()
                            for (w in snap.warnungen) {
                                warnungenArray.put(JSONObject().put("text", w.text))
                            }
                            put("warnungen", warnungenArray)
                        }
                        put("snapshot", snapObj)
                        }
                    }
                }
                jsonArray.put(obj)
            }

            val atomicFile = AtomicFile(getFile())
            val stream = atomicFile.startWrite()
            try {
                stream.write(jsonArray.toString().toByteArray(Charsets.UTF_8))
                atomicFile.finishWrite(stream)
                originalObjekte.clear()
                for (i in 0 until jsonArray.length()) {
                    val obj = jsonArray.getJSONObject(i)
                    originalObjekte[obj.getString("id")] = obj.toString()
                }
                true
            } catch (e: Exception) {
                atomicFile.failWrite(stream)
                false
            }
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun speichereProjekt(name: String, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): SaveResult {
        init()
        if (loadError != null) return SaveResult.ERROR
        try {
            if (projekte.none { it.eingabe == eingabe }) {
                val datumStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.GERMANY).format(Date())
                val newProjekt = BerechnungsProjekt(name = name, datum = datumStr, eingabe = eingabe, ergebnisSnapshot = ergebnis)
                projekte.add(0, newProjekt)
                val success = speichereAufFestplatte()
                if (!success) {
                    projekte.remove(newProjekt)
                    return SaveResult.ERROR
                }
                return SaveResult.SUCCESS
            } else {
                return SaveResult.DUPLICATE
            }
        } catch (_: Exception) {
            return SaveResult.ERROR
        }
    }

    fun aktualisiereProjekt(id: String, name: String, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): SaveResult {
        init()
        if (loadError != null || name.isBlank()) return SaveResult.ERROR
        val index = projekte.indexOfFirst { it.id == id }
        if (index < 0) return SaveResult.ERROR
        if (projekte.any { it.id != id && it.eingabe == eingabe }) return SaveResult.DUPLICATE
        val original = projekte[index]
        projekte[index] = original.copy(name = name.trim(), eingabe = eingabe, ergebnisSnapshot = ergebnis)
        return if (speichereAufFestplatte()) SaveResult.SUCCESS else {
            projekte[index] = original
            SaveResult.ERROR
        }
    }

    fun loescheProjekt(projekt: BerechnungsProjekt): SaveResult {
        init()
        if (loadError != null) return SaveResult.ERROR
        try {
            val index = projekte.indexOf(projekt)
            if (index != -1) {
                projekte.removeAt(index)
                val success = speichereAufFestplatte()
                if (!success) {
                    projekte.add(index, projekt)
                    return SaveResult.ERROR
                }
                return SaveResult.SUCCESS
            }
            return SaveResult.ERROR
        } catch (_: Exception) {
            return SaveResult.ERROR
        }
    }

    fun benenneProjektUm(id: String, neuerName: String): SaveResult {
        init()
        if (loadError != null) return SaveResult.ERROR
        try {
            val index = projekte.indexOfFirst { it.id == id }
            if (index != -1 && neuerName.isNotBlank()) {
                val oldProjekt = projekte[index]
                val updated = oldProjekt.copy(name = neuerName.trim())
                projekte[index] = updated
                val success = speichereAufFestplatte()
                if (!success) {
                    projekte[index] = oldProjekt
                    return SaveResult.ERROR
                }
                return SaveResult.SUCCESS
            }
            return SaveResult.ERROR
        } catch (_: Exception) {
            return SaveResult.ERROR
        }
    }

    /**
     * Wrapper fuer den Datei-Export: Das Array entspricht exakt der
     * internen Datei (inkl. unbekannter Felder), dazu Metadaten.
     * null, wenn gerade kein sicherer Stand exportierbar ist.
     */
    fun backupJson(): String? {
        init()
        if (loadError != null) return null
        return try {
            val file = getFile()
            val array = if (file.isFile) JSONArray(file.readText(Charsets.UTF_8)) else JSONArray()
            leseProjekte(array.toString()) // vollstaendig pruefen, bevor exportiert wird
            JSONObject().apply {
                put("format", "MauerWerk-Projektbackup")
                put("version", 1)
                put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.GERMANY).format(Date()))
                put("projekte", array)
            }.toString(2)
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBackup(jsonText: String): Pair<List<BerechnungsProjekt>, Map<String, String>> {
        val text = jsonText.trimStart('\uFEFF').trim()
        require(text.isNotEmpty()) { "Leeres Backup" }
        val arrayString = if (text.startsWith("[")) {
            // Auch das reine interne Format (JSONArray) wird als Backup akzeptiert.
            text
        } else {
            val obj = JSONObject(text)
            require(obj.optString("format") == "MauerWerk-Projektbackup") { "Unbekanntes Backup-Format" }
            require(obj.optInt("version", 0) == 1) { "Unbekannte Backup-Version" }
            obj.getJSONArray("projekte").toString()
        }
        val geparst = leseProjekte(arrayString)
        require(geparst.first.isNotEmpty()) { "Backup ohne Projekte" }
        return geparst
    }

    /** Zaehlt fuer den Import-Dialog, ohne etwas zu veraendern. */
    fun backupVorschau(jsonText: String): BackupVorschau? {
        init()
        if (loadError != null) return null
        return try {
            val (importierte, _) = parseBackup(jsonText)
            val vorhandeneIds = projekte.map { it.id }.toSet()
            val neu = importierte.count { it.id !in vorhandeneIds }
            BackupVorschau(
                gesamt = importierte.size,
                neueProjekte = neu,
                bereitsVorhanden = importierte.size - neu,
                ohneSnapshot = importierte.count { it.ergebnisSnapshot == null }
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Uebernimmt ein Backup. Bei ersetzen=true wird die aktuelle Liste
     * durch das Backup ersetzt, nachdem der vorherige Stand intern
     * archiviert wurde (rueckholbar ueber die Sicherungsauswahl).
     * Sonst (Zusammenfuehren) werden fehlende Projekte hinzugefuegt und
     * vorhandene auf den Backup-Stand aktualisiert; nur lokal vorhandene
     * Projekte bleiben erhalten.
     */
    fun importiereBackup(jsonText: String, ersetzen: Boolean): BackupImportErgebnis {
        init()
        if (loadError != null) return BackupImportErgebnis(false, 0, 0)
        val (importierte, originalImportiert) = try {
            parseBackup(jsonText)
        } catch (_: Exception) {
            return BackupImportErgebnis(false, 0, 0)
        }
        val alteProjekte = projekte.toList()
        val alteOriginale = originalObjekte.toMap()
        fun rollback() {
            projekte.clear()
            projekte.addAll(alteProjekte)
            originalObjekte.clear()
            originalObjekte.putAll(alteOriginale)
        }
        return try {
            if (ersetzen) {
                sichereKandidaten()
                projekte.clear()
                projekte.addAll(importierte)
                originalObjekte.clear()
                originalObjekte.putAll(originalImportiert)
                if (!speichereAufFestplatte()) {
                    rollback()
                    BackupImportErgebnis(false, 0, 0)
                } else {
                    BackupImportErgebnis(true, importierte.size, 0)
                }
            } else {
                // Zusammenfuehren: Fehlende Projekte werden hinzugefuegt,
                // vorhandene mit gleicher ID auf den Backup-Stand gesetzt
                // (z. B. eine Umbenennung wird zurueckgesetzt), nur lokal
                // vorhandene Projekte bleiben erhalten. Vorher wird der
                // aktuelle Stand intern archiviert.
                val brauchtAenderung = importierte.any { projekt ->
                    val index = projekte.indexOfFirst { it.id == projekt.id }
                    index < 0 || projekte[index] != projekt
                }
                if (brauchtAenderung) {
                    sichereKandidaten()
                }
                var uebernommen = 0
                var uebersprungen = 0
                for (projekt in importierte) {
                    val index = projekte.indexOfFirst { it.id == projekt.id }
                    if (index < 0) {
                        projekte.add(projekt)
                        originalImportiert[projekt.id]?.let { originalObjekte[projekt.id] = it }
                        uebernommen++
                    } else if (projekte[index] != projekt) {
                        projekte[index] = projekt
                        originalImportiert[projekt.id]?.let { originalObjekte[projekt.id] = it }
                        uebernommen++
                    } else {
                        uebersprungen++
                    }
                }
                if (uebernommen == 0) {
                    BackupImportErgebnis(true, 0, uebersprungen)
                } else if (!speichereAufFestplatte()) {
                    rollback()
                    BackupImportErgebnis(false, 0, 0)
                } else {
                    BackupImportErgebnis(true, uebernommen, uebersprungen)
                }
            }
        } catch (_: Exception) {
            rollback()
            BackupImportErgebnis(false, 0, 0)
        }
    }
}

object ProjektRepository {
    private var engine: ProjektRepositoryStore? = null
    private val mutex = Mutex()
    var projekte: List<BerechnungsProjekt> by mutableStateOf(emptyList())
        private set
    var loadError: String? by mutableStateOf(null)
        private set
    var isLoaded: Boolean by mutableStateOf(false)
        private set

    // Jede Operation einschließlich Veröffentlichung wird serialisiert und
    // nach Beginn nicht durch Navigation abgebrochen. UI-State nur auf Main.
    private suspend fun <T> ausfuehren(context: Context, block: (ProjektRepositoryStore) -> T): T =
        withContext(NonCancellable) {
            mutex.withLock {
                val (result, snapshot, error) = withContext(Dispatchers.IO) {
                    val store = engine ?: ProjektRepositoryStore(context.applicationContext.filesDir).also { engine = it }
                    store.init()
                    Triple(block(store), store.projekte.toList(), store.loadError)
                }
                withContext(Dispatchers.Main) {
                    projekte = snapshot
                    loadError = error
                    isLoaded = true
                }
                result
            }
        }

    suspend fun init(context: Context) { ausfuehren(context) { Unit } }
    fun findeProjekt(id: String?): BerechnungsProjekt? = projekte.firstOrNull { it.id == id }
    suspend fun speichereProjekt(context: Context, name: String, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): SaveResult =
        ausfuehren(context) { it.speichereProjekt(name, eingabe, ergebnis) }
    suspend fun aktualisiereProjekt(context: Context, id: String, name: String, eingabe: BerechnungsEingabe, ergebnis: BerechnungsErgebnis): SaveResult =
        ausfuehren(context) { it.aktualisiereProjekt(id, name, eingabe, ergebnis) }
    suspend fun sicherungskandidaten(context: Context): List<SicherungsKandidat> = ausfuehren(context) { it.sicherungskandidaten() }
    suspend fun stelleSicherungWiederHer(context: Context, kandidat: SicherungsKandidat): Boolean =
        ausfuehren(context) { it.stelleSicherungWiederHer(kandidat) }
    suspend fun loescheArchivkopie(context: Context, kandidat: SicherungsKandidat): Boolean =
        ausfuehren(context) { it.loescheArchivkopie(kandidat) }
    suspend fun loescheProjekt(context: Context, projekt: BerechnungsProjekt): SaveResult =
        ausfuehren(context) { it.loescheProjekt(projekt) }
    suspend fun benenneProjektUm(context: Context, id: String, neuerName: String): SaveResult =
        ausfuehren(context) { it.benenneProjektUm(id, neuerName) }
    suspend fun backupJson(context: Context): String? =
        ausfuehren(context) { it.backupJson() }
    suspend fun backupVorschau(context: Context, jsonText: String): BackupVorschau? =
        ausfuehren(context) { it.backupVorschau(jsonText) }
    suspend fun importiereBackup(context: Context, jsonText: String, ersetzen: Boolean): BackupImportErgebnis =
        ausfuehren(context) { it.importiereBackup(jsonText, ersetzen) }
}
