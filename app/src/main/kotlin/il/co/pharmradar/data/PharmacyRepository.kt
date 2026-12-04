package il.co.pharmradar.data

import il.co.pharmradar.data.remote.CbsCitiesProvider
import il.co.pharmradar.data.remote.GooglePlacesProvider
import il.co.pharmradar.data.remote.MacBranchStockResult
import il.co.pharmradar.data.remote.MaccabiProvider
import il.co.pharmradar.data.remote.NominatimProvider
import il.co.pharmradar.data.remote.SpBranchStockResult
import il.co.pharmradar.data.remote.SuperPharmProvider
import il.co.pharmradar.domain.DrugMatcher
import il.co.pharmradar.domain.GeoUtils
import il.co.pharmradar.domain.ParsedStrictQuery
import il.co.pharmradar.domain.SplitSolver
import il.co.pharmradar.domain.model.AvailabilityMedInput
import il.co.pharmradar.domain.model.BranchHoursLookupInput
import il.co.pharmradar.domain.model.BranchMultiAvailability
import il.co.pharmradar.domain.model.ChainFetchState
import il.co.pharmradar.domain.model.ChainSearchErrors
import il.co.pharmradar.domain.model.ChainStatus
import il.co.pharmradar.domain.model.GoogleBranchHours
import il.co.pharmradar.domain.model.ItemStockInfo
import il.co.pharmradar.domain.model.MedicationCandidate
import il.co.pharmradar.domain.model.MedicationForm
import il.co.pharmradar.domain.model.MedicationSearchResult
import il.co.pharmradar.domain.model.MultiAvailabilityResponse
import il.co.pharmradar.domain.model.PharmacyChain
import il.co.pharmradar.domain.model.RequestedMedicationSummary
import il.co.pharmradar.domain.model.SavedMedication
import il.co.pharmradar.domain.model.StockStatus
import il.co.pharmradar.domain.model.UserLocation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.Instant

class PharmacyRepository(
    private val superPharm: SuperPharmProvider = SuperPharmProvider(),
    private val maccabi: MaccabiProvider = MaccabiProvider(),
    private val cbsCities: CbsCitiesProvider = CbsCitiesProvider(),
    private val nominatim: NominatimProvider = NominatimProvider(),
    private val googlePlaces: GooglePlacesProvider = GooglePlacesProvider(),
) {
    private fun annotateAndSort(
        items: List<MedicationCandidate>,
        parsed: ParsedStrictQuery,
    ): List<MedicationCandidate> =
        items.map { item ->
            val scored = DrugMatcher.scoreCandidate(item, parsed)
            item.copy(
                matchScore = scored.score,
                matchedQualifiers = scored.matchedQualifiers,
                mismatchedQualifiers = scored.mismatchedQualifiers,
            )
        }.sortedByDescending { it.matchScore ?: 0 }

    suspend fun searchMedications(
        query: String,
        form: MedicationForm = MedicationForm.ANY,
        strength: String = "",
    ): MedicationSearchResult = coroutineScope {
        val trimmed = query.trim()
        require(trimmed.length >= 2) { "נא להזין לפחות 2 תווים לחיפוש תרופה" }

        val parsed = DrugMatcher.parseStrictQuery(trimmed, form, strength)
        var spError: String? = null
        var macError: String? = null
        var superPharmRaw: List<MedicationCandidate> = emptyList()
        var maccabiRaw: List<MedicationCandidate> = emptyList()
        val resolvedEnglishTerms: List<String>

        val spSearchTerms = DrugMatcher.buildUpstreamSearchTerms(trimmed, parsed)
        if (!DrugMatcher.containsHebrew(parsed.primarySearchTerm)) {
            resolvedEnglishTerms = spSearchTerms
            val spDeferred = async {
                runCatching { superPharm.searchMedications(spSearchTerms) }
            }
            val macDeferred = async {
                runCatching { maccabi.searchMedications(resolvedEnglishTerms) }
            }

            val spRes = spDeferred.await()
            val macRes = macDeferred.await()

            spRes.onSuccess { superPharmRaw = it }.onFailure { err ->
                if (err is CancellationException) throw err
                spError = err.message ?: "שגיאה בחיפוש בסופר-פארם"
            }
            macRes.onSuccess { maccabiRaw = it }.onFailure { err ->
                if (err is CancellationException) throw err
                macError = err.message ?: "שגיאה בחיפוש במכבי פארם"
            }
        } else {
            try {
                superPharmRaw = superPharm.searchMedications(spSearchTerms)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                spError = e.message ?: "שגיאה בחיפוש בסופר-פארם"
            }

            resolvedEnglishTerms = DrugMatcher.resolveEnglishSearchTerms(
                parsed.primarySearchTerm,
                superPharmRaw,
            )
            if (resolvedEnglishTerms.isNotEmpty()) {
                try {
                    maccabiRaw = maccabi.searchMedications(resolvedEnglishTerms)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    macError = e.message ?: "שגיאה בחיפוש במכבי פארם"
                }
            }
        }

        val spSorted = annotateAndSort(superPharmRaw, parsed)
        val macSorted = annotateAndSort(maccabiRaw, parsed)
        val unified = DrugMatcher.buildUnifiedMatches(spSorted, macSorted, parsed)

        MedicationSearchResult(
            query = trimmed,
            parsedSpec = parsed.effectiveSpec,
            resolvedEnglishTerms = resolvedEnglishTerms,
            unified = unified,
            superPharm = spSorted,
            maccabi = macSorted,
            errors = ChainSearchErrors(superPharm = spError, maccabi = macError),
        )
    }

    suspend fun checkAvailability(
        location: UserLocation,
        medications: List<AvailabilityMedInput>,
    ): MultiAvailabilityResponse = coroutineScope {
        val coords = GeoUtils.normalizeIsraelCoords(location.lat, location.lng)
            ?: throw IllegalArgumentException("נא לבחור מיקום תקין בישראל")

        val safeLoc = UserLocation(
            lat = coords.lat,
            lng = coords.lng,
            label = location.label.trim().ifEmpty { "מיקום נבחר" },
            cityName = location.cityName.trim().ifEmpty { "תל אביב - יפו" },
        )

        val meds = medications.filter { it.id.isNotBlank() && it.label.isNotBlank() }.take(10)
        require(meds.isNotEmpty()) { "יש לבחור לפחות תרופה אחת לבדיקה" }

        val spIds = meds.mapNotNull { it.superposId?.takeIf { id -> id > 0 } }.distinct()
        val macLargos = meds.mapNotNull { it.largoCode?.trim()?.takeIf { c -> c.isNotEmpty() } }.distinct()

        var spState = ChainFetchState(
            chain = PharmacyChain.SUPER_PHARM,
            status = if (spIds.isNotEmpty()) ChainStatus.OK else ChainStatus.SKIPPED,
            branchCount = 0,
        )
        var macState = ChainFetchState(
            chain = PharmacyChain.MACCABI,
            status = if (macLargos.isNotEmpty()) ChainStatus.OK else ChainStatus.SKIPPED,
            branchCount = 0,
            cityResolved = null,
        )

        val spDeferred = async {
            if (spIds.isEmpty()) {
                Result.success(emptyList())
            } else {
                runCatching { superPharm.checkBatchAvailability(spIds, safeLoc.lat, safeLoc.lng) }
            }
        }

        val macDeferred = async {
            if (macLargos.isEmpty()) {
                Result.success(Pair(emptyList<MacBranchStockResult>(), null as String?))
            } else {
                runCatching {
                    val cbs = cbsCities.resolveCityToCbsCode(safeLoc.cityName)
                        ?: throw IllegalStateException(
                            "לא זוהה קוד ישוב עבור \"${safeLoc.cityName}\" במאגר מכבי",
                        )
                    val branches = maccabi.checkBatchAvailability(
                        macLargos,
                        cbs.code,
                        safeLoc.lat,
                        safeLoc.lng,
                    )
                    Pair(branches, cbs.officialName)
                }
            }
        }

        val spResult = spDeferred.await()
        val macResult = macDeferred.await()

        val combined = mutableListOf<BranchMultiAvailability>()

        spResult.onSuccess { spBranches: List<SpBranchStockResult> ->
            spState = spState.copy(
                branchCount = spBranches.size,
                errorMessage = if (spIds.isEmpty()) {
                    "אף תרופה שנבחרה אינה משויכת לקטלוג סופר-פארם"
                } else {
                    null
                },
            )
            for (spBranch in spBranches) {
                val items = linkedMapOf<String, ItemStockInfo>()
                var availableCount = 0
                for (med in meds) {
                    val spId = med.superposId
                    if (spId == null || spId <= 0) {
                        items[med.id] = ItemStockInfo(
                            medicationId = med.id,
                            status = StockStatus.NOT_CARRIED,
                            unmapped = true,
                        )
                        continue
                    }
                    val status = spBranch.stockBySuperposId[spId.toString()] ?: StockStatus.UNKNOWN
                    if (SplitSolver.isAvailableStatus(status)) availableCount += 1
                    items[med.id] = ItemStockInfo(medicationId = med.id, status = status)
                }

                combined.add(
                    BranchMultiAvailability(
                        id = "super-pharm:${spBranch.branchCode}",
                        chain = PharmacyChain.SUPER_PHARM,
                        branchCode = spBranch.branchCode,
                        name = spBranch.name,
                        address = spBranch.address,
                        city = spBranch.city,
                        lat = spBranch.lat,
                        lng = spBranch.lng,
                        distanceMeters = spBranch.distanceMeters,
                        openingHours = spBranch.openingHours,
                        openingHoursLines = spBranch.openingHoursLines,
                        openingHoursExact = spBranch.openingHoursExact,
                        isOpen = spBranch.isOpen,
                        todayCloseTime = spBranch.todayCloseTime,
                        wazeUrl = spBranch.wazeUrl,
                        googleMapsUrl = spBranch.googleMapsUrl,
                        items = items,
                        availableCount = availableCount,
                        requestedCount = meds.size,
                        isFullMatch = availableCount == meds.size,
                        controlNumber = 0,
                    ),
                )
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            spState = spState.copy(
                status = ChainStatus.ERROR,
                errorMessage = err.message ?: "שגיאה בבדיקת מלאי בסופר-פארם",
            )
        }

        macResult.onSuccess { (macBranches, cityResolved) ->
            macState = macState.copy(
                branchCount = macBranches.size,
                cityResolved = cityResolved,
                errorMessage = if (macLargos.isEmpty()) {
                    "אף תרופה שנבחרה אינה משויכת לקטלוג מכבי פארם"
                } else {
                    null
                },
            )
            for (macBranch in macBranches) {
                val items = linkedMapOf<String, ItemStockInfo>()
                var availableCount = 0
                for (med in meds) {
                    val largo = med.largoCode?.trim().orEmpty()
                    if (largo.isEmpty()) {
                        items[med.id] = ItemStockInfo(
                            medicationId = med.id,
                            status = StockStatus.NOT_CARRIED,
                            unmapped = true,
                        )
                        continue
                    }
                    val status = macBranch.stockByLargoCode[largo] ?: StockStatus.UNKNOWN
                    val substitutes = macBranch.substitutesByLargoCode[largo].orEmpty()
                    if (SplitSolver.isAvailableStatus(status)) availableCount += 1
                    items[med.id] = ItemStockInfo(
                        medicationId = med.id,
                        status = status,
                        substitutes = substitutes,
                    )
                }

                combined.add(
                    BranchMultiAvailability(
                        id = "maccabi:${macBranch.branchCode}",
                        chain = PharmacyChain.MACCABI,
                        branchCode = macBranch.branchCode,
                        name = macBranch.name,
                        address = macBranch.address,
                        city = macBranch.city,
                        lat = macBranch.lat,
                        lng = macBranch.lng,
                        distanceMeters = macBranch.distanceMeters,
                        phone = macBranch.phone,
                        openingHours = macBranch.openingHours,
                        openingHoursLines = macBranch.openingHoursLines,
                        openingHoursExact = macBranch.openingHoursExact,
                        isOpen = macBranch.isOpen,
                        wazeUrl = macBranch.wazeUrl,
                        googleMapsUrl = macBranch.googleMapsUrl,
                        items = items,
                        availableCount = availableCount,
                        requestedCount = meds.size,
                        isFullMatch = availableCount == meds.size,
                        controlNumber = 0,
                    ),
                )
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
            macState = macState.copy(
                status = ChainStatus.ERROR,
                errorMessage = err.message ?: "שגיאה בבדיקת מלאי במכבי פארם",
            )
        }

        combined.sortWith(
            compareByDescending<BranchMultiAvailability> { it.isFullMatch }
                .thenByDescending { it.availableCount }
                .thenBy { it.distanceMeters },
        )

        val numbered = combined.mapIndexed { idx, branch ->
            branch.copy(controlNumber = idx + 1)
        }

        val requestedMedIds = meds.map { it.id }
        val fullMatchBranches = numbered.filter { it.isFullMatch }
        val partialMatchBranches = numbered.filter { !it.isFullMatch && it.availableCount > 0 }
        val recommendedSplit = SplitSolver.computeRecommendedSplit(
            numbered,
            requestedMedIds,
            safeLoc.lat,
            safeLoc.lng,
        )

        MultiAvailabilityResponse(
            location = safeLoc,
            medications = meds.map { m ->
                RequestedMedicationSummary(
                    id = m.id,
                    label = m.label,
                    hasSuperPharm = m.superposId != null && m.superposId > 0,
                    hasMaccabi = !m.largoCode.isNullOrBlank(),
                )
            },
            branches = numbered,
            fullMatchBranches = fullMatchBranches,
            partialMatchBranches = partialMatchBranches,
            recommendedSplit = recommendedSplit,
            chainStates = mapOf(
                PharmacyChain.SUPER_PHARM to spState,
                PharmacyChain.MACCABI to macState,
            ),
            fetchedAt = Instant.now().toString(),
        )
    }

    suspend fun autocompleteLocations(query: String): List<UserLocation> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()

        try {
            val spResults = superPharm.autocompleteAddress(trimmed)
            if (spResults.isNotEmpty()) return spResults
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall back to OpenStreetMap Nominatim when Super-Pharm autocomplete fails
        }

        return nominatim.searchIsraelLocations(trimmed)
    }

    suspend fun reverseGeocode(lat: Double, lng: Double): UserLocation {
        val coords = GeoUtils.normalizeIsraelCoords(lat, lng)
            ?: throw IllegalArgumentException("קואורדינטות לא תקינות בתחומי ישראל")
        return nominatim.reverseGeocodeIsrael(coords.lat, coords.lng)
    }

    suspend fun enrichMaccabiHours(
        branches: List<BranchHoursLookupInput>,
        apiKey: String,
    ): Map<String, GoogleBranchHours> = coroutineScope {
        val key = apiKey.trim()
        if (key.isEmpty() || branches.isEmpty()) return@coroutineScope emptyMap()

        val limited = branches.take(15)
        val hoursByBranchId = linkedMapOf<String, GoogleBranchHours>()

        for (batch in limited.chunked(5)) {
            val results = batch.map { b ->
                async {
                    val hours = try {
                        googlePlaces.fetchGooglePlaceHours(b, key)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                    b.id to hours
                }
            }.awaitAll()

            for ((id, hours) in results) {
                if (hours != null) {
                    hoursByBranchId[id] = hours
                }
            }
        }

        hoursByBranchId
    }

    suspend fun repairMissingChainMappings(
        meds: List<SavedMedication>,
    ): Pair<List<SavedMedication>, Boolean> = coroutineScope {
        val needsRepair = meds.filter { it.superPharm == null || it.maccabi == null }
        if (needsRepair.isEmpty()) return@coroutineScope Pair(meds, false)

        val repaired = needsRepair.map { med ->
            async {
                try {
                    val q = med.spec.query.ifBlank { med.label }.trim()
                    if (q.length < 2) return@async null
                    val res = searchMedications(q)
                    val normLabel = med.label.trim().uppercase()
                    val match = res.unified.firstOrNull { u ->
                        u.autoMatched && (
                            (med.superPharm != null && u.superPharm?.id == med.superPharm.id) ||
                                (med.maccabi != null && u.maccabi?.id == med.maccabi.id) ||
                                u.displayName.trim().uppercase() == normLabel
                            )
                    } ?: return@async null

                    val nextSp = med.superPharm ?: match.superPharm
                    val nextMac = med.maccabi ?: match.maccabi
                    if (nextSp != med.superPharm || nextMac != med.maccabi) {
                        med.copy(
                            superPharm = nextSp,
                            maccabi = nextMac,
                            updatedAt = Instant.now().toString(),
                        )
                    } else {
                        null
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }
        }.awaitAll().filterNotNull()

        if (repaired.isEmpty()) return@coroutineScope Pair(meds, false)
        val byId = repaired.associateBy { it.id }
        Pair(meds.map { byId[it.id] ?: it }, true)
    }
}
