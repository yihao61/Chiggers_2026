package com.example.ridervoice.orders

import android.location.Location
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ceil

internal object RoadEtas {
    fun fetch(
        key: String, location: Location, stops: List<RouteStop>, mode: TravelMode
    ): Map<Pair<RouteStop?, RouteStop>, Long>? {
        val addresses = stops.map { it.address }.distinct()
        val origin = JSONObject().put("location", JSONObject().put("latLng", JSONObject()
            .put("latitude", location.latitude).put("longitude", location.longitude)))
        fun address(value: String) = JSONObject().put("address", value)
        fun waypoints(points: List<JSONObject>) = JSONArray(points.map { JSONObject().put("waypoint", it) })
        val request = JSONObject()
            .put("origins", waypoints(listOf(origin) + addresses.map(::address)))
            .put("destinations", waypoints(addresses.map(::address)))
            .put("travelMode", if (mode == TravelMode.BICYCLE) "BICYCLE" else "TWO_WHEELER")
        if (mode == TravelMode.MOTORBIKE) request.put("routingPreference", "TRAFFIC_AWARE")
        val connection = URL("https://routes.googleapis.com/distanceMatrix/v2:computeRouteMatrix")
            .openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 4_000
            connection.readTimeout = 4_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("X-Goog-Api-Key", key)
            connection.setRequestProperty("X-Goog-FieldMask", "originIndex,destinationIndex,condition,duration")
            connection.outputStream.use { it.write(request.toString().toByteArray(Charsets.UTF_8)) }
            if (connection.responseCode != 200) return null
            val elements = connection.inputStream.bufferedReader().use { JSONArray(it.readText()) }
            val durations = buildMap {
                for (i in 0 until elements.length()) {
                    val element = elements.getJSONObject(i)
                    if (element.optString("condition") != "ROUTE_EXISTS") continue
                    val seconds = element.optString("duration").removeSuffix("s").toDoubleOrNull() ?: continue
                    put(element.optInt("originIndex", 0) to element.optInt("destinationIndex", 0),
                        ceil(seconds * 1000).toLong())
                }
            }
            return buildMap {
                for (from in listOf(null) + stops) {
                    for (to in stops) {
                        val originIndex = if (from == null) 0 else addresses.indexOf(from.address) + 1
                        val destinationIndex = addresses.indexOf(to.address)
                        val duration = if (from?.address == to.address) 0L
                            else durations[originIndex to destinationIndex]
                        if (duration != null) put(from to to, duration)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
    }
}
