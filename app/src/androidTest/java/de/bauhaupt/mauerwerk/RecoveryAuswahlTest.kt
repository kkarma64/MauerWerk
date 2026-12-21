package de.bauhaupt.mauerwerk

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RecoveryAuswahlTest {
    private val eingabe = BerechnungsEingabe(175, SteinFormat.DREI_DF, Hoehenart.BRUESTUNG, 1250, Mauerwerksart.SICHTMAUERWERK)
    private fun dir() = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "recovery_${UUID.randomUUID()}").apply { check(mkdir()) }

    @Test fun auswahlIstExplizitUndAenderungWirdAbgewiesen() {
        val dir = dir()
        try {
            val s = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, s.speichereProjekt("Alt", eingabe, SchichtBerechnung.berechne(eingabe)))
            val file = File(dir, "mauerwerk_projekte.json")
            val alt = file.readText()
            File(dir, "mauerwerk_projekte.json.bak").writeText(alt)
            val s2 = ProjektRepositoryStore(dir); s2.init()
            assertNotNull(s2.loadError)
            val kandidat = s2.sicherungskandidaten().first { it.id.endsWith(".bak") && !it.id.contains('/') }
            File(dir, kandidat.id).writeText("[]")
            assertFalse(s2.stelleSicherungWiederHer(kandidat))
            assertEquals(alt, file.readText())
            File(dir, kandidat.id).writeText(alt)
            val neu = s2.sicherungskandidaten().first { it.id == kandidat.id }
            assertTrue(s2.stelleSicherungWiederHer(neu))
            assertEquals("Alt", s2.projekte.single().name)
        } finally { dir.deleteRecursively() }
    }

    @Test fun nurArchivDuplikatKannGeloeschtWerden() {
        val dir = dir()
        try {
            val s = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, s.speichereProjekt("A", eingabe, SchichtBerechnung.berechne(eingabe)))
            val file = File(dir, "mauerwerk_projekte.json")
            val archive = File(dir, "mauerwerk_recovery/archiv").apply { check(mkdirs()) }
            val kopie = File(archive, file.name); file.copyTo(kopie)
            val kandidat = s.sicherungskandidaten().first { it.id.startsWith("mauerwerk_recovery/") }
            assertTrue(s.loescheArchivkopie(kandidat)); assertTrue(file.exists())
            archive.mkdirs()
            kopie.writeText("einzigartig")
            val einzig = s.sicherungskandidaten().first { it.id.startsWith("mauerwerk_recovery/") }
            assertFalse(s.loescheArchivkopie(einzig)); assertTrue(kopie.exists())
            val hauptdatei = s.sicherungskandidaten().first { it.id == file.name }
            assertFalse(s.loescheArchivkopie(hauptdatei))
        } finally { dir.deleteRecursively() }
    }

    @Test fun unveraenderteSidecarsWerdenNichtImmerWiederArchiviert() {
        val dir = dir()
        try {
            val s = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, s.speichereProjekt("A", eingabe, SchichtBerechnung.berechne(eingabe)))
            val file = File(dir, "mauerwerk_projekte.json")
            File(dir, "mauerwerk_projekte.json.bak").writeText(file.readText())
            repeat(3) { ProjektRepositoryStore(dir).init() }
            val archive = File(dir, "mauerwerk_recovery").listFiles()?.filter { it.isDirectory }.orEmpty()
            assertEquals(1, archive.size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun normalisierteAltPositionBewahrtErweiterungsfelder() {
        val dir = dir()
        try {
            val e = eingabe.copy(zielhoeheMm = 1100, schnittPosition = SchnittPosition.UNTEN)
            val r = SchichtBerechnung.berechne(e); assertTrue(r.schnittStatus)
            val s = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, s.speichereProjekt("A", e, r))
            val file = File(dir, "mauerwerk_projekte.json")
            val array = JSONArray(file.readText()); val snap = array.getJSONObject(0).getJSONObject("snapshot")
            snap.put("schnittPosition", "OBEN"); snap.put("fremd", 42)
            snap.getJSONArray("schichten").getJSONObject(0).put("schnittPosition", "OBEN").put("erweiterung", 7)
            file.writeText(array.toString())
            val neu = ProjektRepositoryStore(dir); neu.init()
            assertEquals(SchnittPosition.UNTEN, neu.projekte.single().ergebnisSnapshot?.schnittPosition)
            assertEquals(SaveResult.SUCCESS, neu.benenneProjektUm(neu.projekte.single().id, "B"))
            val gespeichert = JSONArray(file.readText()).getJSONObject(0).getJSONObject("snapshot")
            assertEquals(42, gespeichert.getInt("fremd"))
            assertEquals(7, gespeichert.getJSONArray("schichten").getJSONObject(0).getInt("erweiterung"))
        } finally { dir.deleteRecursively() }
    }

    @Test fun unbekannteSnapshotVersionBleibtAlsRohdatenErhalten() {
        val dir = dir()
        try {
            val s = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, s.speichereProjekt("A", eingabe, SchichtBerechnung.berechne(eingabe)))
            val file = File(dir, "mauerwerk_projekte.json")
            val array = JSONArray(file.readText())
            val obj = array.getJSONObject(0); val snapshot = obj.getJSONObject("snapshot")
            snapshot.put("schemaVersion", 99); snapshot.put("neuesFeld", "wichtig")
            file.writeText(array.toString())
            val neu = ProjektRepositoryStore(dir); neu.init()
            assertNull(neu.projekte.single().ergebnisSnapshot)
            assertEquals(SaveResult.SUCCESS, neu.benenneProjektUm(neu.projekte.single().id, "B"))
            val gespeichert = JSONArray(file.readText()).getJSONObject(0).getJSONObject("snapshot")
            assertEquals(99, gespeichert.getInt("schemaVersion")); assertEquals("wichtig", gespeichert.getString("neuesFeld"))
        } finally { dir.deleteRecursively() }
    }
}
