'use client';

import { Check, MapPin, Navigation, Phone } from 'lucide-react';
import type { RequestedMedicationSummary, SplitPlan } from '@/lib/types';
import { formatDistanceHe } from '@/lib/geo';

interface SplitOrderCardProps {
  splitPlan: SplitPlan;
  medications: RequestedMedicationSummary[];
  onSelectBranch: (branchId: string) => void;
  onShowSplitOnMap: () => void;
}

export default function SplitOrderCard({
  splitPlan,
  medications,
  onSelectBranch,
  onShowSplitOnMap,
}: SplitOrderCardProps) {
  const medLabelMap = new Map(medications.map((m) => [m.id, m.label]));

  return (
    <section
      aria-label="המלצת פיצול בין סניפים"
      className="border-b-2 border-[#8E1F6B] bg-[#F9EFF6] px-4 py-3.5"
    >
      <div className="mb-2.5 flex flex-wrap items-center justify-between gap-2">
        <div>
          <h2 className="text-sm font-extrabold text-[#18221D]">
            {splitPlan.isComplete
              ? `פיצול מומלץ ל-${splitPlan.stops.length} סניפים (אין סניף אחד עם הכל קרוב)`
              : `כיסוי מרבי ב-${splitPlan.stops.length} סניפים`}
          </h2>
          <p className="tabular-nums text-xs font-semibold text-[#4A5A52]">
            מכסה {splitPlan.coveredMedicationIds.length} מתוך {medications.length} תרופות · מסלול משוער{' '}
            {formatDistanceHe(splitPlan.totalRouteMeters)}
          </p>
        </div>

        <button
          type="button"
          onClick={onShowSplitOnMap}
          className="inline-flex items-center gap-1 rounded border border-[#8E1F6B] bg-[#8E1F6B] px-2.5 py-1 text-xs font-extrabold text-white transition-colors hover:bg-[#741757]"
        >
          <MapPin className="h-3.5 w-3.5" />
          <span>הצג מסלול במפה</span>
        </button>
      </div>

      <div className="divide-y divide-[#E3C8DA] rounded border border-[#8E1F6B] bg-white">
        {splitPlan.stops.map((stop, idx) => {
          const { branch, pickupMedicationIds } = stop;
          return (
            <div
              key={branch.id}
              className="flex flex-wrap items-center justify-between gap-2.5 px-3 py-2.5"
            >
              <div className="flex min-w-0 flex-1 items-start gap-2.5">
                <button
                  type="button"
                  onClick={() => onSelectBranch(branch.id)}
                  className="tabular-nums mt-0.5 inline-flex h-6 w-6 shrink-0 items-center justify-center rounded-full border-2 border-[#8E1F6B] bg-[#8E1F6B] text-xs font-extrabold text-white"
                  title="הצג סניף זה במפה"
                >
                  {idx + 1}
                </button>
                <div className="min-w-0">
                  <button
                    type="button"
                    onClick={() => onSelectBranch(branch.id)}
                    className="text-right text-sm font-extrabold text-[#18221D] hover:underline"
                  >
                    {branch.name}
                  </button>
                  <div className="text-xs text-[#4A5A52]">
                    {branch.address}
                    {branch.city ? `, ${branch.city}` : ''} ·{' '}
                    <span className="tabular-nums font-bold text-[#163B2D]">
                      {formatDistanceHe(branch.distanceMeters)}
                    </span>
                    {branch.isOpen === true && (
                      <span className="mr-1.5 font-bold text-[#15803D]">
                        · פתוח{branch.todayCloseTime ? ` עד ${branch.todayCloseTime}` : ' עכשיו'}
                      </span>
                    )}
                    {branch.isOpen === false && (
                      <span className="mr-1.5 font-bold text-[#B91C1C]">· סגור עכשיו</span>
                    )}
                  </div>
                  <div className="mt-1.5 flex flex-wrap gap-1">
                    {pickupMedicationIds.map((medId) => (
                      <span
                        key={medId}
                        className="inline-flex items-center gap-1 rounded border border-[#15803D] bg-[#ECFDF5] px-1.5 py-0.5 text-[11px] font-bold text-[#15803D]"
                      >
                        <Check className="h-3 w-3" />
                        <span>{medLabelMap.get(medId) ?? medId}</span>
                      </span>
                    ))}
                  </div>
                </div>
              </div>

              <div className="flex shrink-0 items-center gap-1.5">
                {branch.phone && (
                  <a
                    href={`tel:${branch.phone}`}
                    className="inline-flex items-center gap-1 rounded border border-[#163B2D] px-2.5 py-1 text-xs font-bold text-[#163B2D] hover:bg-[#EEF3EF]"
                  >
                    <Phone className="h-3.5 w-3.5" />
                    <span>חיוג</span>
                  </a>
                )}
                <a
                  href={branch.wazeUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1 rounded bg-[#163B2D] px-2.5 py-1 text-xs font-bold text-white hover:bg-[#214E3D]"
                >
                  <Navigation className="h-3.5 w-3.5" />
                  <span>Waze</span>
                </a>
              </div>
            </div>
          );
        })}
      </div>

      {splitPlan.uncoveredMedicationIds.length > 0 && (
        <p className="mt-2 text-xs font-bold text-[#B91C1C]">
          לא נמצאו במלאי באף סניף קרוב:{' '}
          {splitPlan.uncoveredMedicationIds.map((id) => medLabelMap.get(id) ?? id).join(' · ')}
        </p>
      )}
    </section>
  );
}
