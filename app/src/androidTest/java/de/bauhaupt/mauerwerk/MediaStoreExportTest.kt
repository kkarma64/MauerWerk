package de.bauhaupt.mauerwerk

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class MediaStoreExportTest {

    private data class TestResult(
        val collectionName: String,
        val mimeType: String,
        val fileName: String,
        val success: Boolean,
        val error: String? = null,
        val cleanedUp: Boolean = false
    )

    @Test
    fun test_mediastore_downloads_and_files_collections() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            Log.i("MediaStoreTest", "API < 29 skipped")
            return
        }

        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val resolver = context.contentResolver
        val testFolder = "TestFolder_${UUID.randomUUID().toString().take(8)}"
        val expectedRelativePath = "${Environment.DIRECTORY_DOCUMENTS}/MauerWerk/$testFolder/"

        val collections = listOf(
            "Downloads" to MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            "Files" to MediaStore.Files.getContentUri("external")
        )

        val testCases = listOf(
            "application/pdf" to "doc_${UUID.randomUUID().toString().take(6)}.pdf",
            "text/csv" to "list_${UUID.randomUUID().toString().take(6)}.csv",
            "image/svg+xml" to "sketch_${UUID.randomUUID().toString().take(6)}.svg"
        )

        val results = mutableListOf<TestResult>()

        for ((colName, collectionUri) in collections) {
            for ((mimeType, fileName) in testCases) {
                var success = false
                var errorMsg: String? = null
                var cleaned = false
                var uri: Uri? = null

                try {
                    val contentBytes = "Test content for $fileName at ${System.currentTimeMillis()}".toByteArray(Charsets.UTF_8)
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                        put(MediaStore.MediaColumns.RELATIVE_PATH, expectedRelativePath)
                        put(MediaStore.MediaColumns.IS_PENDING, 1)
                    }

                    uri = resolver.insert(collectionUri, values)
                    if (uri == null) {
                        throw RuntimeException("URI null for $colName / $fileName")
                    }

                    val pfd = resolver.openFileDescriptor(uri, "w")
                    if (pfd == null) {
                        throw RuntimeException("ParcelFileDescriptor null for $fileName")
                    }
                    pfd.use { parcelFileDescriptor ->
                        android.os.ParcelFileDescriptor.AutoCloseOutputStream(parcelFileDescriptor).use { stream ->
                            stream.write(contentBytes)
                        }
                    }

                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    val updateRows = resolver.update(uri, values, null, null)
                    if (updateRows <= 0) {
                        throw RuntimeException("Update IS_PENDING failed for $fileName")
                    }

                    val readBytes = resolver.openInputStream(uri)?.use { inputStream ->
                        inputStream.readBytes()
                    }
                    if (readBytes == null) {
                        throw RuntimeException("InputStream null for $fileName")
                    }
                    assertArrayEquals(contentBytes, readBytes)

                    val cursor = resolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)
                    if (cursor == null) {
                        throw RuntimeException("Cursor null for $fileName")
                    }
                    cursor.use {
                        if (!it.moveToFirst()) {
                            throw RuntimeException("Cursor empty for $fileName")
                        }
                        val dbPath = it.getString(0)
                        val dbName = it.getString(1)
                        assertEquals(fileName, dbName)
                        assertEquals(expectedRelativePath, dbPath)
                    }

                    success = true
                } catch (e: Exception) {
                    errorMsg = e.localizedMessage ?: e.javaClass.simpleName
                    e.printStackTrace()
                } finally {
                    if (uri != null) {
                        try {
                            val deleted = resolver.delete(uri, null, null)
                            cleaned = deleted > 0
                        } catch (ex: Exception) {
                            cleaned = false
                            ex.printStackTrace()
                        }
                    }
                }

                results.add(TestResult(colName, mimeType, fileName, success, errorMsg, cleaned))
            }
        }

        for (res in results) {
            Log.i("MediaStoreTestResult", "Collection: ${res.collectionName}, Type: ${res.mimeType}, File: ${res.fileName} -> Success: ${res.success}, Error: ${res.error}, CleanedUp: ${res.cleanedUp}")
        }

        val filesSuccess = results.filter { it.collectionName == "Files" }
        for (res in filesSuccess) {
            assertTrue("Test failed for Files / ${res.fileName}: ${res.error}", res.success)
            assertTrue("Cleanup failed for Files / ${res.fileName}", res.cleanedUp)
        }
    }
}
