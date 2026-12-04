package il.co.pharmradar.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoUtilsTest {
    @Test
    fun `auto-corrects Super-Pharm swapped Latitude Longitude coordinates within Israel`() {
        val fixed = GeoUtils.normalizeIsraelCoords(34.78227, 32.08689)
        assertEquals(LatLng(32.08689, 34.78227), fixed)
    }

    @Test
    fun `preserves valid normal Israel coordinates`() {
        val ok = GeoUtils.normalizeIsraelCoords("32.0853", "34.7818")
        assertEquals(LatLng(32.0853, 34.7818), ok)
    }

    @Test
    fun `rejects out-of-bounds or invalid coordinates`() {
        assertNull(GeoUtils.normalizeIsraelCoords(0.0, 0.0))
        assertNull(GeoUtils.normalizeIsraelCoords(51.5, -0.1))
        assertNull(GeoUtils.normalizeIsraelCoords("abc", "34.78"))
    }

    @Test
    fun `computes accurate Haversine distance in meters`() {
        val dist = GeoUtils.haversineMeters(32.0853, 34.7818, 32.08689, 34.78227)
        assertTrue("Expected > 150, got $dist", dist > 150)
        assertTrue("Expected < 220, got $dist", dist < 220)
    }

    @Test
    fun `formats Hebrew distances cleanly`() {
        assertEquals("180 מ׳", GeoUtils.formatDistanceHe(180))
        assertEquals("1.4 ק״מ", GeoUtils.formatDistanceHe(1420))
        assertEquals("12 ק״מ", GeoUtils.formatDistanceHe(12400))
    }

    @Test
    fun `builds Waze and Google Maps navigation links`() {
        val links = GeoUtils.buildNavigationLinks(32.0853, 34.7818)
        assertTrue(links.wazeUrl.contains("32.0853,34.7818"))
        assertTrue(links.googleMapsUrl.contains("32.0853,34.7818"))
    }
}
