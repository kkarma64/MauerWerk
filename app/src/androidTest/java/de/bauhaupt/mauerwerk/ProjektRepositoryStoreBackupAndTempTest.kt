package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryStoreBackupAndTempTest {

    @Test
    fun test_only_bak_exists() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val bakFile = File(tempDir, "mauerwerk_projekte.json.bak")

        try {
            bakFile.writeText("SOME_BAK_CONTENT")
            val originalBytes = bakFile.readBytes()

            val store = ProjektRepositoryStore(tempDir)
            store.init()

            assertNotNull("loadError must be set when main file is missing but .bak exists", store.loadError)
            
            // Verify write lock
            val saveResult = store.speichereProjekt("Test", BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12), SchichtBerechnung.berechne(BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12)))
            assertEquals(SaveResult.ERROR, saveResult)
            assertArrayEquals(originalBytes, bakFile.readBytes())

        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun test_only_tmp_exists() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val tmpFile = File(tempDir, "mauerwerk_projekte.json.tmp")

        try {
            tmpFile.writeText("SOME_TMP_CONTENT")
            val originalBytes = tmpFile.readBytes()

            val store = ProjektRepositoryStore(tempDir)
            store.init()

            assertNotNull("loadError must be set when main file is missing but .tmp exists", store.loadError)
            
            // Verify write lock
            val saveResult = store.speichereProjekt("Test", BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12), SchichtBerechnung.berechne(BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12)))
            assertEquals(SaveResult.ERROR, saveResult)
            assertArrayEquals(originalBytes, tmpFile.readBytes())

        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun test_none_exist() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "test_repo_${UUID.randomUUID()}")
        check(tempDir.mkdir())

        try {
            val store = ProjektRepositoryStore(tempDir)
            store.init()

            assertNull("loadError must be null when none of the files exist", store.loadError)
            assertTrue("projekte must be empty when none of the files exist", store.projekte.isEmpty())

        } finally {
            tempDir.deleteRecursively()
        }
    }
}
