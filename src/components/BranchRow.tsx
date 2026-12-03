'use client';

import { useState } from 'react';
import {
  AlertTriangle,
  Check,
  ChevronDown,
  Clock,
  ExternalLink,
  MapPin,
  Minus,
  Navigation,
  Phone,
  X,
} from 'lucide-react';
import type {
  BranchMultiAvailability,
  RequestedMedicationSummary,
  StockStatus,
} from '@/lib/types';
import { formatDistanceHe } from '@/lib/geo';

interface BranchRowProps {
  branch: BranchMultiAvailability;
  medications: RequestedMedicationSummary[];
  isSelected: boolean;
  splitStopIndex: number | null;
  onSelect: () => void;
}

function getChipStyle(status: StockStatus, unmapped?: boolean) {
  if (unmapped) {
    return {
      cls: 'border-[#DCE4DF] bg-[#FAFAF8] text-[#4A5A52]',
      label: 'לא ממופה ברשת',
      Icon: Minus,
    };
  }
  switch (status) {
    case 'in_stock':
      return {
        cls: 'border-[#15803D] bg-[#ECFDF5] text-[#15803D]',
        label: 'במלאי',
        Icon: Check,
      };
    case 'low_stock':
      return {
        cls: 'border-[#B45309] bg-[#FFFBEB] text-[#B45309]',
        label: 'מלאי מוגבל',
        Icon: AlertTriangle,
      };
    case 'out_of_stock':
    case 'not_carried':
      return {
        cls: 'border-[#FECACA] bg-[#FEF2F2] text-[#B91C1C] line-through opacity-85',
        label: 'אזל',
        Icon: X,
      };
    default:
      return {
        cls: 'border-[#DCE4DF] bg-[#FAFAF8] text-[#4A5A52]',
        label: 'לא ידוע',
        Icon: Minus,
      };
  }
}

export default function BranchRow({
  branch,
  medications,
  isSelected,
  splitStopIndex,
  onSelect,
}: BranchRowProps) {
  const [showSubstitutes, setShowSubstitutes] = useState(false);
  const [showHours, setShowHours] = useState(false);

  const hoursLines =
    branch.openingHoursLines && branch.openingHoursLines.length > 0
      ? branch.openingHoursLines
      : branch.openingHours
        ? branch.openingHours.split(' · ').filter(Boolean)
        : [];

  const allSubstitutes = Object.entries(branch.items).flatMap(([medId, item]) => {
    if (!item.substitutes || item.substitutes.length === 0) return [];
    const medLabel = medications.find((m) => m.id === medId)?.label ?? medId;
    return [{ medLabel, substitutes: item.substitutes }];
  });

  const badgeNumber = splitStopIndex !== null ? splitStopIndex + 1 : branch.controlNumber;

  return (
    <article
      id={`branch-row-${branch.id}`}
      onClick={onSelect}
      className={`cursor-pointer border-b border-[#DCE4DF] px-4 py-3.5 transition-colors ${
        isSelected ? 'bg-[#F9EFF6]' : 'bg-[#FAFAF8] hover:bg-white'
      }`}
    >
      <div className="flex items-start gap-3">
        {/* ISOM Orienteering Control Circle */}
        <div
          className={`tabular-nums mt-0.5 inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-full border-2 text-xs font-extrabold ${
            splitStopIndex !== null || isSelected
              ? 'border-[#8E1F6B] bg-[#8E1F6B] text-white'
              : 'border-[#8E1F6B] bg-white text-[#8E1F6B]'
          }`}
          title={
            splitStopIndex !== null
              ? `תחנה ${splitStopIndex + 1} במסלול הפיצול`
              : `נקודת ביקורת ${branch.controlNumber}`
          }
        >
          {badgeNumber}
        </div>

        <div className="min-w-0 flex-1">
          <div className="flex items-start justify-between gap-2">
            <div>
              <div className="mb-1 flex flex-wrap items-center gap-1.5 text-[11px] font-extrabold">
                <span
                  className={`rounded px-1.5 py-0.5 text-white ${
                    branch.chain === 'super-pharm' ? 'bg-[#0D7A66]' : 'bg-[#1D4ED8]'
                  }`}
                >
                  {branch.chain === 'super-pharm' ? 'סופר-פארם' : 'מכבי פארם'}
                </span>

                <span
                  className={`tabular-nums font-extrabold ${
                    branch.isFullMatch
                      ? 'text-[#15803D]'
                      : branch.availableCount > 0
                        ? 'text-[#B45309]'
                        : 'text-[#B91C1C]'
                  }`}
                >
                  {branch.availableCount} מתוך {branch.requestedCount} במלאי
                </span>

                <button
                  type="button"
                  onClick={(e) => {
                    e.stopPropagation();
                    setShowHours((p) => !p);
                  }}
                  aria-expanded={showHours}
                  className={`inline-flex items-center gap-1 rounded border px-1.5 py-0.5 text-[11px] font-bold transition-colors ${
                    branch.isOpen === true
                      ? 'border-[#15803D] bg-[#ECFDF5] text-[#15803D] hover:bg-[#DCFCE7]'
                      : branch.isOpen === false
                        ? 'border-[#FECACA] bg-[#FEF2F2] text-[#B91C1C] hover:bg-[#FEE2E2]'
                        : 'border-[#C8D6CE] bg-[#EEF3EF] text-[#163B2D] hover:bg-[#DFEAE2]'
                  }`}
                  title="לחץ להצגת שעות פתיחה מלאות"
                >
                  <Clock className="h-3 w-3 shrink-0" />
                  <span>
                    {branch.isOpen === true
                      ? `פתוח עכשיו${branch.todayCloseTime ? ` · עד ${branch.todayCloseTime}` : ''}`
                      : branch.isOpen === false
                        ? 'סגור עכשיו'
                        : 'שעות פתיחה'}
                  </span>
                  <ChevronDown
                    className={`h-3 w-3 shrink-0 transition-transform ${showHours ? 'rotate-180' : ''}`}
                  />
                </button>
              </div>

              <h3 className="text-sm font-extrabold leading-snug text-[#18221D] sm:text-base">
                {branch.name}
              </h3>
              <p className="text-xs text-[#4A5A52]">
                {branch.address}
                {branch.city ? `, ${branch.city}` : ''}
              </p>
            </div>

            <div className="shrink-0 text-left">
              <div className="tabular-nums text-base font-extrabold text-[#163B2D] sm:text-lg">
                {formatDistanceHe(branch.distanceMeters)}
              </div>
            </div>
          </div>

          {/* Per-medication status pills */}
          <div className="mt-2.5 flex flex-wrap gap-1.5">
            {medications.map((med) => {
              const item = branch.items[med.id];
              const status: StockStatus = item?.status ?? 'unknown';
              const { cls, label, Icon } = getChipStyle(status, item?.unmapped);
              return (
                <span
                  key={med.id}
                  className={`inline-flex items-center gap-1 rounded border px-2 py-0.5 text-[11px] font-bold ${cls}`}
                  title={`${med.label}: ${label}`}
                >
                  <Icon className="h-3 w-3 shrink-0" />
                  <span className="max-w-[180px] truncate">{med.label}</span>
                  <span className="opacity-80">· {label}</span>
                </span>
              );
            })}
          </div>

          {showHours && (
            <div
              onClick={(e) => e.stopPropagation()}
              className="mt-2.5 rounded border border-[#C8D6CE] bg-[#EEF3EF] p-2.5 text-xs text-[#18221D]"
            >
              <div className="mb-1.5 flex items-center justify-between gap-2">
                <span className="font-extrabold text-[#163B2D]">שעות פתיחה</span>
                {branch.todayCloseTime && (
                  <span className="tabular-nums text-[11px] font-bold text-[#4A5A52]">
                    שעת סגירה היום: {branch.todayCloseTime}
                  </span>
                )}
              </div>

              {hoursLines.length > 0 ? (
                <ul className="space-y-1">
                  {hoursLines.map((line) => {
                    const sepIdx = line.indexOf(':');
                    if (sepIdx > 0) {
                      const day = line.slice(0, sepIdx).trim();
                      const hrs = line.slice(sepIdx + 1).trim();
                      return (
                        <li
                          key={line}
                          className="flex items-center justify-between gap-3 border-b border-[#DCE4DF] pb-1 last:border-b-0 last:pb-0"
                        >
                          <span className="font-bold text-[#163B2D]">{day}</span>
                          <span className="tabular-nums font-semibold" dir="ltr">
                            {hrs}
                          </span>
                        </li>
                      );
                    }
                    return (
                      <li key={line} className="tabular-nums font-semibold">
                        {line}
                      </li>
                    );
                  })}
                </ul>
              ) : (
                <p className="text-[11px] text-[#4A5A52]">לא פורסמו שעות פתיחה מפורטות לסניף זה.</p>
              )}

              {branch.openingHoursExact === false && (
                <div className="mt-2 flex flex-wrap items-center justify-between gap-2 border-t border-[#C8D6CE] pt-2 text-[11px]">
                  <span className="text-[#4A5A52]">
                    ב-API הציבורי של מכבי פארם מוצגות משמרות בלבד ללא שעות מדויקות.
                  </span>
                  <a
                    href={`https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${branch.name} ${branch.city}`)}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1 font-extrabold text-[#8E1F6B] hover:underline"
                  >
                    <span>שעות מדויקות ב-Google Maps</span>
                    <ExternalLink className="h-3 w-3" />
                  </a>
                </div>
              )}
            </div>
          )}

          {/* Actions */}
          <div
            className="mt-2.5 flex flex-wrap items-center gap-2"
            onClick={(e) => e.stopPropagation()}
          >
            <a
              href={branch.wazeUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-1 rounded bg-[#163B2D] px-2.5 py-1 text-xs font-bold text-white transition-colors hover:bg-[#214E3D]"
            >
              <Navigation className="h-3.5 w-3.5" />
              <span>Waze</span>
            </a>

            <a
              href={branch.googleMapsUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-1 rounded border border-[#C8D6CE] bg-white px-2.5 py-1 text-xs font-bold text-[#18221D] hover:bg-[#EEF3EF]"
            >
              <MapPin className="h-3.5 w-3.5" />
              <span>מפות</span>
            </a>

            {branch.phone && (
              <a
                href={`tel:${branch.phone}`}
                className="inline-flex items-center gap-1 rounded border border-[#163B2D] bg-white px-2.5 py-1 text-xs font-bold text-[#163B2D] hover:bg-[#EEF3EF]"
              >
                <Phone className="h-3.5 w-3.5" />
                <span>{branch.phone}</span>
              </a>
            )}

            {allSubstitutes.length > 0 && (
              <button
                type="button"
                onClick={() => setShowSubstitutes((p) => !p)}
                className="mr-auto inline-flex items-center gap-1 text-xs font-bold text-[#8E1F6B] hover:underline"
              >
                <span>חלופות זמינות במכבי</span>
                <ChevronDown
                  className={`h-3.5 w-3.5 transition-transform ${showSubstitutes ? 'rotate-180' : ''}`}
                />
              </button>
            )}
          </div>

          {showSubstitutes && allSubstitutes.length > 0 && (
            <div
              onClick={(e) => e.stopPropagation()}
              className="mt-2 space-y-1.5 rounded border border-[#C8D6CE] bg-[#EEF3EF] p-2.5 text-xs"
            >
              {allSubstitutes.map((group) => (
                <div key={group.medLabel}>
                  <div className="font-bold text-[#163B2D]">חלופות עבור {group.medLabel}:</div>
                  <ul className="mt-1 space-y-0.5 text-[11px] text-[#18221D]" dir="ltr">
                    {group.substitutes.slice(0, 5).map((sub) => (
                      <li key={sub.largoCode}>
                        • {sub.name} (Largo {sub.largoCode})
                      </li>
                    ))}
                  </ul>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </article>
  );
}
