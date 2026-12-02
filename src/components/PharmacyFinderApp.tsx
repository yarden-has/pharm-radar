'use client';

import dynamic from 'next/dynamic';
import { useCallback, useEffect, useMemo, useState } from 'react';
import { Pill, Plus } from 'lucide-react';
import type {
  MultiAvailabilityResponse,
  SavedMedication,
  UserLocation,
} from '@/lib/types';
import {
  loadCabinet,
  loadSavedLocation,
  saveCabinet,
  saveLocation,
} from '@/lib/cabinet-storage';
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

  // Hydrate saved cabinet and last location from browser localStorage
  useEffect(() => {
    const savedCabinet = loadCabinet();
    const savedLoc = loadSavedLocation();
    setCabinet(savedCabinet);
    if (savedLoc) setLocation(savedLoc);
    setHydrated(true);
    if (savedCabinet.length === 0) {
      setDrawerOpen(true);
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
      const idx = prev.findIndex((m) => m.id === saved.id);
      if (idx >= 0) {
        const next = [...prev];
        next[idx] = saved;
        return next;
      }
      return [...prev, saved];
    });
    setEditingMed(null);
  };

  const handleCheckAvailability = useCallback(async () => {
    const activeMeds = cabinet.filter((m) => m.active);
    if (activeMeds.length === 0) return;

    setChecking(true);
    setApiError(null);
    setSelectedBranchId(null);
    setShowSplitRoute(false);

    try {
      const res = await fetch('/api/availability', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          location,
          medications: activeMeds.map((m) => ({
            id: m.id,
            label: m.label,
            superposId: m.superPharm ? Number(m.superPharm.id) : null,
            largoCode: m.maccabi ? m.maccabi.id : null,
          })),
        }),
      });
      const data = (await res.json()) as MultiAvailabilityResponse & { error?: string };
      if (!res.ok) {
        setApiError(data.error ?? 'שגיאה בבדיקת הזמינות');
        return;
      }
      setAvailability(data);
    } catch {
      setApiError('שגיאת תקשורת מול השרת בעת בדיקת המלאי');
    } finally {
      setChecking(false);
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
          {checking && (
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

          {!checking && availability && (
            <>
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
                onShowAllBranches={() => setOnlyAvailable(false)}
                onSelectBranch={handleSelectBranch}
              />
            </>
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
                    הזן תרופה אחת או יותר בהגדרה מדויקת (למשל{' '}
                    <span dir="ltr" className="font-bold text-[#18221D]">
                      Humalog lispro vial 10ml
                    </span>{' '}
                    או <strong>אקמול 500 מ״ג</strong>), התאם לסופר-פארם ומכבי פארם, ובדוק בלחיצה אחת
                    היכן הכול זמין או איך לפצל בין סניפים קרובים.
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
          className={`lg:col-span-6 lg:block lg:h-[calc(100vh-175px)] ${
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
        נתוני המלאי נשלפים בזמן אמת ישירות ממערכות סופר-פארם ומכבי פארם ללא שמירה בשרת; התרופות שלך
        שמורות בדפדפן בלבד. מומלץ לוודא טלפונית מול בית המרקחת לפני ההגעה.
      </footer>
    </div>
  );
}
