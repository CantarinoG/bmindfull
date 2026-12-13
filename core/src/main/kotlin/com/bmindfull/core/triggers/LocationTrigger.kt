package com.bmindfull.core.triggers

import com.bmindfull.core.trigger.Capability
import com.bmindfull.core.trigger.ParamSpec
import com.bmindfull.core.trigger.Params
import com.bmindfull.core.trigger.TriggerPlugin
import com.bmindfull.core.trigger.TriggerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** A location reading; [accuracyMeters] is the radius of uncertainty. */
data class GeoFix(val latitude: Double, val longitude: Double, val accuracyMeters: Float = 0f)

object Geo {
    /** Great-circle distance in meters (haversine). */
    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * atan2(sqrt(a), sqrt(1 - a))
    }
}

/** Holds while the phone is confidently outside a circle (a reading's uncertainty is not held against you). */
class LocationTrigger(private val fixes: () -> Flow<GeoFix>) : TriggerPlugin {
    override val typeId = TYPE
    override val displayName = "Outside an area"
    override val needs = setOf(Capability.Location, Capability.BackgroundLocation)
    override val paramSpecs = listOf(
        ParamSpec("name", "Place name", ParamSpec.Kind.Text, "home"),
        ParamSpec("latitude", "Center latitude", ParamSpec.Kind.Latitude),
        ParamSpec("longitude", "Center longitude", ParamSpec.Kind.Longitude),
        ParamSpec("radiusMeters", "Radius (meters)", ParamSpec.Kind.Integer, "300"),
    )

    override fun observe(params: Map<String, String>): Flow<TriggerState> {
        val p = Params(params)
        val lat = p.double("latitude", Double.NaN)
        val lon = p.double("longitude", Double.NaN)
        val radius = p.int("radiusMeters", 300)
        val place = p.text("name", "the area").ifBlank { "the area" }
        return fixes().map { fix ->
            if (lat.isNaN() || lon.isNaN()) return@map TriggerState.Inactive // not configured yet
            val distance = Geo.distanceMeters(lat, lon, fix.latitude, fix.longitude)
            if (distance - fix.accuracyMeters > radius) {
                TriggerState.Active("You are ${describe(distance)} from $place")
            } else TriggerState.Inactive
        }.distinctUntilChanged()
    }

    private fun describe(meters: Double) =
        if (meters >= 1000) "%.1f km".format(meters / 1000) else "${(meters / 10).toInt() * 10} m"

    companion object {
        const val TYPE = "location"
    }
}
