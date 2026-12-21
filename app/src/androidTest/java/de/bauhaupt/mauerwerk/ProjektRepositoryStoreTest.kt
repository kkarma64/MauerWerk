package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreTest {

    @Test
    fun test_projekt_repository_store_write_lock_on_load_error() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val projectFile = File(tempDir, "mauerwerk_projekte.json")

        try {
            // 1. Write invalid JSON to simulate load error
            projectFile.writeText("INVALID_CORRUPTED_JSON_CONTENT{{{")
            val originalBytes = projectFile.readBytes()

            val store = ProjektRepositoryStore(tempDir)
            store.init()

            // Verify loadError is present
            assertNotNull("loadError must not be null when loading corrupted JSON", store.loadError)

            // Add a test project directly in-memory to test rename/delete locking
            val dummyEingabe = BerechnungsEingabe(
                wandstaerkeMm = 240,
                format = SteinFormat.DREI_DF,
                hoehenart = Hoehenart.OEFFNUNG,
                zielhoeheMm = 1250,
                mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
                obereFugeMm = 12
            )
            val dummyErgebnis = SchichtBerechnung.berechne(dummyEingabe)
            val existingProject = BerechnungsProjekt(name = "Existing", datum = "01.01.2026", eingabe = dummyEingabe, ergebnisSnapshot = dummyErgebnis)
            store.projekte.add(existingProject)
            val expectedProjects = store.projekte.toList()

            // 2. Test speichereAufFestplatte with loadError != null
            val savePlatteResult = store.speichereAufFestplatte()
            assertFalse("speichereAufFestplatte must return false when loadError != null", savePlatteResult)
            assertEquals(expectedProjects, store.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // 3. Test speichereProjekt with new non-duplicate input
            val newEingabe = BerechnungsEingabe(
                wandstaerkeMm = 175,
                format = SteinFormat.DREI_DF,
                hoehenart = Hoehenart.BRUESTUNG,
                zielhoeheMm = 1000,
                mauerwerksart = Mauerwerksart.SICHTMAUERWERK,
                obereFugeMm = 0
            )
            val newErgebnis = SchichtBerechnung.berechne(newEingabe)
            val saveResult = store.speichereProjekt("New Project", newEingabe, newErgebnis)
            assertEquals("speichereProjekt must return SaveResult.ERROR when loadError != null", SaveResult.ERROR, saveResult)
            assertEquals(expectedProjects, store.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // 4. Test benenneProjektUm
            val renameResult = store.benenneProjektUm(existingProject.id, "New Name")
            assertEquals("benenneProjektUm must return SaveResult.ERROR when loadError != null", SaveResult.ERROR, renameResult)
            assertEquals(expectedProjects, store.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // 5. Test loescheProjekt
            val deleteResult = store.loescheProjekt(existingProject)
            assertEquals("loescheProjekt must return SaveResult.ERROR when loadError != null", SaveResult.ERROR, deleteResult)
            assertEquals(expectedProjects, store.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // 6. Test with a fresh store instance without prior init() call
            val freshStore = ProjektRepositoryStore(tempDir)
            assertFalse("Fresh store should have isLoaded == false before call", freshStore.isLoaded)
            assertTrue("Fresh store projekte should be empty before call", freshStore.projekte.isEmpty())

            val freshSaveResult = freshStore.speichereProjekt("Fresh", newEingabe, newErgebnis)
            assertEquals("Fresh store speichereProjekt must return SaveResult.ERROR when loadError != null", SaveResult.ERROR, freshSaveResult)
            assertTrue("Fresh store projekte should remain empty", freshStore.projekte.isEmpty())
            assertTrue("Fresh store should have isLoaded == true after calling init via speichereProjekt", freshStore.isLoaded)
            assertNotNull("Fresh store should have loadError != null", freshStore.loadError)
            assertArrayEquals(originalBytes, projectFile.readBytes())

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
