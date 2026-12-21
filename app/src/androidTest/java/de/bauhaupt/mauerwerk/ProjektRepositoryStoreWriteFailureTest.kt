package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreWriteFailureTest {

    @Test
    fun test_write_failure_and_retry() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val projectFile = File(tempDir, "mauerwerk_projekte.json")

        try {
            val store = ProjektRepositoryStore(tempDir)
            val eingabe1 = BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12)
            val ergebnis1 = SchichtBerechnung.berechne(eingabe1)

            // Save initial valid project
            assertEquals(SaveResult.SUCCESS, store.speichereProjekt("Initial", eingabe1, ergebnis1))
            val originalBytes = projectFile.readBytes()
            val listBeforeFailure = store.projekte.toList()

            // Induce write error by making directory unwriteable
            tempDir.setWritable(false)

            val eingabe2 = BerechnungsEingabe(115, SteinFormat.DF, Hoehenart.BRUESTUNG, 1000, Mauerwerksart.SICHTMAUERWERK, 0)
            val ergebnis2 = SchichtBerechnung.berechne(eingabe2)

            val failedSave = store.speichereProjekt("Failed Project", eingabe2, ergebnis2)
            assertEquals(SaveResult.ERROR, failedSave)
            // Verify state and list remain unchanged due to rollback
            assertEquals(listBeforeFailure, store.projekte.toList())
            assertArrayEquals(originalBytes, projectFile.readBytes())

            // Remove error cause (restore writability)
            tempDir.setWritable(true)

            // Retry save
            val retrySave = store.speichereProjekt("Retried Project", eingabe2, ergebnis2)
            assertEquals(SaveResult.SUCCESS, retrySave)
            assertEquals(2, store.projekte.size)

            // Reload and verify persistence
            val store2 = ProjektRepositoryStore(tempDir)
            store2.init()

            assertNull(store2.loadError)
            assertEquals(2, store2.projekte.size)
            assertEquals("Retried Project", store2.projekte.first().name)

        } finally {
            tempDir.setWritable(true)
            tempDir.deleteRecursively()
        }
    }
}
