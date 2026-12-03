'use client';

import dynamic from 'next/dynamic';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Loader2, Pill, Plus } from 'lucide-react';
import type {
  BranchMultiAvailability,
  GoogleBranchHours,
  MultiAvailabilityResponse,
  SavedMedication,
  UnifiedMedicationMatch,
  UserLocation,
} from '@/lib/types';
import {
  loadCabinet,
  loadCachedBranchHours,
  loadSavedLocation,
  saveCabinet,
  saveCachedBranchHours,
  saveLocation,
} from '@/lib/cabinet-storage';
import { evaluateGoogleHoursNow } from '@/lib/providers/google-places';
import MedicationCabinetHeader from './MedicationCabinetHeader';
import StrictMedicationDrawer from './StrictMedicationDrawer';
import MapLegendStrip, { type ChainFilter, type ViewMode } from './MapLegendStrip';
import SplitOrderCard from './SplitOrderCard';
import BranchList from './BranchList';

const PharmacyMap = dynamic(() => import('./PharmacyMap'), {
  ssr: false,
  loading: () => (
    <div className="flex h-full min-h-[380px] items-center justify-center bg-[#EEF3EF] text-sm font-bold text-[#163B2D]">
      טוען מפה...
    </div>
  ),
});

const DEFAULT_LOCATION: UserLocation = {
  lat: 32.0853,
  lng: 34.7818,
  label: 'תל אביב - יפו',
  cityName: 'תל אביב - יפו',
};

function applyGoogleHoursToBranch(
  branch: BranchMultiAvailability,
  cache: Record<string, GoogleBranchHours>,
): BranchMultiAvailability {
  if (branch.chain !== 'maccabi') return branch;
  const entry = cache[branch.id];
  if (!entry || entry.weekdayDescriptions.length === 0) return branch;

  const evalNow =
    entry.periods.length > 0 ? evaluateGoogleHoursNow(entry.periods) : null;

  return {
    ...branch,
    openingHoursLines: entry.weekdayDescriptions,
    openingHoursExact: true,
    isOpen: evalNow ? evalNow.isOpen : branch.isOpen,
    todayCloseTime: evalNow?.todayCloseTime ?? branch.todayCloseTime ?? null,
  };
}

function applyGoogleHoursToResponse(
  resp: MultiAvailabilityResponse,
  cache: Record<string, GoogleBranchHours>,
): MultiAvailabilityResponse {
  const mapBranch = (b: BranchMultiAvailability) => applyGoogleHoursToBranch(b, cache);
  return {
    ...resp,
    branches: resp.branches.map(mapBranch),
    fullMatchBranches: resp.fullMatchBranches.map(mapBranch),
    partialMatchBranches: resp.partialMatchBranches.map(mapBranch),
    recommendedSplit: resp.recommendedSplit
      ? {
          ...resp.recommendedSplit,
          stops: resp.recommendedSplit.stops.map((s) => ({
            ...s,
            branch: mapBranch(s.branch),
          })),
        }
      : null,
  };
}

async function repairMissingChainMappings(
  meds: SavedMedication[],
  signal?: AbortSignal,
): Promise<{ updated: SavedMedication[]; changed: boolean }> {
  const needsRepair = meds.filter((m) => !m.superPharm || !m.maccabi);
  if (needsRepair.length === 0) {
    return { updated: meds, changed: false };
  }

  const repairedById = new Map<string, SavedMedication>();
  await Promise.all(
    needsRepair.map(async (med) => {
      try {
        const q = (med.spec.query || med.label).trim();
        if (q.length < 2) return;
        const res = await fetch(`/api/medications/search?q=${encodeURIComponent(q)}`, { signal });
        if (!res.ok) return;
        const data = (await res.json()) as { unified?: UnifiedMedicationMatch[] };
        const normLabel = med.label.trim().toUpperCase();
        const match = (data.unified ?? []).find(
          (u) =>
            u.autoMatched &&
            ((med.superPharm && u.superPharm?.id === med.superPharm.id) ||
              (med.maccabi && u.maccabi?.id === med.maccabi.id) ||
              u.displayName.trim().toUpperCase() === normLabel),
        );
        if (!match) return;
        const nextSp = med.superPharm ?? match.superPharm;
        const nextMac = med.maccabi ?? match.maccabi;
        if (nextSp !== med.superPharm || nextMac !== med.maccabi) {
          repairedById.set(med.id, {
            ...med,
            superPharm: nextSp,
            maccabi: nextMac,
            updatedAt: new Date().toISOString(),
          });
        }
      } catch {
        // Ignore non-fatal repair lookup error
      }
    }),
  );

  if (repairedById.size === 0) {
    return { updated: meds, changed: false };
  }
  return {
    updated: meds.map((m) => repairedById.get(m.id) ?? m),
    changed: true,
  };
}

export default function PharmacyFinderApp() {
  const [hydrated, setHydrated] = useState(false);
  const [cabinet, setCabinet] = useState<SavedMedication[]>([]);
  const [location, setLocation] = useState<UserLocation>(DEFAULT_LOCATION);

  const [drawerOpen, setDrawerOpen] = useState(false);
  const [editingMed, setEditingMed] = useState<SavedMedication | null>(null);

  const [checking, setChecking] = useState(false);
  const [apiError, setApiError] = useState<string | null>(null);
  const [availability, setAvailability] = useState<MultiAvailabilityResponse | null>(null);

  const [chainFilter, setChainFilter] = useState<ChainFilter>('all');
  const [onlyAvailable, setOnlyAvailable] = useState(true);
  const [mobileView, setMobileView] = useState<ViewMode>('list');
  const [selectedBranchId, setSelectedBranchId] = useState<string | null>(null);
  const [showSplitRoute, setShowSplitRoute] = useState(false);
  const [googleHoursConfigured, setGoogleHoursConfigured] = useState<boolean | null>(null);
  const checkSeqRef = useRef(0);
  const availAbortRef = useRef<AbortController | null>(null);

  // Hydrate saved cabinet and last location from browser localStorage
  useEffect(() => {
    const savedCabinet = loadCabinet();
    const savedLoc = loadSavedLocation();
    setCabinet(savedCabinet);
    if (savedLoc) setLocation(savedLoc);
    setHydrated(true);
    if (savedCabinet.length === 0) {
      setDrawerOpen(true);
      return;
    }

    // Automatically backfill stale localStorage medications missing one chain ID
    if (savedCabinet.some((m) => !m.superPharm || !m.maccabi)) {
      const ctrl = new AbortController();
      void repairMissingChainMappings(savedCabinet, ctrl.signal).then(({ updated, changed }) => {
        if (changed && !ctrl.signal.aborted) {
          setCabinet(updated);
        }
      });
      return () => ctrl.abort();
    }
  }, []);

  useEffect(() => {
    if (!hydrated) return;
    saveCabinet(cabinet);
  }, [cabinet, hydrated]);

  const handleLocationChange = (nextLoc: UserLocation) => {
    setLocation(nextLoc);
    saveLocation(nextLoc);
  };

  const handleToggleMedication = (id: string) => {
    setCabinet((prev) =>
      prev.map((m) => (m.id === id ? { ...m, active: !m.active } : m)),
    );
  };

  const handleRemoveMedication = (id: string) => {
    setCabinet((prev) => prev.filter((m) => m.id !== id));
  };

  const handleSaveMedication = (saved: SavedMedication) => {
    setCabinet((prev) => {
      const idxById = prev.findIndex((m) => m.id === saved.id);
      if (idxById >= 0) {
        const next = [...prev];
        next[idxById] = saved;
        return next;
      }
      // Deduplicate if re-adding a medication already in the cabinet
      const normLabel = saved.label.trim().toUpperCase();
      const idxByMatch = prev.findIndex(
        (m) =>
          (saved.superPharm && m.superPharm?.id === saved.superPharm.id) ||
          (saved.maccabi && m.maccabi?.id === saved.maccabi.id) ||
          m.label.trim().toUpperCase() === normLabel,
      );
      if (idxByMatch >= 0) {
        const next = [...prev];
        next[idxByMatch] = { ...saved, id: prev[idxByMatch].id };
        return next;
      }
      return [...prev, saved];
    });
    setEditingMed(null);
  };

  const handleCheckAvailability = useCallback(async () => {
    const activeMeds = cabinet.filter((m) => m.active);
    if (activeMeds.length === 0) return;

    availAbortRef.current?.abort();
    const controller = new AbortController();
    availAbortRef.current = controller;
    const reqId = ++checkSeqRef.current;

    setChecking(true);
    setApiError(null);
    setDrawerOpen(false);
    setEditingMed(null);
    setSelectedBranchId(null);
    setShowSplitRoute(false);

    try {
      let medsForCheck = activeMeds;
      if (activeMeds.some((m) => !m.superPharm || !m.maccabi)) {
        const { updated, changed } = await repairMissingChainMappings(
          activeMeds,
          controller.signal,
        );
        if (controller.signal.aborted || reqId !== checkSeqRef.current) return;
        if (changed) {
          medsForCheck = updated;
          const byId = new Map(updated.map((u) => [u.id, u]));
          setCabinet((prev) => prev.map((m) => byId.get(m.id) ?? m));
        }
      }

      const res = await fetch('/api/availability', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        signal: controller.signal,
        body: JSON.stringify({
          location,
          medications: medsForCheck.map((m) => ({
            id: m.id,
            label: m.label,
            superposId: m.superPharm ? Number(m.superPharm.id) : null,
            largoCode: m.maccabi ? m.maccabi.id : null,
          })),
        }),
      });
      if (controller.signal.aborted || reqId !== checkSeqRef.current) return;
      const data = (await res.json()) as MultiAvailabilityResponse & { error?: string };
      if (controller.signal.aborted || reqId !== checkSeqRef.current) return;
      if (!res.ok) {
        setApiError(data.error ?? 'שגיאה בבדיקת הזמינות');
        return;
      }

      const cachedHours = loadCachedBranchHours();
      const enrichedInitial = applyGoogleHoursToResponse(data, cachedHours);
      setAvailability(enrichedInitial);

      const missingMaccabi = enrichedInitial.branches
        .filter((b) => b.chain === 'maccabi' && !cachedHours[b.id])
        .slice(0, 15);

      if (missingMaccabi.length > 0) {
        void (async () => {
          try {
            const hrsRes = await fetch('/api/branches/hours', {
              method: 'POST',
              headers: { 'Content-Type': 'application/json' },
              signal: controller.signal,
              body: JSON.stringify({
                branches: missingMaccabi.map((b) => ({
                  id: b.id,
                  name: b.name,
                  address: b.address,
                  city: b.city,
                  lat: b.lat,
                  lng: b.lng,
                })),
              }),
            });
            if (!hrsRes.ok || reqId !== checkSeqRef.current) return;
            const hrsData = (await hrsRes.json()) as {
              configured?: boolean;
              hoursByBranchId?: Record<string, GoogleBranchHours>;
            };
            if (reqId !== checkSeqRef.current) return;
            if (typeof hrsData.configured === 'boolean') {
              setGoogleHoursConfigured(hrsData.configured);
            }
            const fetchedMap = hrsData.hoursByBranchId ?? {};
            if (Object.keys(fetchedMap).length > 0) {
              saveCachedBranchHours(fetchedMap);
              setAvailability((prev) =>
                prev && reqId === checkSeqRef.current
                  ? applyGoogleHoursToResponse(prev, fetchedMap)
                  : prev,
              );
            }
          } catch {
            // Non-blocking enrichment failure keeps Maccabi shift schedule intact
          }
        })();
      }
    } catch (err) {
      if ((err as Error).name !== 'AbortError' && reqId === checkSeqRef.current) {
        setApiError('שגיאת תקשורת מול השרת בעת בדיקת המלאי');
      }
    } finally {
      if (reqId === checkSeqRef.current) {
        setChecking(false);
      }
    }
  }, [cabinet, location]);

  const filteredBranches = useMemo(() => {
    if (!availability) return [];
    return availability.branches.filter((b) => {
      if (chainFilter !== 'all' && b.chain !== chainFilter) return false;
      if (onlyAvailable && b.availableCount === 0) return false;
      return true;
    });
  }, [availability, chainFilter, onlyAvailable]);

  const handleSelectBranch = useCallback((branchId: string) => {
    setSelectedBranchId(branchId);
    const el = document.getElementById(`branch-row-${branchId}`);
    if (el) {
      el.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    }
  }, []);

  return (
    <div className="flex min-h-screen flex-col bg-[#FAFAF8] text-[#18221D]">
      <div className="sticky top-0 z-50">
        <MedicationCabinetHeader
          location={location}
          onLocationChange={handleLocationChange}
          cabinet={cabinet}
          onToggleMedication={handleToggleMedication}
          onEditMedication={(med) => {
            setEditingMed(med);
            setDrawerOpen(true);
          }}
          onRemoveMedication={handleRemoveMedication}
          onOpenAddDrawer={() => {
            setEditingMed(null);
            setDrawerOpen((prev) => !prev);
          }}
          onCheckAvailability={handleCheckAvailability}
          isChecking={checking}
          isDrawerOpen={drawerOpen}
        />

        <StrictMedicationDrawer
          open={drawerOpen}
          editingMed={editingMed}
          onClose={() => {
            setDrawerOpen(false);
            setEditingMed(null);
          }}
          onSave={handleSaveMedication}
        />
      </div>

      <MapLegendStrip
        chainFilter={chainFilter}
        onChainFilterChange={setChainFilter}
        onlyAvailable={onlyAvailable}
        onOnlyAvailableChange={setOnlyAvailable}
        mobileView={mobileView}
        onMobileViewChange={setMobileView}
        chainStates={availability?.chainStates}
        fullMatchCount={availability?.fullMatchBranches.length ?? 0}
        partialCount={availability?.partialMatchBranches.length ?? 0}
        onRetry={handleCheckAvailability}
      />

      {apiError && (
        <div className="border-b border-[#FECACA] bg-[#FEF2F2] px-4 py-2.5 text-center text-xs font-bold text-[#B91C1C]">
          {apiError}
        </div>
      )}

      {/* Main Split Workspace: List + Map */}
      <main className="mx-auto flex w-full max-w-7xl flex-1 flex-col lg:grid lg:grid-cols-12">
        {/* Left/Start Column (RTL right): Split Recommendation + Distance-Sorted Branches */}
        <div
          className={`border-l border-[#C8D6CE] lg:col-span-6 lg:block lg:max-h-[calc(100vh-175px)] lg:overflow-y-auto ${
            mobileView === 'map' ? 'hidden' : 'block'
          }`}
        >
          {checking && !availability && (
            <div className="divide-y divide-[#DCE4DF] p-4" aria-busy="true">
              {[1, 2, 3, 4].map((n) => (
                <div key={n} className="animate-pulse space-y-2 py-3.5">
                  <div className="h-3 w-32 rounded bg-[#DCE4DF]" />
                  <div className="h-4 w-56 rounded bg-[#C8D6CE]" />
                  <div className="flex gap-2">
                    <div className="h-5 w-28 rounded bg-[#EEF3EF]" />
                    <div className="h-5 w-24 rounded bg-[#EEF3EF]" />
                  </div>
                </div>
              ))}
            </div>
          )}

          {checking && availability && (
            <div className="flex items-center gap-2 border-b border-[#C8D6CE] bg-[#F9EFF6] px-4 py-2 text-xs font-extrabold text-[#8E1F6B]">
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
              <span>סורק זמינות עדכנית בסניפים...</span>
            </div>
          )}

          {availability && (
            <div className={checking ? 'pointer-events-none opacity-65 transition-opacity' : ''}>
              {availability.recommendedSplit && (
                <SplitOrderCard
                  splitPlan={availability.recommendedSplit}
                  medications={availability.medications}
                  onSelectBranch={(id) => {
                    handleSelectBranch(id);
                    setShowSplitRoute(false);
                    setMobileView('map');
                  }}
                  onShowSplitOnMap={() => {
                    setShowSplitRoute(true);
                    setMobileView('map');
                  }}
                />
              )}

              <BranchList
                branches={filteredBranches}
                medications={availability.medications}
                selectedBranchId={selectedBranchId}
                splitPlan={availability.recommendedSplit}
                onlyAvailable={onlyAvailable}
                googleHoursConfigured={googleHoursConfigured}
                onShowAllBranches={() => setOnlyAvailable(false)}
                onSelectBranch={handleSelectBranch}
              />
            </div>
          )}

          {!checking && !availability && (
            <div className="p-6">
              {cabinet.length === 0 ? (
                <div className="rounded border border-[#C8D6CE] bg-white p-5">
                  <div className="mb-2 inline-flex h-8 w-8 items-center justify-center rounded-full border-2 border-[#8E1F6B] text-[#8E1F6B]">
                    <Pill className="h-4 w-4" />
                  </div>
                  <h2 className="text-base font-extrabold text-[#163B2D]">
                    הגדר את התרופות שלך פעם אחת — ושמור לביקורים הבאים
                  </h2>
                  <p className="mt-1.5 text-sm leading-relaxed text-[#4A5A52]">
                    חפש תרופה אחת או יותר (למשל{' '}
                    <span dir="ltr" className="font-bold text-[#18221D]">
                      Humalog vial 10ml
                    </span>{' '}
                    או <strong>אקמול</strong>), לחץ <strong>הוסף לסל</strong>, ובדוק בלחיצה אחת היכן
                    הכול זמין או איך לפצל בין סניפים קרובים.
                  </p>
                  {!drawerOpen && (
                    <button
                      type="button"
                      onClick={() => setDrawerOpen(true)}
                      className="mt-3 inline-flex items-center gap-1.5 rounded bg-[#8E1F6B] px-3.5 py-2 text-xs font-extrabold text-white hover:bg-[#741757]"
                    >
                      <Plus className="h-4 w-4" />
                      <span>הוסף תרופה ראשונה</span>
                    </button>
                  )}
                </div>
              ) : (
                <div className="rounded border border-[#C8D6CE] bg-white p-5">
                  <h2 className="text-base font-extrabold text-[#163B2D]">
                    הארון השמור מוכן לבדיקה חיה
                  </h2>
                  <p className="mt-1 text-sm text-[#4A5A52]">
                    סמן את התרופות הדרושות עכשיו למעלה, בחר אזור, ולחץ על{' '}
                    <strong>בדוק מלאי</strong> כדי לאתר סניף אחד עם הכול או מסלול פיצול קצר.
                  </p>
                </div>
              )}
            </div>
          )}
        </div>

        {/* Map Pane */}
        <div
          className={`relative z-0 isolate lg:col-span-6 lg:block lg:h-[calc(100vh-175px)] ${
            mobileView === 'map' ? 'block h-[calc(100vh-210px)]' : 'hidden'
          }`}
        >
          <PharmacyMap
            location={location}
            branches={filteredBranches}
            selectedBranchId={selectedBranchId}
            splitPlan={availability?.recommendedSplit ?? null}
            showSplitRoute={showSplitRoute}
            onSelectBranch={handleSelectBranch}
          />
        </div>
      </main>

      <footer className="border-t border-[#C8D6CE] bg-[#EEF3EF] px-4 py-2 text-center text-[11px] font-medium text-[#4A5A52]">
        נתוני המלאי נשלפים בזמן אמת ב-פארם-רדאר ישירות ממערכות סופר-פארם ומכבי פארם ללא שמירה בשרת; התרופות שלך
        שמורות בדפדפן בלבד. מומלץ לוודא טלפונית מול בית המרקחת לפני ההגעה.
      </footer>
    </div>
  );
}
