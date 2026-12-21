package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreRenameAndDeleteTest {

    @Test
    fun test_rename_and_delete_multiple_projects() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        try {
            val store1 = ProjektRepositoryStore(tempDir)
            val eingabe1 = BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12)
            val eingabe2 = BerechnungsEingabe(115, SteinFormat.DF, Hoehenart.BRUESTUNG, 1000, Mauerwerksart.SICHTMAUERWERK, 0)
            val ergebnis1 = SchichtBerechnung.berechne(eingabe1)
            val ergebnis2 = SchichtBerechnung.berechne(eingabe2)

            assertEquals(SaveResult.SUCCESS, store1.speichereProjekt("Project A", eingabe1, ergebnis1))
            assertEquals(SaveResult.SUCCESS, store1.speichereProjekt("Project B", eingabe2, ergebnis2))
            assertEquals(2, store1.projekte.size)

            val projA = store1.projekte.first { it.name == "Project A" }
            val projB = store1.projekte.first { it.name == "Project B" }

            // Independent backups of full project states before operations
            val backupA = projA.copy()
            val backupB = projB.copy()

            // 1. Rename Project A
            val renameResult = store1.benenneProjektUm(projA.id, "Renamed Project A")
            assertEquals(SaveResult.SUCCESS, renameResult)

            val afterRenameA = store1.projekte.first { it.id == projA.id }
            val afterRenameB = store1.projekte.first { it.id == projB.id }

            assertEquals("Renamed Project A", afterRenameA.name)
            assertEquals(backupA.copy(name = "Renamed Project A"), afterRenameA)
            assertEquals(backupB, afterRenameB) // B is completely unchanged

            // 2. Delete Project B
            val deleteResult = store1.loescheProjekt(afterRenameB)
            assertEquals(SaveResult.SUCCESS, deleteResult)
            assertEquals(1, store1.projekte.size)
            val remainingProj = store1.projekte.first()
            assertEquals(backupA.copy(name = "Renamed Project A"), remainingProj)

            // 3. Reload store and verify final state against backupA.copy(name = "Renamed Project A")
            val store2 = ProjektRepositoryStore(tempDir)
            store2.init()

            assertNull(store2.loadError)
            assertEquals(1, store2.projekte.size)
            assertEquals(backupA.copy(name = "Renamed Project A"), store2.projekte.first())

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
