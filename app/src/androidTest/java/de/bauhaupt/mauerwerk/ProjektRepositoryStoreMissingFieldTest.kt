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
class ProjektRepositoryStoreMissingFieldTest {
    @Test fun kaputterSnapshot() {
        val dir = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "repo_${UUID.randomUUID()}")
        check(dir.mkdir())
        try {
            val file = File(dir, "mauerwerk_projekte.json")
            file.writeText("""[{"id":"alt","name":"Alt","datum":"2026","snapshot":{"unbekannt":42},
                "eingabe":{"wandstaerkeMm":240,"format":"DREI_DF","hoehenart":"OEFFNUNG",
                "zielhoeheMm":1250,"mauerwerksart":"HINTERMAUERWERK","obereFugeMm":12}}]""")
            val store = ProjektRepositoryStore(dir)
            store.init()
            assertNull(store.loadError)
            assertNull(store.projekte.single().ergebnisSnapshot)
            assertEquals(SaveResult.SUCCESS, store.benenneProjektUm("alt", "Umbenannt"))
            val obj = JSONArray(file.readText()).getJSONObject(0)
            assertEquals("Umbenannt", obj.getString("name"))
            assertEquals(42, obj.getJSONObject("snapshot").getInt("unbekannt"))
        } finally { dir.deleteRecursively() }
    }
}
