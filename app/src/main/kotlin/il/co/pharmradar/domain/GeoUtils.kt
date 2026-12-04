package il.co.pharmradar.domain

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(
    val lat: Double,
    val lng: Double,
)

data class NavigationLinks(
    val wazeUrl: String,
    val googleMapsUrl: String,
)

object GeoUtils {
    private const val EARTH_RADIUS_METERS = 6_371_000.0
    private const val ISRAEL_LAT_MIN = 29.0
    private const val ISRAEL_LAT_MAX = 33.6
    private const val ISRAEL_LNG_MIN = 34.0
    private const val ISRAEL_LNG_MAX = 36.0

    private fun toRad(deg: Double): Double = deg * Math.PI / 180.0

    /**
     * Computes great-circle distance in meters between two WGS84 points.
     */
    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val dLat = toRad(lat2 - lat1)
        val dLng = toRad(lng2 - lng1)
        val a =
            sin(dLat / 2) * sin(dLat / 2) +
                cos(toRad(lat1)) * cos(toRad(lat2)) * sin(dLng / 2) * sin(dLng / 2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return (EARTH_RADIUS_METERS * c).roundToInt()
    }

    fun isWithinIsrael(lat: Double, lng: Double): Boolean =
        lat.isFinite() &&
            lng.isFinite() &&
            lat in ISRAEL_LAT_MIN..ISRAEL_LAT_MAX &&
            lng in ISRAEL_LNG_MIN..ISRAEL_LNG_MAX

    /**
     * Validates coordinates against Israel bounds and auto-corrects Super-Pharm's
     * known Latitude/Longitude field swap when reversed.
     */
    fun normalizeIsraelCoords(rawLat: Double?, rawLng: Double?): LatLng? {
        if (rawLat == null || rawLng == null) return null
        if (isWithinIsrael(rawLat, rawLng)) return LatLng(rawLat, rawLng)
        if (isWithinIsrael(rawLng, rawLat)) return LatLng(rawLng, rawLat)
        return null
    }

    fun normalizeIsraelCoords(rawLat: String?, rawLng: String?): LatLng? {
        val lat = rawLat?.trim()?.toDoubleOrNull()
        val lng = rawLng?.trim()?.toDoubleOrNull()
        return normalizeIsraelCoords(lat, lng)
    }

    /**
     * Formats distance in concise Hebrew units (meters under 1 km, km otherwise).
     */
    fun formatDistanceHe(meters: Int): String {
        if (meters < 0) return "—"
        if (meters < 1000) return "$meters מ׳"
        val km = meters / 1000.0
        return if (km >= 10.0) {
            "${km.roundToInt()} ק״מ"
        } else {
            String.format(java.util.Locale.US, "%.1f ק״מ", km)
        }
    }

    fun buildNavigationLinks(lat: Double, lng: Double): NavigationLinks =
        NavigationLinks(
            wazeUrl = "https://www.waze.com/ul?ll=$lat,$lng&navigate=yes",
            googleMapsUrl = "https://www.google.com/maps/search/?api=1&query=$lat,$lng",
        )
}
