package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektBackupTest {

    private fun neuerOrdner(): File {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "test_backup_${UUID.randomUUID()}")
        check(dir.mkdir())
        return dir
    }

    private fun eingabe(wandMm: Int, zielMm: Int) = BerechnungsEingabe(
        wandstaerkeMm = wandMm,
        format = SteinFormat.DREI_DF,
        hoehenart = Hoehenart.OEFFNUNG,
        zielhoeheMm = zielMm,
        mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
        obereFugeMm = 12
    )

    private fun storeMitProjekt(dir: File, name: String, wandMm: Int, zielMm: Int): ProjektRepositoryStore {
        val store = ProjektRepositoryStore(dir)
        store.init()
        val e = eingabe(wandMm, zielMm)
        val result = store.speichereProjekt(name, e, SchichtBerechnung.berechne(e))
        assertEquals(SaveResult.SUCCESS, result)
        return store
    }

    @Test
    fun exportUndWiederherstellenInFrischesVerzeichnis() {
        val dirA = neuerOrdner()
        val dirB = neuerOrdner()
        try {
            val storeA = storeMitProjekt(dirA, "Backup-Test", 240, 1250)
            val original = storeA.projekte.single()

            val backup = storeA.backupJson()
            assertNotNull(backup)
            assertTrue(backup!!.contains("MauerWerk-Projektbackup"))
            assertTrue(backup.contains(original.id))
            assertTrue(backup.contains("Backup-Test"))

            val storeB = ProjektRepositoryStore(dirB)
            storeB.init()
            val vorschau = storeB.backupVorschau(backup)
            assertNotNull(vorschau)
            assertEquals(1, vorschau!!.gesamt)
            assertEquals(1, vorschau.neueProjekte)
            assertEquals(0, vorschau.bereitsVorhanden)

            val ergebnis = storeB.importiereBackup(backup, ersetzen = false)
            assertTrue(ergebnis.erfolgreich)
            assertEquals(1, ergebnis.importiert)
            assertEquals(0, ergebnis.uebersprungen)
            val wiederhergestellt = storeB.projekte.single()
            assertEquals(original.id, wiederhergestellt.id)
            assertEquals("Backup-Test", wiederhergestellt.name)
            assertNotNull(wiederhergestellt.ergebnisSnapshot)
            assertTrue(File(dirB, "mauerwerk_projekte.json").isFile)
        } finally {
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }

    @Test
    fun zusammenfuehrenAktualisiertGleicheIdUndBehaeltLokaleProjekte() {
        val dirA = neuerOrdner()
        val dirB = neuerOrdner()
        try {
            val storeA = storeMitProjekt(dirA, "Projekt A", 240, 1250)
            val backup = storeA.backupJson()!!
            val idA = storeA.projekte.single().id

            val storeB = ProjektRepositoryStore(dirB)
            storeB.init()
            assertTrue(storeB.importiereBackup(backup, false).erfolgreich)
            assertEquals(1, storeB.projekte.size)

            // Oertlich umbenennen und ein nur lokales Projekt hinzufuegen:
            // Zusammenfuehren setzt die Umbenennung auf den Backup-Stand
            // zurueck und behaelt das lokale Projekt.
            assertEquals(SaveResult.SUCCESS, storeB.benenneProjektUm(idA, "Umbenannt"))
            val lokalEingabe = eingabe(365, 2030)
            assertEquals(
                SaveResult.SUCCESS,
                storeB.speichereProjekt("Nur lokal", lokalEingabe, SchichtBerechnung.berechne(lokalEingabe))
            )
            assertEquals(2, storeB.projekte.size)

            val zusammengefuert = storeB.importiereBackup(backup, false)
            assertTrue(zusammengefuehrt.erfolgreich)
            assertEquals(1, zusammengefuert.importiert)
            assertEquals(0, zusammengefuert.uebersprungen)
            assertEquals(2, storeB.projekte.size)
            assertEquals("Projekt A", storeB.projekte.first { it.id == idA }.name)
            assertTrue(storeB.projekte.any { it.name == "Nur lokal" })

            // Der Stand vor dem Zusammenfuehren wurde intern archiviert.
            assertTrue(storeB.sicherungskandidaten().any {
                it.id.startsWith("mauerwerk_recovery/") && it.anzahlProjekte == 2
            })

            // Erneut zusammenfuehren: Inhalt ist jetzt identisch.
            val erneut = storeB.importiereBackup(backup, false)
            assertTrue(erneut.erfolgreich)
            assertEquals(0, erneut.importiert)
            assertEquals(1, erneut.uebersprungen)
            assertEquals(2, storeB.projekte.size)
        } finally {
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }

    @Test
    fun ersetzenArchiviertVorigenStand() {
        val dirA = neuerOrdner()
        val dirB = neuerOrdner()
        try {
            val storeA = storeMitProjekt(dirA, "Aus Backup", 240, 1250)
            val backup = storeA.backupJson()!!

            val storeB = storeMitProjekt(dirB, "Lokales Projekt", 365, 2030)
            val lokalId = storeB.projekte.single().id

            val ergebnis = storeB.importiereBackup(backup, ersetzen = true)
            assertTrue(ergebnis.erfolgreich)
            assertEquals(1, ergebnis.importiert)
            assertEquals(1, storeB.projekte.size)
            assertEquals("Aus Backup", storeB.projekte.single().name)
            assertNotEquals(lokalId, storeB.projekte.single().id)

            // Der vorherige Stand liegt als wiederherstellbarer Kandidat im Archiv.
            val kandidaten = storeB.sicherungskandidaten()
            assertTrue(kandidaten.any { it.id.startsWith("mauerwerk_recovery/") && it.anzahlProjekte == 1 })
        } finally {
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }

    @Test
    fun plainArrayBackupWirdAkzeptiert() {
        val dirA = neuerOrdner()
        val dirB = neuerOrdner()
        try {
            val storeA = storeMitProjekt(dirA, "Plain", 240, 1250)
            val plain = File(dirA, "mauerwerk_projekte.json").readText()

            val storeB = ProjektRepositoryStore(dirB)
            storeB.init()
            val ergebnis = storeB.importiereBackup(plain, ersetzen = false)
            assertTrue(ergebnis.erfolgreich)
            assertEquals("Plain", storeB.projekte.single().name)
        } finally {
            dirA.deleteRecursively()
            dirB.deleteRecursively()
        }
    }

    @Test
    fun ungueltigesBackupWirdAbgelehntOhneAenderung() {
        val dir = neuerOrdner()
        try {
            val store = storeMitProjekt(dir, "Bleibt", 240, 1250)
            val invalide = listOf(
                "kein json",
                """{"format":"Fremdformat","version":1,"projekte":[]}""",
                """{"format":"MauerWerk-Projektbackup","version":2,"projekte":[]}""",
                "[]",
                """[{"id":"x","name":"Kaputt","datum":"01.01.2026","eingabe":{"wandstaerkeMm":240,"format":"??","hoehenart":"OEFFNUNG","zielhoeheMm":1250,"mauerwerksart":"HINTERMAUERWERK"}}]"""
            )
            for (text in invalide) {
                assertNull(store.backupVorschau(text))
                val ergebnis = store.importiereBackup(text, ersetzen = true)
                assertFalse(ergebnis.erfolgreich)
                assertEquals(1, store.projekte.size)
                assertEquals("Bleibt", store.projekte.single().name)
            }
        } finally {
            dir.deleteRecursively()
        }
    }
}
