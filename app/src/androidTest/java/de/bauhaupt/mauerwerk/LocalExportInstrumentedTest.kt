package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LocalExportInstrumentedTest {

    @Test
    fun test_local_export_legacy_conflict_and_partial_success() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val tempDir = File(context.cacheDir, "export-test-${UUID.randomUUID()}")
        check(tempDir.mkdir())

        val sourceDir = File(context.cacheDir, "source_${UUID.randomUUID()}")
        check(sourceDir.mkdir())

        try {
            val sourceFile1 = File(sourceDir, "Report.pdf")
            sourceFile1.writeText("New Report Content")

            val sourceFile2 = File(sourceDir, "List.csv")
            sourceFile2.writeText("Valid CSV Content")

            val existingInTarget = File(tempDir, "Report.pdf")
            existingInTarget.writeText("Protected Existing Content")
            val protectedBytes = existingInTarget.readBytes()

            val nonExistentSource = File(sourceDir, "Missing.pdf")

            val filesToSave = listOf(sourceFile1, sourceFile2, nonExistentSource)
            val successful = mutableListOf<String>()
            val failed = mutableListOf<String>()

            speichereDateienLokalLegacy(tempDir, filesToSave, successful, failed)

            assertEquals(2, successful.size)
            assertTrue(successful.contains("Report (1).pdf"))
            assertTrue(successful.contains("List.csv"))

            assertEquals(1, failed.size)
            assertEquals("Missing.pdf", failed.first())

            // Verify existing file content is untouched (protected)
            assertArrayEquals(protectedBytes, existingInTarget.readBytes())

            // Verify newly created conflicting file has correct new content
            val newFile = File(tempDir, "Report (1).pdf")
            assertTrue(newFile.exists())
            assertEquals("New Report Content", newFile.readText())

        } finally {
            tempDir.deleteRecursively()
            sourceDir.deleteRecursively()
        }
    }
}
