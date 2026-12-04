package il.co.pharmradar.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class PharmacyChain {
    SUPER_PHARM,
    MACCABI,
}

@Serializable
enum class StockStatus {
    IN_STOCK,
    LOW_STOCK,
    OUT_OF_STOCK,
    NOT_CARRIED,
    UNKNOWN,
}

@Serializable
enum class MedicationForm {
    ANY,
    VIAL,
    PEN,
    CARTRIDGE,
    TABLET,
    CAPSULE,
    SYRUP,
    DROPS,
    INHALER,
    CREAM,
    SUPPOSITORY,
}

@Serializable
data class MedicationSpec(
    val query: String,
    val form: MedicationForm = MedicationForm.ANY,
    val strength: String = "",
)

@Serializable
data class MedicationCandidate(
    val chain: PharmacyChain,
    val id: String,
    val name: String,
    val subtitle: String? = null,
    val brandOrCategory: String? = null,
    val isPrescription: Boolean,
    val barcode: String? = null,
    val matchScore: Int? = null,
    val matchedQualifiers: List<String> = emptyList(),
    val mismatchedQualifiers: List<String> = emptyList(),
)

@Serializable
data class UnifiedMedicationMatch(
    val key: String,
    val displayName: String,
    val superPharm: MedicationCandidate? = null,
    val maccabi: MedicationCandidate? = null,
    val autoMatched: Boolean,
    val confidence: Int,
)

@Serializable
data class SavedMedication(
    val id: String,
    val label: String,
    val spec: MedicationSpec,
    val superPharm: MedicationCandidate? = null,
    val maccabi: MedicationCandidate? = null,
    val active: Boolean,
    val updatedAt: String,
)

@Serializable
data class UserLocation(
    val lat: Double,
    val lng: Double,
    val label: String,
    val cityName: String,
)

@Serializable
data class SubstituteDrug(
    val largoCode: String,
    val name: String,
    val isPrescription: Boolean,
)

@Serializable
data class ItemStockInfo(
    val medicationId: String,
    val status: StockStatus,
    val substitutes: List<SubstituteDrug> = emptyList(),
    val unmapped: Boolean = false,
)

@Serializable
data class BranchMultiAvailability(
    val id: String,
    val chain: PharmacyChain,
    val branchCode: String,
    val name: String,
    val address: String,
    val city: String,
    val lat: Double,
    val lng: Double,
    val distanceMeters: Int,
    val phone: String? = null,
    val openingHours: String? = null,
    val openingHoursLines: List<String> = emptyList(),
    val openingHoursExact: Boolean = false,
    val isOpen: Boolean? = null,
    val todayCloseTime: String? = null,
    val wazeUrl: String,
    val googleMapsUrl: String,
    val items: Map<String, ItemStockInfo>,
    val availableCount: Int,
    val requestedCount: Int,
    val isFullMatch: Boolean,
    val controlNumber: Int,
)

@Serializable
data class SplitStop(
    val branch: BranchMultiAvailability,
    val pickupMedicationIds: List<String>,
)

@Serializable
data class SplitPlan(
    val stops: List<SplitStop>,
    val coveredMedicationIds: List<String>,
    val uncoveredMedicationIds: List<String>,
    val totalRouteMeters: Int,
    val isComplete: Boolean,
)

@Serializable
enum class ChainStatus {
    OK,
    SKIPPED,
    ERROR,
}

@Serializable
data class ChainFetchState(
    val chain: PharmacyChain,
    val status: ChainStatus,
    val errorMessage: String? = null,
    val branchCount: Int,
    val cityResolved: String? = null,
)

@Serializable
data class RequestedMedicationSummary(
    val id: String,
    val label: String,
    val hasSuperPharm: Boolean,
    val hasMaccabi: Boolean,
)

@Serializable
data class MultiAvailabilityResponse(
    val location: UserLocation,
    val medications: List<RequestedMedicationSummary>,
    val branches: List<BranchMultiAvailability>,
    val fullMatchBranches: List<BranchMultiAvailability>,
    val partialMatchBranches: List<BranchMultiAvailability>,
    val recommendedSplit: SplitPlan? = null,
    val chainStates: Map<PharmacyChain, ChainFetchState>,
    val fetchedAt: String,
)

@Serializable
data class GoogleOpeningPeriodPoint(
    val day: Int,
    val hour: Int,
    val minute: Int,
)

@Serializable
data class GoogleOpeningPeriod(
    val open: GoogleOpeningPeriodPoint,
    val close: GoogleOpeningPeriodPoint? = null,
)

@Serializable
data class GoogleBranchHours(
    val weekdayDescriptions: List<String>,
    val periods: List<GoogleOpeningPeriod>,
    val fetchedAt: String,
)

data class BranchHoursLookupInput(
    val id: String,
    val name: String,
    val address: String,
    val city: String,
    val lat: Double,
    val lng: Double,
)

data class ChainSearchErrors(
    val superPharm: String? = null,
    val maccabi: String? = null,
)

data class MedicationSearchResult(
    val query: String,
    val parsedSpec: MedicationSpec,
    val resolvedEnglishTerms: List<String>,
    val unified: List<UnifiedMedicationMatch>,
    val superPharm: List<MedicationCandidate>,
    val maccabi: List<MedicationCandidate>,
    val errors: ChainSearchErrors,
)

data class AvailabilityMedInput(
    val id: String,
    val label: String,
    val superposId: Long?,
    val largoCode: String?,
)
