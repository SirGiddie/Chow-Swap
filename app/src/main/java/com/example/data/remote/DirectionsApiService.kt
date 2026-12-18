package com.example.data.remote

import android.util.Log
import com.example.BuildConfig
import com.example.util.GeoUtils
import com.google.android.gms.maps.model.LatLng
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class DirectionsResponse(
    val status: String = "",
    @Json(name = "error_message") val errorMessage: String? = null,
    val routes: List<DirectionsRoute> = emptyList()
)

@JsonClass(generateAdapter = true)
data class DirectionsRoute(
    val summary: String = "",
    @Json(name = "overview_polyline") val overviewPolyline: OverviewPolyline? = null,
    val legs: List<DirectionsLeg> = emptyList()
)

@JsonClass(generateAdapter = true)
data class OverviewPolyline(
    val points: String = ""
)

@JsonClass(generateAdapter = true)
data class DirectionsLeg(
    val distance: TextValue? = null,
    val duration: TextValue? = null,
    val steps: List<DirectionsStep> = emptyList()
)

@JsonClass(generateAdapter = true)
data class TextValue(
    val text: String = "",
    val value: Int = 0
)

@JsonClass(generateAdapter = true)
data class DirectionsStep(
    @Json(name = "html_instructions") val htmlInstructions: String = "",
    val distance: TextValue? = null,
    val duration: TextValue? = null,
    val maneuver: String? = null
)

interface DirectionsApiService {
    @GET("maps/api/directions/json")
    suspend fun getDirections(
        @Query("origin") origin: String,
        @Query("destination") destination: String,
        @Query("mode") mode: String = "walking",
        @Query("key") apiKey: String
    ): DirectionsResponse
}

data class RouteStepUi(
    val instruction: String,
    val distanceText: String,
    val maneuver: String?
)

data class RouteResult(
    val offerId: String,
    val offerTitle: String,
    val points: List<LatLng>,
    val distanceText: String,
    val durationText: String,
    val summary: String,
    val steps: List<RouteStepUi>,
    val isLiveGoogleRoute: Boolean,
    val statusNote: String? = null
)

class DirectionsRepository {
    private val apiKey: String = BuildConfig.MAPS_API_KEY

    private val apiService: DirectionsApiService by lazy {
        val moshi = Moshi.Builder()
            .addLast(KotlinJsonAdapterFactory())
            .build()
        Retrofit.Builder()
            .baseUrl("https://maps.googleapis.com/")
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(DirectionsApiService::class.java)
    }

    fun hasConfiguredMapsKey(): Boolean =
        apiKey.isNotBlank() && apiKey != "MY_MAPS_API_KEY"

    suspend fun getRoute(
        offerId: String,
        offerTitle: String,
        origin: LatLng,
        destination: LatLng
    ): RouteResult {
        val straightKm = GeoUtils.distanceKm(
            origin.latitude,
            origin.longitude,
            destination.latitude,
            destination.longitude
        )
        val fallbackDistance = GeoUtils.formatDistance(straightKm)
        val fallbackMinutes = GeoUtils.estimateWalkingMinutes(straightKm)
        val bearing = GeoUtils.bearingLabel(
            origin.latitude,
            origin.longitude,
            destination.latitude,
            destination.longitude
        )

        if (!hasConfiguredMapsKey()) {
            return buildFallbackRoute(
                offerId = offerId,
                offerTitle = offerTitle,
                origin = origin,
                destination = destination,
                distanceText = fallbackDistance,
                durationText = "$fallbackMinutes min walk",
                bearing = bearing,
                note = "Direct path shown. Add MAPS_API_KEY in AI Studio Secrets for Google Maps street routing."
            )
        }

        return try {
            val response = apiService.getDirections(
                origin = "${origin.latitude},${origin.longitude}",
                destination = "${destination.latitude},${destination.longitude}",
                mode = "walking",
                apiKey = apiKey
            )
            val route = response.routes.firstOrNull()
            val polyline = route?.overviewPolyline?.points
            val leg = route?.legs?.firstOrNull()

            if (response.status == "OK" && route != null && !polyline.isNullOrBlank()) {
                val decoded = GeoUtils.decodePolyline(polyline)
                val steps = leg?.steps.orEmpty().map { step ->
                    RouteStepUi(
                        instruction = stripHtml(step.htmlInstructions),
                        distanceText = step.distance?.text.orEmpty(),
                        maneuver = step.maneuver
                    )
                }
                RouteResult(
                    offerId = offerId,
                    offerTitle = offerTitle,
                    points = if (decoded.size >= 2) decoded else GeoUtils.buildFallbackRoutePoints(origin, destination),
                    distanceText = leg?.distance?.text ?: fallbackDistance,
                    durationText = leg?.duration?.text ?: "$fallbackMinutes min",
                    summary = route.summary.ifBlank { "Walking route" },
                    steps = steps,
                    isLiveGoogleRoute = true
                )
            } else {
                Log.w("DirectionsRepo", "Directions API status=${response.status} msg=${response.errorMessage}")
                buildFallbackRoute(
                    offerId = offerId,
                    offerTitle = offerTitle,
                    origin = origin,
                    destination = destination,
                    distanceText = fallbackDistance,
                    durationText = "$fallbackMinutes min walk",
                    bearing = bearing,
                    note = response.errorMessage ?: "Google Directions returned ${response.status}; showing direct path."
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DirectionsRepo", "Directions request failed: ${e.message}")
            buildFallbackRoute(
                offerId = offerId,
                offerTitle = offerTitle,
                origin = origin,
                destination = destination,
                distanceText = fallbackDistance,
                durationText = "$fallbackMinutes min walk",
                bearing = bearing,
                note = "Offline or network error; showing direct bearing path."
            )
        }
    }

    private fun buildFallbackRoute(
        offerId: String,
        offerTitle: String,
        origin: LatLng,
        destination: LatLng,
        distanceText: String,
        durationText: String,
        bearing: String,
        note: String
    ): RouteResult {
        return RouteResult(
            offerId = offerId,
            offerTitle = offerTitle,
            points = GeoUtils.buildFallbackRoutePoints(origin, destination),
            distanceText = distanceText,
            durationText = durationText,
            summary = "Head $bearing ($distanceText)",
            steps = listOf(
                RouteStepUi(
                    instruction = "Head $bearing toward $offerTitle",
                    distanceText = distanceText,
                    maneuver = "straight"
                ),
                RouteStepUi(
                    instruction = "Coordinate final handoff spot in secure chat upon arrival",
                    distanceText = "0 m",
                    maneuver = null
                )
            ),
            isLiveGoogleRoute = false,
            statusNote = note
        )
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("<div[^>]*>"), ". ")
            .replace(Regex("<[^>]*>"), "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
    }
}
