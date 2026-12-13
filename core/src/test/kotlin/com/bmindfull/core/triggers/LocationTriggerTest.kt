package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class LocationTriggerTest {
    // Roughly Belo Horizonte city center and a point ~1.1 km north of it.
    private val home = mapOf("latitude" to "-19.9167", "longitude" to "-43.9345", "radiusMeters" to "300", "name" to "home")

    private suspend fun states(vararg fixes: GeoFix, params: Map<String, String> = home) =
        LocationTrigger { flowOf(*fixes) }.observe(params).toList()

    @Test
    fun distanceIsAboutRight() {
        val d = Geo.distanceMeters(-19.9167, -43.9345, -19.9067, -43.9345)
        assertTrue(d in 1_100.0..1_120.0, "was $d")
        assertEquals(0.0, Geo.distanceMeters(1.0, 2.0, 1.0, 2.0), 0.001)
    }

    @Test
    fun insideTheCircleIsInactiveAndOutsideIsActiveWithADistance() = runTest {
        val result = states(GeoFix(-19.9167, -43.9345, 10f), GeoFix(-19.9067, -43.9345, 10f))
        assertEquals(TriggerState.Inactive, result[0])
        assertEquals(TriggerState.Active("You are 1.1 km from home"), result[1])
    }

    @Test
    fun aVagueReadingIsNotHeldAgainstYou() = runTest {
        // ~400 m away but with 200 m uncertainty: could still be inside the 300 m circle.
        val result = states(GeoFix(-19.9131, -43.9345, 200f))
        assertEquals(listOf(TriggerState.Inactive), result)
    }

    @Test
    fun anUnconfiguredCenterNeverFires() = runTest {
        val result = states(GeoFix(10.0, 10.0), params = mapOf("radiusMeters" to "100"))
        assertEquals(listOf(TriggerState.Inactive), result)
    }
}
