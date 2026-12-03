export type PharmacyChain = 'super-pharm' | 'maccabi';

export type StockStatus = 'in_stock' | 'low_stock' | 'out_of_stock' | 'not_carried' | 'unknown';

export type MedicationForm =
  | 'any'
  | 'vial'
  | 'pen'
  | 'cartridge'
  | 'tablet'
  | 'capsule'
  | 'syrup'
  | 'drops'
  | 'inhaler'
  | 'cream'
  | 'suppository';

export interface MedicationSpec {
  query: string;
  form: MedicationForm;
  strength: string;
}

export interface MedicationCandidate {
  chain: PharmacyChain;
  id: string; // superposID (stringified) or largo_code (stringified)
  name: string;
  subtitle?: string;
  brandOrCategory?: string;
  isPrescription: boolean;
  barcode?: string | null;
  matchScore?: number;
  matchedQualifiers?: string[];
  mismatchedQualifiers?: string[];
}

export interface UnifiedMedicationMatch {
  key: string;
  displayName: string;
  superPharm: MedicationCandidate | null;
  maccabi: MedicationCandidate | null;
  autoMatched: boolean;
  confidence: number;
}

export interface SavedMedication {
  id: string;
  label: string;
  spec: MedicationSpec;
  superPharm: MedicationCandidate | null;
  maccabi: MedicationCandidate | null;
  active: boolean;
  updatedAt: string;
}

export interface UserLocation {
  lat: number;
  lng: number;
  label: string;
  cityName: string;
}

export interface SubstituteDrug {
  largoCode: string;
  name: string;
  isPrescription: boolean;
}

export interface ItemStockInfo {
  medicationId: string;
  status: StockStatus;
  substitutes?: SubstituteDrug[];
  unmapped?: boolean;
}

export interface BranchMultiAvailability {
  id: string;
  chain: PharmacyChain;
  branchCode: string;
  name: string;
  address: string;
  city: string;
  lat: number;
  lng: number;
  distanceMeters: number;
  phone?: string | null;
  openingHours?: string | null;
  openingHoursLines?: string[];
  openingHoursExact?: boolean;
  isOpen?: boolean | null;
  todayCloseTime?: string | null;
  wazeUrl: string;
  googleMapsUrl: string;
  items: Record<string, ItemStockInfo>;
  availableCount: number;
  requestedCount: number;
  isFullMatch: boolean;
  controlNumber: number;
}

export interface SplitStop {
  branch: BranchMultiAvailability;
  pickupMedicationIds: string[];
}

export interface SplitPlan {
  stops: SplitStop[];
  coveredMedicationIds: string[];
  uncoveredMedicationIds: string[];
  totalRouteMeters: number;
  isComplete: boolean;
}

export interface ChainFetchState {
  chain: PharmacyChain;
  status: 'ok' | 'skipped' | 'error';
  errorMessage?: string;
  branchCount: number;
  cityResolved?: string | null;
}

export interface RequestedMedicationSummary {
  id: string;
  label: string;
  hasSuperPharm: boolean;
  hasMaccabi: boolean;
}

export interface MultiAvailabilityResponse {
  location: UserLocation;
  medications: RequestedMedicationSummary[];
  branches: BranchMultiAvailability[];
  fullMatchBranches: BranchMultiAvailability[];
  partialMatchBranches: BranchMultiAvailability[];
  recommendedSplit: SplitPlan | null;
  chainStates: Record<PharmacyChain, ChainFetchState>;
  fetchedAt: string;
}

export interface GoogleOpeningPeriodPoint {
  day: number; // 0 = Sunday .. 6 = Saturday
  hour: number;
  minute: number;
}

export interface GoogleOpeningPeriod {
  open: GoogleOpeningPeriodPoint;
  close?: GoogleOpeningPeriodPoint;
}

export interface GoogleBranchHours {
  weekdayDescriptions: string[];
  periods: GoogleOpeningPeriod[];
  fetchedAt: string;
}
