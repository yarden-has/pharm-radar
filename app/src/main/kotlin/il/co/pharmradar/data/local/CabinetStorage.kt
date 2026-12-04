package il.co.pharmradar.data.local

import android.content.Context
import android.content.SharedPreferences
import il.co.pharmradar.domain.model.GoogleBranchHours
import il.co.pharmradar.domain.model.SavedMedication
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant

class CabinetStorage(
    private val prefs: SharedPreferences,
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
    )

    companion object {
        private const val PREFS_NAME = "pharm_radar_prefs"
        private const val CABINET_STORAGE_KEY = "pharm_finder_cabinet_v1"
        private const val LOCATION_STORAGE_KEY = "pharm_finder_location_v1"
        private const val HOURS_STORAGE_KEY = "pharm_finder_gmaps_hours_v1"
        private const val HOURS_TTL_MS = 7L * 24 * 60 * 60 * 1000
    }

    fun loadCabinet(): List<SavedMedication> {
        val raw = prefs.getString(CABINET_STORAGE_KEY, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<SavedMedication>>(raw)
                .filter { it.id.isNotBlank() && it.label.isNotBlank() }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveCabinet(items: List<SavedMedication>) {
        try {
            prefs.edit().putString(CABINET_STORAGE_KEY, json.encodeToString(items)).apply()
        } catch (_: Exception) {
            // Ignore storage errors
        }
    }

    fun loadSavedLocation(): UserLocation? {
        val raw = prefs.getString(LOCATION_STORAGE_KEY, null) ?: return null
        return try {
            val loc = json.decodeFromString<UserLocation>(raw)
            if (loc.lat.isFinite() && loc.lng.isFinite() && loc.label.isNotBlank()) loc else null
        } catch (_: Exception) {
            null
        }
    }

    fun saveLocation(location: UserLocation) {
        try {
            prefs.edit().putString(LOCATION_STORAGE_KEY, json.encodeToString(location)).apply()
        } catch (_: Exception) {
            // Ignore storage errors
        }
    }

    fun loadCachedBranchHours(nowMs: Long = System.currentTimeMillis()): Map<String, GoogleBranchHours> {
        val raw = prefs.getString(HOURS_STORAGE_KEY, null) ?: return emptyMap()
        return try {
            val parsed = json.decodeFromString<Map<String, GoogleBranchHours>>(raw)
            val cutoff = nowMs - HOURS_TTL_MS
            parsed.filterValues { entry ->
                if (entry.weekdayDescriptions.isEmpty()) return@filterValues false
                val fetchedMs = try {
                    Instant.parse(entry.fetchedAt).toEpochMilli()
                } catch (_: Exception) {
                    Long.MIN_VALUE
                }
                fetchedMs >= cutoff
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveCachedBranchHours(entries: Map<String, GoogleBranchHours>) {
        if (entries.isEmpty()) return
        try {
            val existing = loadCachedBranchHours()
            val merged = existing + entries
            prefs.edit().putString(HOURS_STORAGE_KEY, json.encodeToString(merged)).apply()
        } catch (_: Exception) {
            // Ignore storage errors
        }
    }
}
