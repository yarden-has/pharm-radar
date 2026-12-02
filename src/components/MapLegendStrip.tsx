'use client';

import { AlertCircle, List, Map as MapIcon, RefreshCw } from 'lucide-react';
import type { ChainFetchState, PharmacyChain } from '@/lib/types';

export type ChainFilter = 'all' | PharmacyChain;
export type ViewMode = 'list' | 'map';

interface MapLegendStripProps {
  chainFilter: ChainFilter;
  onChainFilterChange: (f: ChainFilter) => void;
  onlyAvailable: boolean;
  onOnlyAvailableChange: (v: boolean) => void;
  mobileView: ViewMode;
  onMobileViewChange: (v: ViewMode) => void;
  chainStates?: Record<PharmacyChain, ChainFetchState>;
  fullMatchCount: number;
  partialCount: number;
  onRetry: () => void;
}

export default function MapLegendStrip({
  chainFilter,
  onChainFilterChange,
  onlyAvailable,
  onOnlyAvailableChange,
  mobileView,
  onMobileViewChange,
  chainStates,
  fullMatchCount,
  partialCount,
  onRetry,
}: MapLegendStripProps) {
  const spState = chainStates?.['super-pharm'];
  const macState = chainStates?.maccabi;

  return (
    <div className="border-b border-[#C8D6CE] bg-[#EEF3EF] text-[#18221D]">
      <div className="mx-auto max-w-7xl px-4 py-2">
        {/* Legend + Controls Row */}
        <div className="flex flex-wrap items-center justify-between gap-2">
          <div className="flex flex-wrap items-center gap-1.5">
            <button
              type="button"
              onClick={() => onOnlyAvailableChange(!onlyAvailable)}
              aria-pressed={onlyAvailable}
              className={`rounded border px-2.5 py-1 text-xs font-extrabold transition-colors ${
                onlyAvailable
                  ? 'border-[#163B2D] bg-[#163B2D] text-[#FAFAF8]'
                  : 'border-[#C8D6CE] bg-white text-[#18221D] hover:bg-[#FAFAF8]'
              }`}
            >
              {onlyAvailable ? 'זמינים במלאי בלבד ✓' : 'כל הסניפים'}
            </button>

            <div className="inline-flex overflow-hidden rounded border border-[#C8D6CE] bg-white text-xs font-bold">
              {(
                [
                  ['all', 'הכל'],
                  ['super-pharm', 'סופר-פארם'],
                  ['maccabi', 'מכבי פארם'],
                ] as [ChainFilter, string][]
              ).map(([val, label]) => (
                <button
                  key={val}
                  type="button"
                  onClick={() => onChainFilterChange(val)}
                  aria-pressed={chainFilter === val}
                  className={`border-l border-[#DCE4DF] px-2.5 py-1 last:border-l-0 transition-colors ${
                    chainFilter === val
                      ? 'bg-[#8E1F6B] text-white'
                      : 'text-[#18221D] hover:bg-[#EEF3EF]'
                  }`}
                >
                  {label}
                </button>
              ))}
            </div>
          </div>

          {/* Map Key Legend + Mobile Map Toggle */}
          <div className="flex items-center gap-3">
            <div className="hidden items-center gap-3 text-[11px] font-bold text-[#163B2D] md:flex">
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-full bg-[#0D7A66]" />
                סופר-פארם
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-full bg-[#1D4ED8]" />
                מכבי פארם
              </span>
              <span className="inline-flex items-center gap-1">
                <span className="h-2.5 w-2.5 rounded-full border-2 border-[#8E1F6B] bg-white" />
                תחנת פיצול / נבחר
              </span>
              {chainStates && (
                <span className="tabular-nums text-[#4A5A52]">
                  ({fullMatchCount} מלא · {partialCount} חלקי)
                </span>
              )}
            </div>

            <div className="inline-flex overflow-hidden rounded border border-[#163B2D] bg-white text-xs font-extrabold lg:hidden">
              <button
                type="button"
                onClick={() => onMobileViewChange('list')}
                className={`inline-flex items-center gap-1 px-2.5 py-1 ${
                  mobileView === 'list' ? 'bg-[#163B2D] text-white' : 'text-[#163B2D]'
                }`}
              >
                <List className="h-3.5 w-3.5" />
                <span>רשימה</span>
              </button>
              <button
                type="button"
                onClick={() => onMobileViewChange('map')}
                className={`inline-flex items-center gap-1 px-2.5 py-1 ${
                  mobileView === 'map' ? 'bg-[#8E1F6B] text-white' : 'text-[#163B2D]'
                }`}
              >
                <MapIcon className="h-3.5 w-3.5" />
                <span>מפה</span>
              </button>
            </div>
          </div>
        </div>

        {/* Live Upstream Chain Telemetry / Explicit Error Row */}
        {chainStates && (
          <div className="mt-1.5 flex flex-wrap items-center gap-x-4 gap-y-1 text-[11px] font-semibold">
            <span className={spState?.status === 'error' ? 'text-[#B91C1C]' : 'text-[#4A5A52]'}>
              <strong>סופר-פארם:</strong>{' '}
              {spState?.status === 'ok'
                ? `${spState.branchCount} סניפים קרובים נבדקו`
                : spState?.errorMessage ?? 'לא נבדק'}
            </span>
            <span className={macState?.status === 'error' ? 'text-[#B91C1C]' : 'text-[#4A5A52]'}>
              <strong>מכבי פארם:</strong>{' '}
              {macState?.status === 'ok'
                ? `${macState.branchCount} סניפים${macState.cityResolved ? ` (${macState.cityResolved})` : ''}`
                : macState?.errorMessage ?? 'לא נבדק'}
            </span>

            {(spState?.status === 'error' || macState?.status === 'error') && (
              <button
                type="button"
                onClick={onRetry}
                className="inline-flex items-center gap-1 font-extrabold text-[#B91C1C] underline"
              >
                <AlertCircle className="h-3 w-3" />
                <span>נסה שוב</span>
                <RefreshCw className="h-3 w-3" />
              </button>
            )}
          </div>
        )}
      </div>
    </div>
  );
}
