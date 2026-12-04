package il.co.pharmradar.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import il.co.pharmradar.BuildConfig
import il.co.pharmradar.data.PharmacyRepository
import il.co.pharmradar.data.local.CabinetStorage
import il.co.pharmradar.data.remote.GooglePlacesProvider
import il.co.pharmradar.domain.model.AvailabilityMedInput
import il.co.pharmradar.domain.model.BranchHoursLookupInput
import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.ChainSearchErrors
import il.co.pharmradar.domain.model.GoogleBranchHours
import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.MedicationForm
import il.co.pharmradar.domain.model.MedicationSpec
import il.co.pharmradar.domain.model.MultiAvailabilityResponse
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.SavedMedication
import il.co.pharmradar.domain.model.UnifiedMedicationMatch
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.UUID

enum class ChainFilter {
    ALL,
    SUPER_PHARM,
    MACCABI,
}

enum class ViewMode {
    LIST,
    MAP,
}

data class ManualOverride(
    val spId: String? = null,
    val macId: String? = null,
)

data class PharmacyUiState(
    val cabinet: List<SavedMedication> = emptyList(),
    val location: UserLocation = DEFAULT_LOCATION,
    val drawerOpen: Boolean = false,
    val editingMed: SavedMedication? = null,
    val locationPickerOpen: Boolean = false,
    val checking: Boolean = false,
    val apiError: String? = null,
    val availability: MultiAvailabilityResponse? = null,
    val chainFilter: ChainFilter = ChainFilter.ALL,
    val onlyAvailable: Boolean = true,
    val mobileView: ViewMode = ViewMode.LIST,
    val selectedBranchId: String? = null,
    val showSplitRoute: Boolean = false,
    val googleHoursConfigured: Boolean? = null,
    // Medication search drawer state
    val searchQuery: String = "",
    val searchLoading: Boolean = false,
    val searchError: String? = null,
    val unifiedMatches: List<UnifiedMedicationMatch> = emptyList(),
    val spAll: List<MedicationCandidate> = emptyList(),
    val macAll: List<MedicationCandidate> = emptyList(),
    val searchChainErrors: ChainSearchErrors = ChainSearchErrors(),
    val manualOverrides: Map<String, ManualOverride> = emptyMap(),
    val addedKeys: Set<String> = emptySet(),
    // Location picker state
    val addressQuery: String = "",
    val predictions: List<UserLocation> = emptyList(),
    val locationLoading: Boolean = false,
    val gpsError: String? = null,
) {
    val filteredBranches: List<BranchMultiAvailability>
        get() = availability?.branches.orEmpty().filter { b ->
            val chainOk = when (chainFilter) {
                ChainFilter.ALL -> true
                ChainFilter.SUPER_PHARM -> b.chain == PharmacyChain.SUPER_PHARM
                ChainFilter.MACCABI -> b.chain == PharmacyChain.MACCABI
            }
            val availOk = !onlyAvailable || b.availableCount > 0
            chainOk && availOk
        }

    companion object {
        val DEFAULT_LOCATION = UserLocation(
            lat = 32.0853,
            lng = 34.7818,
            label = "תל אביב - יפו",
            cityName = "תל אביב - יפו",
        )

        val QUICK_CITIES = listOf(
            DEFAULT_LOCATION,
            UserLocation(31.7683, 35.2137, "ירושלים", "ירושלים"),
            UserLocation(32.794, 34.9896, "חיפה", "חיפה"),
            UserLocation(31.973, 34.7925, "ראשון לציון", "ראשון לציון"),
            UserLocation(31.253, 34.7915, "באר שבע", "באר שבע"),
        )
    }
}

class PharmacyViewModel(
    private val repository: PharmacyRepository,
    private val storage: CabinetStorage,
    private val googleMapsApiKey: String = BuildConfig.GOOGLE_MAPS_API_KEY,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PharmacyUiState())
    val uiState: StateFlow<PharmacyUiState> = _uiState.asStateFlow()

    private var checkJob: Job? = null
    private var searchJob: Job? = null
    private var locationSearchJob: Job? = null
    private var checkSequence = 0

    init {
        val savedCabinet = storage.loadCabinet()
        val savedLoc = storage.loadSavedLocation() ?: PharmacyUiState.DEFAULT_LOCATION
        val hasApiKey = googleMapsApiKey.isNotBlank()
        _uiState.update {
            it.copy(
                cabinet = savedCabinet,
                location = savedLoc,
                drawerOpen = savedCabinet.isEmpty(),
                googleHoursConfigured = if (hasApiKey) true else false,
            )
        }

        if (savedCabinet.isNotEmpty() && savedCabinet.any { it.superPharm == null || it.maccabi == null }) {
            viewModelScope.launch {
                val (updated, changed) = repository.repairMissingChainMappings(savedCabinet)
                if (changed) {
                    _uiState.update { state ->
                        val byId = updated.associateBy { it.id }
                        val merged = state.cabinet.map { byId[it.id] ?: it }
                        storage.saveCabinet(merged)
                        state.copy(cabinet = merged)
                    }
                }
            }
        }
    }

    fun openAddDrawer() {
        searchJob?.cancel()
        _uiState.update { state ->
            val toggling = state.editingMed == null && state.drawerOpen
            val nextOpen = !toggling
            state.copy(
                drawerOpen = nextOpen,
                editingMed = null,
                searchQuery = "",
                searchLoading = false,
                searchError = null,
                unifiedMatches = emptyList(),
                spAll = emptyList(),
                macAll = emptyList(),
                searchChainErrors = ChainSearchErrors(),
                manualOverrides = emptyMap(),
                addedKeys = emptySet(),
            )
        }
    }

    fun openEditDrawer(med: SavedMedication) {
        searchJob?.cancel()
        val initialQuery = med.spec.query.ifBlank { med.label }
        _uiState.update {
            it.copy(
                drawerOpen = true,
                editingMed = med,
                searchQuery = initialQuery,
                searchLoading = false,
                searchError = null,
                unifiedMatches = emptyList(),
                spAll = emptyList(),
                macAll = emptyList(),
                searchChainErrors = ChainSearchErrors(),
                manualOverrides = emptyMap(),
                addedKeys = emptySet(),
            )
        }
        if (initialQuery.trim().length >= 2) {
            triggerDebouncedMedSearch(initialQuery)
        }
    }

    fun closeDrawer() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                drawerOpen = false,
                editingMed = null,
                searchLoading = false,
            )
        }
    }

    fun onSearchQueryChange(newQuery: String) {
        _uiState.update { it.copy(searchQuery = newQuery) }
        triggerDebouncedMedSearch(newQuery)
    }

    private fun triggerDebouncedMedSearch(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.length < 2) {
            _uiState.update {
                it.copy(
                    searchLoading = false,
                    unifiedMatches = emptyList(),
                    spAll = emptyList(),
                    macAll = emptyList(),
                    searchChainErrors = ChainSearchErrors(),
                    searchError = null,
                )
            }
            return
        }

        searchJob = viewModelScope.launch {
            delay(350)
            _uiState.update { it.copy(searchLoading = true, searchError = null) }
            try {
                val res = repository.searchMedications(trimmed)
                _uiState.update {
                    it.copy(
                        searchLoading = false,
                        unifiedMatches = res.unified,
                        spAll = res.superPharm,
                        macAll = res.maccabi,
                        searchChainErrors = res.errors,
                        manualOverrides = emptyMap(),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        searchLoading = false,
                        searchError = e.message ?: "תקלת תקשורת בחיפוש התרופה",
                    )
                }
            }
        }
    }

    fun setManualMacOverride(itemKey: String, macId: String?) {
        _uiState.update { state ->
            val current = state.manualOverrides[itemKey] ?: ManualOverride()
            state.copy(
                manualOverrides = state.manualOverrides + (
                    itemKey to current.copy(macId = macId?.takeIf { it.isNotEmpty() })
                    ),
            )
        }
    }

    fun setManualSpOverride(itemKey: String, spId: String?) {
        _uiState.update { state ->
            val current = state.manualOverrides[itemKey] ?: ManualOverride()
            state.copy(
                manualOverrides = state.manualOverrides + (
                    itemKey to current.copy(spId = spId?.takeIf { it.isNotEmpty() })
                    ),
            )
        }
    }

    fun addOrUpdateFromMatch(item: UnifiedMedicationMatch) {
        val state = _uiState.value
        val override = state.manualOverrides[item.key]
        val sp = override?.spId?.let { id -> state.spAll.firstOrNull { it.id == id } } ?: item.superPharm
        val mac = override?.macId?.let { id -> state.macAll.firstOrNull { it.id == id } } ?: item.maccabi

        val editing = state.editingMed
        val saved = SavedMedication(
            id = editing?.id ?: "med_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
            label = item.displayName,
            spec = MedicationSpec(
                query = state.searchQuery.trim().ifEmpty { item.displayName },
                form = MedicationForm.ANY,
                strength = "",
            ),
            superPharm = sp,
            maccabi = mac,
            active = true,
            updatedAt = Instant.now().toString(),
        )

        _uiState.update { curr ->
            val updatedList = curr.cabinet.toMutableList()
            val idxById = updatedList.indexOfFirst { it.id == saved.id }
            if (idxById >= 0) {
                updatedList[idxById] = saved
            } else {
                val normLabel = saved.label.trim().uppercase()
                val idxByMatch = updatedList.indexOfFirst { m ->
                    (saved.superPharm != null && m.superPharm?.id == saved.superPharm.id) ||
                        (saved.maccabi != null && m.maccabi?.id == saved.maccabi.id) ||
                        m.label.trim().uppercase() == normLabel
                }
                if (idxByMatch >= 0) {
                    updatedList[idxByMatch] = saved.copy(id = updatedList[idxByMatch].id)
                } else {
                    updatedList.add(saved)
                }
            }
            storage.saveCabinet(updatedList)
            curr.copy(
                cabinet = updatedList,
                editingMed = null,
                addedKeys = curr.addedKeys + item.key,
                drawerOpen = if (editing != null) false else curr.drawerOpen,
            )
        }
    }

    fun toggleMedication(id: String) {
        _uiState.update { state ->
            val updated = state.cabinet.map { if (it.id == id) it.copy(active = !it.active) else it }
            storage.saveCabinet(updated)
            state.copy(cabinet = updated)
        }
    }

    fun removeMedication(id: String) {
        _uiState.update { state ->
            val updated = state.cabinet.filterNot { it.id == id }
            storage.saveCabinet(updated)
            state.copy(cabinet = updated)
        }
    }

    fun openLocationPicker() {
        _uiState.update { it.copy(locationPickerOpen = true, gpsError = null) }
    }

    fun closeLocationPicker() {
        locationSearchJob?.cancel()
        _uiState.update { it.copy(locationPickerOpen = false, locationLoading = false) }
    }

    fun selectLocation(nextLoc: UserLocation) {
        storage.saveLocation(nextLoc)
        locationSearchJob?.cancel()
        _uiState.update {
            it.copy(
                location = nextLoc,
                locationPickerOpen = false,
                addressQuery = "",
                predictions = emptyList(),
                gpsError = null,
            )
        }
    }

    fun onAddressQueryChange(newQuery: String) {
        _uiState.update { it.copy(addressQuery = newQuery) }
        locationSearchJob?.cancel()
        val trimmed = newQuery.trim()
        if (trimmed.length < 2) {
            _uiState.update { it.copy(predictions = emptyList(), locationLoading = false) }
            return
        }
        locationSearchJob = viewModelScope.launch {
            delay(300)
            _uiState.update { it.copy(locationLoading = true) }
            try {
                val preds = repository.autocompleteLocations(trimmed)
                _uiState.update { it.copy(predictions = preds, locationLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _uiState.update { it.copy(predictions = emptyList(), locationLoading = false) }
            }
        }
    }

    fun setLocationLoading(loading: Boolean) {
        _uiState.update { it.copy(locationLoading = loading, gpsError = if (loading) null else it.gpsError) }
    }

    fun setGpsError(error: String?) {
        _uiState.update { it.copy(gpsError = error, locationLoading = false) }
    }

    fun onGpsCoordinatesReceived(lat: Double, lng: Double) {
        viewModelScope.launch {
            _uiState.update { it.copy(locationLoading = true, gpsError = null) }
            try {
                val loc = repository.reverseGeocode(lat, lng)
                selectLocation(loc)
                _uiState.update { it.copy(locationLoading = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _uiState.update {
                    it.copy(
                        locationLoading = false,
                        gpsError = e.message ?: "לא ניתן לזהות כתובת בישראל מה-GPS",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        locationLoading = false,
                        gpsError = e.message ?: "שגיאת רשת בזיהוי הכתובת",
                    )
                }
            }
        }
    }

    fun setChainFilter(filter: ChainFilter) {
        _uiState.update { it.copy(chainFilter = filter) }
    }

    fun toggleOnlyAvailable() {
        _uiState.update { it.copy(onlyAvailable = !it.onlyAvailable) }
    }

    fun showAllBranches() {
        _uiState.update { it.copy(onlyAvailable = false) }
    }

    fun setMobileView(view: ViewMode) {
        _uiState.update { it.copy(mobileView = view) }
    }

    fun selectBranch(branchId: String?) {
        _uiState.update { it.copy(selectedBranchId = branchId) }
    }

    fun showBranchOnMap(branchId: String) {
        _uiState.update {
            it.copy(
                selectedBranchId = branchId,
                showSplitRoute = false,
                mobileView = ViewMode.MAP,
            )
        }
    }

    fun showSplitRouteOnMap() {
        _uiState.update {
            it.copy(
                showSplitRoute = true,
                mobileView = ViewMode.MAP,
            )
        }
    }

    fun checkAvailability() {
        val activeMeds = _uiState.value.cabinet.filter { it.active }
        if (activeMeds.isEmpty()) return

        checkJob?.cancel()
        val reqId = ++checkSequence

        _uiState.update {
            it.copy(
                checking = true,
                apiError = null,
                drawerOpen = false,
                editingMed = null,
                selectedBranchId = null,
                showSplitRoute = false,
            )
        }

        checkJob = viewModelScope.launch {
            try {
                var medsForCheck = activeMeds
                if (activeMeds.any { it.superPharm == null || it.maccabi == null }) {
                    val (updated, changed) = repository.repairMissingChainMappings(activeMeds)
                    if (reqId != checkSequence) return@launch
                    if (changed) {
                        medsForCheck = updated
                        val byId = updated.associateBy { it.id }
                        _uiState.update { curr ->
                            val merged = curr.cabinet.map { byId[it.id] ?: it }
                            storage.saveCabinet(merged)
                            curr.copy(cabinet = merged)
                        }
                    }
                }

                val currentLoc = _uiState.value.location
                val data = repository.checkAvailability(
                    location = currentLoc,
                    medications = medsForCheck.map { m ->
                        AvailabilityMedInput(
                            id = m.id,
                            label = m.label,
                            superposId = m.superPharm?.id?.toLongOrNull(),
                            largoCode = m.maccabi?.id,
                        )
                    },
                )
                if (reqId != checkSequence) return@launch

                val cachedHours = storage.loadCachedBranchHours()
                val enrichedInitial = applyGoogleHoursToResponse(data, cachedHours)
                _uiState.update {
                    it.copy(
                        availability = enrichedInitial,
                        checking = false,
                    )
                }

                val missingMaccabi = enrichedInitial.branches
                    .filter { it.chain == PharmacyChain.MACCABI && !cachedHours.containsKey(it.id) }
                    .take(15)

                if (missingMaccabi.isNotEmpty() && googleMapsApiKey.isNotBlank()) {
                    launch {
                        try {
                            val fetchedMap = repository.enrichMaccabiHours(
                                missingMaccabi.map { b ->
                                    BranchHoursLookupInput(
                                        id = b.id,
                                        name = b.name,
                                        address = b.address,
                                        city = b.city,
                                        lat = b.lat,
                                        lng = b.lng,
                                    )
                                },
                                googleMapsApiKey,
                            )
                            if (reqId != checkSequence) return@launch
                            if (fetchedMap.isNotEmpty()) {
                                storage.saveCachedBranchHours(fetchedMap)
                                _uiState.update { curr ->
                                    val prev = curr.availability
                                    if (prev != null && reqId == checkSequence) {
                                        curr.copy(availability = applyGoogleHoursToResponse(prev, fetchedMap))
                                    } else {
                                        curr
                                    }
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // Non-blocking enrichment failure keeps Maccabi shift schedule intact
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (reqId == checkSequence) {
                    _uiState.update {
                        it.copy(
                            checking = false,
                            apiError = e.message ?: "שגיאת תקשורת בעת בדיקת המלאי",
                        )
                    }
                }
            }
        }
    }

    private fun applyGoogleHoursToBranch(
        branch: BranchMultiAvailability,
        cache: Map<String, GoogleBranchHours>,
    ): BranchMultiAvailability {
        if (branch.chain != PharmacyChain.MACCABI) return branch
        val entry = cache[branch.id] ?: return branch
        if (entry.weekdayDescriptions.isEmpty()) return branch

        val evalNow = if (entry.periods.isNotEmpty()) {
            GooglePlacesProvider.evaluateGoogleHoursNow(entry.periods)
        } else {
            null
        }

        return branch.copy(
            openingHoursLines = entry.weekdayDescriptions,
            openingHoursExact = true,
            isOpen = evalNow?.isOpen ?: branch.isOpen,
            todayCloseTime = evalNow?.todayCloseTime ?: branch.todayCloseTime,
        )
    }

    private fun applyGoogleHoursToResponse(
        resp: MultiAvailabilityResponse,
        cache: Map<String, GoogleBranchHours>,
    ): MultiAvailabilityResponse {
        if (cache.isEmpty()) return resp
        val mapBranch: (BranchMultiAvailability) -> BranchMultiAvailability = {
            applyGoogleHoursToBranch(it, cache)
        }
        return resp.copy(
            branches = resp.branches.map(mapBranch),
            fullMatchBranches = resp.fullMatchBranches.map(mapBranch),
            partialMatchBranches = resp.partialMatchBranches.map(mapBranch),
            recommendedSplit = resp.recommendedSplit?.let { plan ->
                plan.copy(
                    stops = plan.stops.map { stop ->
                        stop.copy(branch = mapBranch(stop.branch))
                    },
                )
            },
        )
    }

    class Factory(
        private val repository: PharmacyRepository,
        private val storage: CabinetStorage,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PharmacyViewModel(repository, storage) as T
        }
    }
}
