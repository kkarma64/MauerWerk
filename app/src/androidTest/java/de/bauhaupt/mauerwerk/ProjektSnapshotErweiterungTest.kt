package de.bauhaupt.mauerwerk

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.json.JSONArray
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjektSnapshotErweiterungTest {
    @Test fun unbekannteFelderBleibenBeiUmbenennungErhalten() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "repo_${UUID.randomUUID()}")
        check(dir.mkdir())
        try {
            val e = BerechnungsEingabe(175, SteinFormat.DREI_DF, Hoehenart.BRUESTUNG, 1250, Mauerwerksart.SICHTMAUERWERK)
            val store = ProjektRepositoryStore(dir)
            assertEquals(SaveResult.SUCCESS, store.speichereProjekt("Alt", e, SchichtBerechnung.berechne(e)))
            val file = File(dir, "mauerwerk_projekte.json")
            val data = JSONArray(file.readText())
            val snapshot = data.getJSONObject(0).getJSONObject("snapshot")
            snapshot.put("zukuenftigesFeld", 42)
            snapshot.getJSONArray("schichten").getJSONObject(0).put("zusatz", "erhalten")
            file.writeText(data.toString())
            val neu = ProjektRepositoryStore(dir); neu.init()
            assertNotNull(neu.projekte.single().ergebnisSnapshot)
            assertEquals(SaveResult.SUCCESS, neu.benenneProjektUm(neu.projekte.single().id, "Neu"))
            val result = JSONArray(file.readText()).getJSONObject(0).getJSONObject("snapshot")
            assertEquals(42, result.getInt("zukuenftigesFeld"))
            assertEquals("erhalten", result.getJSONArray("schichten").getJSONObject(0).getString("zusatz"))
        } finally { dir.deleteRecursively() }
    }
}
