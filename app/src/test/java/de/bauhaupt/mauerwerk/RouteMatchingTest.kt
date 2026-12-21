package de.bauhaupt.mauerwerk

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteMatchingTest {

    @Test
    fun test_all_actual_route_patterns() {
        val allRoutes = listOf(
            AppRoutes.START,
            AppRoutes.WANDSTAERKE,
            AppRoutes.STEINFORMAT,
            AppRoutes.HOEHENART,
            AppRoutes.EINGABE,
            AppRoutes.ERGEBNIS,
            AppRoutes.ERGEBNIS_SNAPSHOT,
            AppRoutes.PROJEKTE,
            AppRoutes.EINSTELLUNGEN,
            AppRoutes.HILFE
        )

        for (route in allRoutes) {
            assertTrue("Route $route should be recognized in navWithBar", AppRoutes.isNavWithBar(route))
        }

        for (route in AppRoutes.calculationFlow) {
            assertTrue("Route $route should be recognized in calculationFlow", AppRoutes.isCalculationFlow(route))
        }

        assertFalse(AppRoutes.isCalculationFlow(AppRoutes.START))
        assertFalse(AppRoutes.isCalculationFlow(AppRoutes.PROJEKTE))
        assertFalse(AppRoutes.isCalculationFlow(AppRoutes.EINSTELLUNGEN))
        assertFalse(AppRoutes.isCalculationFlow(AppRoutes.HILFE))
    }

    @Test
    fun test_unknown_and_similar_routes() {
        assertFalse(AppRoutes.isNavWithBar("completely_unknown"))
        assertFalse(AppRoutes.isNavWithBar("steinformat")) // incomplete route pattern without parameter
        assertFalse(AppRoutes.isCalculationFlow("steinformat")) // incomplete route pattern
        assertFalse(AppRoutes.isCalculationFlow("ergebnis")) // incomplete route pattern
        assertFalse(AppRoutes.isCalculationFlow("projekte_abc"))
    }
}
