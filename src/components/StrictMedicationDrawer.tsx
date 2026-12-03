'use client';

import { useEffect, useState } from 'react';
import { Check, Loader2, Plus, Search, X } from 'lucide-react';
import type {
  MedicationCandidate,
  SavedMedication,
  UnifiedMedicationMatch,
} from '@/lib/types';

interface SearchApiResponse {
  unified: UnifiedMedicationMatch[];
  superPharm: MedicationCandidate[];
  maccabi: MedicationCandidate[];
  errors?: { superPharm?: string; maccabi?: string };
  error?: string;
}

interface StrictMedicationDrawerProps {
  open: boolean;
  editingMed: SavedMedication | null;
  onClose: () => void;
  onSave: (med: SavedMedication) => void;
}

export default function StrictMedicationDrawer({
  open,
  editingMed,
  onClose,
  onSave,
}: StrictMedicationDrawerProps) {
  const [query, setQuery] = useState('');
  const [loading, setLoading] = useState(false);
  const [searchErr, setSearchErr] = useState<string | null>(null);
  const [unified, setUnified] = useState<UnifiedMedicationMatch[]>([]);
  const [spAll, setSpAll] = useState<MedicationCandidate[]>([]);
  const [macAll, setMacAll] = useState<MedicationCandidate[]>([]);
  const [chainErrors, setChainErrors] = useState<{ superPharm?: string; maccabi?: string }>({});
  const [manualOverrides, setManualOverrides] = useState<
    Record<string, { spId?: string; macId?: string }>
  >({});
  const [addedKeys, setAddedKeys] = useState<Record<string, boolean>>({});

  useEffect(() => {
    if (!open) {
      setLoading(false);
      return;
    }
    if (editingMed) {
      setQuery(editingMed.spec.query || editingMed.label);
    } else {
      setQuery('');
    }
    setUnified([]);
    setSpAll([]);
    setMacAll([]);
    setChainErrors({});
    setManualOverrides({});
    setAddedKeys({});
    setSearchErr(null);
  }, [open, editingMed]);

  useEffect(() => {
    if (!open) {
      setLoading(false);
      return;
    }
    const trimmed = query.trim();
    if (trimmed.length < 2) {
      setLoading(false);
      setUnified([]);
      setSpAll([]);
      setMacAll([]);
      setChainErrors({});
      setSearchErr(null);
      return;
    }

    const controller = new AbortController();
    const timer = setTimeout(async () => {
      if (controller.signal.aborted) return;
      setLoading(true);
      setSearchErr(null);
      try {
        const res = await fetch(`/api/medications/search?q=${encodeURIComponent(trimmed)}`, {
          signal: controller.signal,
        });
        if (controller.signal.aborted) return;
        const data = (await res.json()) as SearchApiResponse;
        if (controller.signal.aborted) return;
        if (!res.ok) {
          setSearchErr(data.error ?? 'שגיאה בחיפוש תרופה');
          return;
        }
        setUnified(data.unified ?? []);
        setSpAll(data.superPharm ?? []);
        setMacAll(data.maccabi ?? []);
        setChainErrors(data.errors ?? {});
        setManualOverrides({});
      } catch (err) {
        if (!controller.signal.aborted && (err as Error).name !== 'AbortError') {
          setSearchErr('תקלת תקשורת בחיפוש התרופה');
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }, 350);

    return () => {
      clearTimeout(timer);
      controller.abort();
    };
  }, [query, open]);

  if (!open) return null;

  const handleAddMatch = (item: UnifiedMedicationMatch) => {
    const override = manualOverrides[item.key];
    const sp = override?.spId
      ? spAll.find((c) => c.id === override.spId) ?? item.superPharm
      : item.superPharm;
    const mac = override?.macId
      ? macAll.find((c) => c.id === override.macId) ?? item.maccabi
      : item.maccabi;

    const saved: SavedMedication = {
      id: editingMed?.id ?? `med_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      label: item.displayName,
      spec: {
        query: query.trim() || item.displayName,
        form: 'any',
        strength: '',
      },
      superPharm: sp,
      maccabi: mac,
      active: true,
      updatedAt: new Date().toISOString(),
    };

    onSave(saved);
    setAddedKeys((prev) => ({ ...prev, [item.key]: true }));
    if (editingMed) {
      onClose();
    }
  };

  return (
    <section
      aria-label="הוספת תרופה לסל"
      className="absolute inset-x-0 top-full z-50 max-h-[72vh] overflow-y-auto border-b-2 border-[#163B2D] bg-white px-4 py-3.5 shadow-[0_6px_18px_rgba(22,59,45,0.16)]"
    >
      <div className="mx-auto max-w-7xl">
        <div className="mb-2.5 flex items-center justify-between gap-2">
          <h2 className="text-sm font-extrabold text-[#163B2D] sm:text-base">
            {editingMed ? `עדכון תרופה: ${editingMed.label}` : 'הוספת תרופה לסל'}
          </h2>
          <button
            type="button"
            onClick={onClose}
            className="inline-flex items-center gap-1 rounded border border-[#C8D6CE] px-2.5 py-1 text-xs font-bold text-[#4A5A52] hover:bg-[#EEF3EF]"
          >
            <X className="h-3.5 w-3.5" />
            <span>סגור</span>
          </button>
        </div>

        <label className="relative block">
          <Search className="pointer-events-none absolute right-3 top-2.5 h-4 w-4 text-[#4A5A52]" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="חפש שם תרופה בעברית או באנגלית (למשל: אקמול, נורופן, Humalog vial 10ml)..."
            autoFocus
            className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] py-2 pr-9 pl-9 text-sm text-[#18221D] placeholder:text-[#4A5A52]"
          />
          {loading ? (
            <Loader2 className="absolute left-3 top-2.5 h-4 w-4 animate-spin text-[#163B2D]" />
          ) : (
            query && (
              <button
                type="button"
                onClick={() => setQuery('')}
                className="absolute left-2.5 top-2 rounded p-0.5 text-[#4A5A52] hover:bg-[#EEF3EF]"
                aria-label="נקה חיפוש"
              >
                <X className="h-4 w-4" />
              </button>
            )
          )}
        </label>

        {searchErr && (
          <p className="mt-2.5 rounded border border-[#FECACA] bg-[#FEF2F2] px-3 py-2 text-xs font-bold text-[#B91C1C]">
            {searchErr}
          </p>
        )}

        {(chainErrors.superPharm || chainErrors.maccabi) && (
          <div
            className={
              unified.length > 0
                ? 'mt-2 flex flex-wrap gap-2 rounded border border-[#FDE68A] bg-[#FFFBEB] px-3 py-1.5 text-xs font-semibold text-[#92400E]'
                : 'mt-2 flex flex-wrap gap-2 text-xs font-semibold text-[#B91C1C]'
            }
          >
            {chainErrors.superPharm && <span>סופר-פארם: {chainErrors.superPharm}</span>}
            {chainErrors.maccabi && <span>מכבי פארם: {chainErrors.maccabi}</span>}
          </div>
        )}

        {unified.length > 0 && (
          <ul className="mt-3 max-h-72 divide-y divide-[#DCE4DF] overflow-y-auto rounded border border-[#C8D6CE] bg-[#FAFAF8]">
            {unified.map((item) => {
              const isAdded = Boolean(addedKeys[item.key]);
              const override = manualOverrides[item.key] ?? {};

              return (
                <li
                  key={item.key}
                  className="flex flex-wrap items-center justify-between gap-2.5 px-3 py-2.5 hover:bg-white"
                >
                  <div className="min-w-0 flex-1">
                    <div className="text-sm font-bold text-[#18221D]">{item.displayName}</div>

                    {/* Show chain name differences ONLY when auto-matching could not pair both chains */}
                    {!item.autoMatched && (
                      <div className="mt-1.5 flex flex-wrap items-center gap-2 text-xs">
                        {item.superPharm && !item.maccabi && (
                          <>
                            <span className="font-semibold text-[#0D7A66]">
                              סופר-פארם: {item.superPharm.name}
                            </span>
                            <span className="text-[#B45309]">· מכבי פארם: לא הותאם אוטומטית</span>
                            {macAll.length > 0 && (
                              <select
                                value={override.macId ?? ''}
                                onChange={(e) =>
                                  setManualOverrides((prev) => ({
                                    ...prev,
                                    [item.key]: { ...prev[item.key], macId: e.target.value },
                                  }))
                                }
                                className="max-w-[230px] rounded border border-[#C8D6CE] bg-white px-2 py-0.5 text-[11px] text-[#18221D]"
                                aria-label="בחר התאמה ידנית במכבי פארם"
                              >
                                <option value="">קשר ידנית למכבי פארם (אופציונלי)</option>
                                {macAll.slice(0, 8).map((m) => (
                                  <option key={m.id} value={m.id}>
                                    {m.name}
                                  </option>
                                ))}
                              </select>
                            )}
                          </>
                        )}

                        {item.maccabi && !item.superPharm && (
                          <>
                            <span className="font-semibold text-[#1D4ED8]" dir="ltr">
                              מכבי פארם: {item.maccabi.name}
                            </span>
                            <span className="text-[#B45309]">· סופר-פארם: לא הותאם אוטומטית</span>
                            {spAll.length > 0 && (
                              <select
                                value={override.spId ?? ''}
                                onChange={(e) =>
                                  setManualOverrides((prev) => ({
                                    ...prev,
                                    [item.key]: { ...prev[item.key], spId: e.target.value },
                                  }))
                                }
                                className="max-w-[230px] rounded border border-[#C8D6CE] bg-white px-2 py-0.5 text-[11px] text-[#18221D]"
                                aria-label="בחר התאמה ידנית בסופר-פארם"
                              >
                                <option value="">קשר ידנית לסופר-פארם (אופציונלי)</option>
                                {spAll.slice(0, 8).map((s) => (
                                  <option key={s.id} value={s.id}>
                                    {s.name}
                                  </option>
                                ))}
                              </select>
                            )}
                          </>
                        )}
                      </div>
                    )}
                  </div>

                  <button
                    type="button"
                    onClick={() => handleAddMatch(item)}
                    className={`inline-flex shrink-0 items-center gap-1 rounded px-3 py-1.5 text-xs font-extrabold transition-colors ${
                      isAdded
                        ? 'border border-[#15803D] bg-[#ECFDF5] text-[#15803D]'
                        : 'bg-[#8E1F6B] text-white hover:bg-[#741757]'
                    }`}
                  >
                    {isAdded ? (
                      <>
                        <Check className="h-3.5 w-3.5" />
                        <span>נוסף לסל</span>
                      </>
                    ) : (
                      <>
                        <Plus className="h-3.5 w-3.5" />
                        <span>הוסף לסל</span>
                      </>
                    )}
                  </button>
                </li>
              );
            })}
          </ul>
        )}

        {!loading && query.trim().length >= 2 && unified.length === 0 && !searchErr && (
          <p className="mt-2.5 text-xs font-medium text-[#4A5A52]">
            לא נמצאו תרופות תואמות עבור &ldquo;{query.trim()}&rdquo;. נסו איות אחר בעברית או באנגלית.
          </p>
        )}
      </div>
    </section>
  );
}
