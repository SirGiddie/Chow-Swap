package com.example.util

import com.google.android.gms.maps.model.LatLng
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0
    const val MAX_BARTER_RADIUS_KM = 5.0

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun formatDistance(km: Double): String {
        return if (km < 1.0) {
            val meters = (km * 1000).roundToInt().coerceAtLeast(10)
            "$meters m"
        } else {
            String.format(Locale.US, "%.1f km", km)
        }
    }

    fun estimateWalkingMinutes(km: Double): Int {
        // Average neighborhood walking speed ~ 4.8 km/h
        return ((km / 4.8) * 60.0).roundToInt().coerceAtLeast(1)
    }

    fun bearingLabel(lat1: Double, lng1: Double, lat2: Double, lng2: Double): String {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        val degrees = (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
        val directions = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
        val index = ((degrees + 22.5) / 45.0).toInt() % 8
        return directions[index]
    }

    fun decodePolyline(encoded: String): List<LatLng> {
        val poly = ArrayList<LatLng>()
        var index = 0
        val len = encoded.length
        var lat = 0
        var lng = 0

        while (index < len) {
            var b: Int
            var shift = 0
            var result = 0
            do {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
            } while (b >= 0x20 && index < len)
            val dLat = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lat += dLat

            shift = 0
            result = 0
            while (index < len) {
                b = encoded[index++].code - 63
                result = result or ((b and 0x1f) shl shift)
                shift += 5
                if (b < 0x20) break
            }
            val dLng = if ((result and 1) != 0) (result shr 1).inv() else (result shr 1)
            lng += dLng

            poly.add(LatLng(lat / 1E5, lng / 1E5))
        }
        return poly
    }

    fun buildFallbackRoutePoints(origin: LatLng, destination: LatLng): List<LatLng> {
        val points = mutableListOf<LatLng>()
        val steps = 12
        for (i in 0..steps) {
            val fraction = i.toDouble() / steps
            val lat = origin.latitude + (destination.latitude - origin.latitude) * fraction
            val lng = origin.longitude + (destination.longitude - origin.longitude) * fraction
            points.add(LatLng(lat, lng))
        }
        return points
    }
}
