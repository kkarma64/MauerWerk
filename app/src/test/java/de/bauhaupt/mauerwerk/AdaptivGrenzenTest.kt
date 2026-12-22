package de.bauhaupt.mauerwerk

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Phase 4: Die adaptiven Breiten-Grenzen (600 dp Rail, 680 dp zweispaltig)
 * sind an genau einer Stelle definiert und hier gegen versehentliche
 * Verschiebung gesichert. */
class AdaptivGrenzenTest {

    @Test
    fun navigationRailAb600dp() {
        assertFalse(sollNavigationRail(0.dp))
        assertFalse(sollNavigationRail(599.dp))
        assertTrue(sollNavigationRail(600.dp))
        assertTrue(sollNavigationRail(601.dp))
        assertTrue(sollNavigationRail(840.dp))
    }

    @Test
    fun zweispaltigeEingabeAb680dp() {
        assertFalse(istZweispaltig(0.dp))
        assertFalse(istZweispaltig(679.dp))
        assertTrue(istZweispaltig(680.dp))
        assertTrue(istZweispaltig(681.dp))
        assertTrue(istZweispaltig(1200.dp))
    }
}
