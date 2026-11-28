package com.tripplanner.app.util

import android.content.Intent
import android.net.Uri
import com.tripplanner.app.model.TripObjectAttribute
import com.tripplanner.app.model.TripObjectDraft
import com.tripplanner.app.model.TripObjectType
import java.util.Locale

object GoogleMapsIntents {
    fun openMapIntent(tripObjects: List<TripObjectDraft>): Intent? = tripObjects
        .sortedBy { it.priorityOrder }
        .firstNotNullOfOrNull { it.toMapIntent() }

    fun hasMapLocation(tripObjects: List<TripObjectDraft>): Boolean =
        tripObjects.any { it.toMapIntent() != null }

    private fun TripObjectDraft.toMapIntent(): Intent? {
        val mapUrl = attributes[TripObjectAttribute.GOOGLE_MAPS_URL]
            ?.trim()?.takeIf(String::isNotEmpty)?.let(::safeWebUri)
        if (mapUrl != null) return mapsIntent(mapUrl)

        val coordinate = if (type == TripObjectType.TRANSPORTATION) {
            mapPointFrom(TripObjectAttribute.DEPARTURE_LATITUDE, TripObjectAttribute.DEPARTURE_LONGITUDE, "$priorityOrder. $name departure")
                ?: mapPointFrom(TripObjectAttribute.ARRIVAL_LATITUDE, TripObjectAttribute.ARRIVAL_LONGITUDE, "$priorityOrder. $name arrival")
        } else mapPointFrom(TripObjectAttribute.LATITUDE, TripObjectAttribute.LONGITUDE, "$priorityOrder. $name")
        if (coordinate != null) {
            val query = "${coordinate.latitude.formatCoordinate()},${coordinate.longitude.formatCoordinate()} ${coordinate.label}"
            val uri = Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(query)}")
            return mapsIntent(uri)
        }

        val locationAttributes = if (type == TripObjectType.TRANSPORTATION) {
            listOf(TripObjectAttribute.DEPARTURE_LOCATION, TripObjectAttribute.ARRIVAL_LOCATION)
        } else listOf(TripObjectAttribute.ADDRESS)
        val location = locationAttributes.firstNotNullOfOrNull { attribute ->
            attributes[attribute]?.trim()?.takeIf(String::isNotEmpty)
        } ?: return null
        return mapsIntent(Uri.parse("https://www.google.com/maps/search/?api=1&query=${Uri.encode(location)}"))
    }

    private fun mapsIntent(uri: Uri): Intent = Intent(Intent.ACTION_VIEW, uri)

    private fun safeWebUri(value: String): Uri? = runCatching {
        Uri.parse(value).takeIf { it.scheme == "https" && it.host?.let { host -> host == "maps.google.com" || host.endsWith(".google.com") || host == "goo.gl" || host.endsWith(".goo.gl") } == true }
    }.getOrNull()

    private fun TripObjectDraft.mapPointFrom(latitudeAttribute: TripObjectAttribute, longitudeAttribute: TripObjectAttribute, label: String): MapPoint? {
        val latitude = attributes[latitudeAttribute]?.toDoubleOrNull() ?: return null
        val longitude = attributes[longitudeAttribute]?.toDoubleOrNull() ?: return null
        return if (latitude in -90.0..90.0 && longitude in -180.0..180.0) MapPoint(latitude, longitude, label) else null
    }

    private fun Double.formatCoordinate(): String = String.format(Locale.US, "%.7f", this)
    private data class MapPoint(val latitude: Double, val longitude: Double, val label: String)
}
