package de.bauhaupt.mauerwerk

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.runner.RunWith
import java.util.UUID
import java.io.File

@RunWith(AndroidJUnit4::class)
class ProjektRepositoryWiederherstellungTest {
 private fun tempDir(): File = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "repo_${UUID.randomUUID()}").apply { check(mkdir()) }
 private val eingabe = BerechnungsEingabe(240, SteinFormat.DREI_DF, Hoehenart.OEFFNUNG, 1250, Mauerwerksart.HINTERMAUERWERK, 12)
 private val ergebnis = SchichtBerechnung.berechne(eingabe)
 @Test fun updateUndSnapshotErhalten() {
  val d = tempDir()
  try {
   val s=ProjektRepositoryStore(d); assertEquals(SaveResult.SUCCESS,s.speichereProjekt("A",eingabe,ergebnis)); val id=s.projekte[0].id
   assertEquals(SaveResult.SUCCESS,s.aktualisiereProjekt(id,"B",eingabe,ergebnis))
   val t=ProjektRepositoryStore(d); t.init(); assertNull(t.loadError); assertEquals(1,t.projekte.size); assertEquals(id,t.projekte[0].id); assertEquals("B",t.projekte[0].name)
   val f=File(d,"mauerwerk_projekte.json"); val a=JSONArray(f.readText()); val o=a.getJSONObject(0); o.put("snapshot",org.json.JSONObject().put("kaputt",42)); o.put("fremd",7); f.writeText(a.toString())
   val u=ProjektRepositoryStore(d); u.init(); assertNull(u.loadError); assertNull(u.projekte[0].ergebnisSnapshot)
   assertEquals(SaveResult.SUCCESS,u.benenneProjektUm(id,"C")); assertEquals(42,JSONArray(f.readText()).getJSONObject(0).getJSONObject("snapshot").getInt("kaputt"))
   assertEquals(SaveResult.SUCCESS,u.aktualisiereProjekt(id,"D",eingabe,ergebnis))
   assertEquals(SaveResult.SUCCESS,u.benenneProjektUm(id,"E")); val reload=ProjektRepositoryStore(d); reload.init(); assertNotNull(reload.projekte[0].ergebnisSnapshot)
   assertEquals(7,JSONArray(f.readText()).getJSONObject(0).getInt("fremd"))
  } finally { d.deleteRecursively() }
 }
 @Test fun recoveryVonNewUndErhaltDerKandidaten() {
  val d=tempDir()
  try {
   val s=ProjektRepositoryStore(d); s.speichereProjekt("A",eingabe,ergebnis)
   val main=File(d,"mauerwerk_projekte.json"); val valid=main.readText(); main.writeText("kaputt"); File(d,"mauerwerk_projekte.json.new").writeText(valid)
   val t=ProjektRepositoryStore(d); t.init(); assertNotNull(t.loadError); val kandidat = t.sicherungskandidaten().first { it.id == "mauerwerk_projekte.json.new" }; assertTrue(t.stelleSicherungWiederHer(kandidat)); assertNull(t.loadError); assertEquals("A",t.projekte[0].name)
   assertTrue(File(d,"mauerwerk_recovery").walkTopDown().any { it.isFile && it.name == main.name && it.readText() == "kaputt" })
  } finally { d.deleteRecursively() }
 }
 @Test fun backupWirdAusdruecklichAusgewaehlt() {
  val d=tempDir()
  try {
   val s=ProjektRepositoryStore(d); s.speichereProjekt("A",eingabe,ergebnis)
   val main=File(d,"mauerwerk_projekte.json"); val valid=main.readText(); main.writeText("kaputt"); File(d,"mauerwerk_projekte.json.bak").writeText(valid)
   val t=ProjektRepositoryStore(d); t.init(); assertNotNull(t.loadError)
   assertEquals("kaputt", main.readText())
   val kandidat = t.sicherungskandidaten().first { it.id == "mauerwerk_projekte.json.bak" }
   assertTrue(t.stelleSicherungWiederHer(kandidat)); assertNull(t.loadError); assertEquals("A",t.projekte[0].name)
   assertTrue(File(d,"mauerwerk_recovery").walkTopDown().any { it.isFile && it.name == main.name && it.readText() == "kaputt" })
  } finally { d.deleteRecursively() }
 }
}
