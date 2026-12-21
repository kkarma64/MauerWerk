package de.bauhaupt.mauerwerk

import android.content.ContentUris
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MediaStoreLocalExportInstrumentedTest {

    @Test
    fun test_mediastore_local_export_conflict_and_partial_success() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val testUuid = UUID.randomUUID().toString()
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/MauerWerk/test_$testUuid"

        val sourceDir = File(context.cacheDir, "source_$testUuid").apply { mkdirs() }
        val createdUris = mutableListOf<android.net.Uri>()

        var testException: Throwable? = null

        try {
            val sourceFile1 = File(sourceDir, "ExportDoc.pdf")
            val originalContent = "Original PDF Content at ${System.currentTimeMillis()}".toByteArray(Charsets.UTF_8)
            sourceFile1.writeBytes(originalContent)

            val nonExistentSource = File(sourceDir, "MissingFile.csv")

            val collectionUri = MediaStore.Files.getContentUri("external")
            val preExistingName = "ExportDoc.pdf"
            val preExistingBytes = "Protected Existing Content".toByteArray(Charsets.UTF_8)

            val preValues = android.content.ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, preExistingName)
                put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$relativePath/")
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            val preUri = resolver.insert(collectionUri, preValues)
            assertNotNull(preUri)
            createdUris.add(preUri!!)

            resolver.openFileDescriptor(preUri, "w")?.use { pfd ->
                android.os.ParcelFileDescriptor.AutoCloseOutputStream(pfd).use { it.write(preExistingBytes) }
            }

            val successful = mutableListOf<String>()
            val failed = mutableListOf<String>()
            val filesToSave = listOf(sourceFile1, nonExistentSource)

            speichereDateienLokalMediaStore(
                context = context,
                files = filesToSave,
                relativePath = relativePath,
                successful = successful,
                failed = failed,
                onUriInserted = { uri -> createdUris.add(uri) }
            )

            assertEquals(1, successful.size)
            assertEquals("ExportDoc (1).pdf", successful.first())

            assertEquals(1, failed.size)
            assertEquals("MissingFile.csv", failed.first())

            val projection = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME)
            val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
            val selectionArgs = arrayOf("$relativePath/")
            val cursor = resolver.query(collectionUri, projection, selection, selectionArgs, null)
            assertNotNull(cursor)

            val foundNames = mutableMapOf<String, ByteArray>()
            cursor?.use {
                val idCol = it.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = it.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                while (it.moveToNext()) {
                    val id = it.getLong(idCol)
                    val name = it.getString(nameCol)
                    val uri = ContentUris.withAppendedId(collectionUri, id)
                    val bytes = resolver.openInputStream(uri)?.use { stream -> stream.readBytes() } ?: byteArrayOf()
                    foundNames[name] = bytes
                }
            }

            assertTrue(foundNames.containsKey("ExportDoc.pdf"))
            assertArrayEquals(preExistingBytes, foundNames["ExportDoc.pdf"])

            assertTrue(foundNames.containsKey("ExportDoc (1).pdf"))
            assertArrayEquals(originalContent, foundNames["ExportDoc (1).pdf"])

        } catch (t: Throwable) {
            testException = t
            throw t
        } finally {
            val cleanupErrors = mutableListOf<String>()

            // Clean up exclusively directly inserted and callback-tracked URIs (NO path-based delete query)
            for (uri in createdUris) {
                try {
                    val deleted = resolver.delete(uri, null, null)
                    if (deleted <= 0) {
                        var confirmedGone = false
                        try {
                            val c = resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)
                            if (c != null) {
                                c.use {
                                    if (!it.moveToFirst()) {
                                        confirmedGone = true
                                    }
                                }
                            }
                        } catch (_: Exception) {}

                        if (!confirmedGone) {
                            cleanupErrors.add("Failed to confirm cleanup of MediaStore URI: $uri")
                        }
                    }
                } catch (e: Exception) {
                    cleanupErrors.add("Exception during cleanup of URI $uri: ${e.localizedMessage}")
                }
            }

            val sourceCleaned = sourceDir.deleteRecursively()
            if (!sourceCleaned && sourceDir.exists()) {
                cleanupErrors.add("Failed to delete source test directory: ${sourceDir.absolutePath}")
            }

            if (cleanupErrors.isNotEmpty()) {
                val cleanupException = AssertionError("Cleanup errors encountered:\n" + cleanupErrors.joinToString("\n"))
                if (testException != null) {
                    testException.addSuppressed(cleanupException)
                } else {
                    throw cleanupException
                }
            }
        }
    }
}
