package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreDuplicateAndEditTest {

    @Test
    fun test_duplicate_and_modified_edit() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val projectFile = File(tempDir, "mauerwerk_projekte.json")

        try {
            val store1 = ProjektRepositoryStore(tempDir)
            val eingabe1 = BerechnungsEingabe(
                wandstaerkeMm = 240,
                format = SteinFormat.DREI_DF,
                hoehenart = Hoehenart.OEFFNUNG,
                zielhoeheMm = 1250,
                mauerwerksart = Mauerwerksart.HINTERMAUERWERK,
                obereFugeMm = 12
            )
            val ergebnis1 = SchichtBerechnung.berechne(eingabe1)

            // 1. Save initial project with snapshot
            val save1 = store1.speichereProjekt("Original Project", eingabe1, ergebnis1)
            assertEquals(SaveResult.SUCCESS, save1)
            assertEquals(1, store1.projekte.size)
            val originalProjekt = store1.projekte.first()
            val originalBytes = projectFile.readBytes()

            // Create an independent expected copy and use listOf(expectedOriginalCopy)
            val expectedOriginalCopy = originalProjekt.copy()
            val expectedListBeforeDuplicate = listOf(expectedOriginalCopy)

            // 2. Attempt duplicate save with same input
            val duplicateSave = store1.speichereProjekt("Duplicate Project", eingabe1, ergebnis1)
            assertEquals(SaveResult.DUPLICATE, duplicateSave)
            assertEquals(expectedListBeforeDuplicate, store1.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // 3. Save modified input with appropriate snapshot
            val eingabe2 = BerechnungsEingabe(
                wandstaerkeMm = 175,
                format = SteinFormat.DREI_DF,
                hoehenart = Hoehenart.BRUESTUNG,
                zielhoeheMm = 1000,
                mauerwerksart = Mauerwerksart.SICHTMAUERWERK,
                obereFugeMm = 0
            )
            val ergebnis2 = SchichtBerechnung.berechne(eingabe2)

            val save2 = store1.speichereProjekt("Modified Project", eingabe2, ergebnis2)
            assertEquals(SaveResult.SUCCESS, save2)
            assertEquals(2, store1.projekte.size)

            val newProjekt = store1.projekte.first { it.name == "Modified Project" }
            assertNotEquals(expectedOriginalCopy.id, newProjekt.id)

            // Verify original copy still matches store's original project
            val storedOriginal = store1.projekte.first { it.id == expectedOriginalCopy.id }
            assertEquals(expectedOriginalCopy, storedOriginal)

            // 4. Load a new store instance and verify both full projects against independent expected values
            val store2 = ProjektRepositoryStore(tempDir)
            store2.init()

            assertNull(store2.loadError)
            assertEquals(2, store2.projekte.size)
            val reloadedOriginal = store2.projekte.first { it.id == expectedOriginalCopy.id }
            val reloadedNew = store2.projekte.first { it.id == newProjekt.id }

            assertEquals(expectedOriginalCopy, reloadedOriginal)
            assertEquals(newProjekt, reloadedNew)
            assertEquals(eingabe2, reloadedNew.eingabe)
            assertEquals(ergebnis2, reloadedNew.ergebnisSnapshot)

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
