'use client';

import { useEffect, useState } from 'react';
import { Check, Loader2, Search, X } from 'lucide-react';
import type {
  MedicationCandidate,
  MedicationForm,
  SavedMedication,
} from '@/lib/types';
import { HEBREW_FORM_LABELS } from '@/lib/drug-matcher';

const QUICK_EXAMPLES: Array<{ query: string; form: MedicationForm; strength: string }> = [
  { query: 'Humalog lispro vial 10ml', form: 'vial', strength: '10ml' },
  { query: 'אקמול 500 מ״ג', form: 'tablet', strength: '500mg' },
  { query: 'אוגמנטין 400 סירופ', form: 'syrup', strength: '400mg' },
  { query: 'Ventolin inhaler', form: 'inhaler', strength: '100mcg' },
];

interface SearchApiResponse {
  superPharm: MedicationCandidate[];
  maccabi: MedicationCandidate[];
  resolvedEnglishTerms?: string[];
  errors?: { superPharm?: string; maccabi?: string };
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
  const [form, setForm] = useState<MedicationForm>('any');
  const [strength, setStrength] = useState('');
  const [label, setLabel] = useState('');

  const [loading, setLoading] = useState(false);
  const [searchErr, setSearchErr] = useState<string | null>(null);
  const [spResults, setSpResults] = useState<MedicationCandidate[]>([]);
  const [macResults, setMacResults] = useState<MedicationCandidate[]>([]);
  const [chainErrors, setChainErrors] = useState<{ superPharm?: string; maccabi?: string }>({});

  const [selectedSp, setSelectedSp] = useState<MedicationCandidate | null>(null);
  const [selectedMac, setSelectedMac] = useState<MedicationCandidate | null>(null);

  useEffect(() => {
    if (!open) return;
    if (editingMed) {
      setQuery(editingMed.spec.query);
      setForm(editingMed.spec.form);
      setStrength(editingMed.spec.strength);
      setLabel(editingMed.label);
      setSelectedSp(editingMed.superPharm);
      setSelectedMac(editingMed.maccabi);
    } else {
      setQuery('');
      setForm('any');
      setStrength('');
      setLabel('');
      setSelectedSp(null);
      setSelectedMac(null);
    }
    setSpResults([]);
    setMacResults([]);
    setChainErrors({});
    setSearchErr(null);
  }, [open, editingMed]);

  const runSearch = async (
    targetQuery: string,
    targetForm: MedicationForm,
    targetStrength: string,
  ) => {
    const trimmed = targetQuery.trim();
    if (trimmed.length < 2) {
      setSearchErr('נא להזין שם תרופה (לפחות 2 תווים)');
      return;
    }

    setLoading(true);
    setSearchErr(null);
    try {
      const params = new URLSearchParams({
        q: trimmed,
        form: targetForm,
        strength: targetStrength.trim(),
      });
      const res = await fetch(`/api/medications/search?${params.toString()}`);
      const data = (await res.json()) as SearchApiResponse & { error?: string };
      if (!res.ok) {
        setSearchErr(data.error ?? 'שגיאה בחיפוש בקטלוג התרופות');
        return;
      }
      setSpResults(data.superPharm ?? []);
      setMacResults(data.maccabi ?? []);
      setChainErrors(data.errors ?? {});

      setSelectedSp(data.superPharm?.[0] ?? null);
      setSelectedMac(data.maccabi?.[0] ?? null);
      if (!label.trim()) {
        setLabel(trimmed);
      }
    } catch {
      setSearchErr('תקלת תקשורת בחיפוש התרופה');
    } finally {
      setLoading(false);
    }
  };

  if (!open) return null;

  const handleSave = () => {
    const finalLabel = label.trim() || query.trim();
    if (!finalLabel) return;
    const saved: SavedMedication = {
      id: editingMed?.id ?? `med_${Date.now()}_${Math.random().toString(36).slice(2, 6)}`,
      label: finalLabel,
      spec: {
        query: query.trim() || finalLabel,
        form,
        strength: strength.trim(),
      },
      superPharm: selectedSp,
      maccabi: selectedMac,
      active: true,
      updatedAt: new Date().toISOString(),
    };
    onSave(saved);
    onClose();
  };

  return (
    <section
      aria-label="הגדרת תרופה מדויקת"
      className="border-b-2 border-[#163B2D] bg-white px-4 py-4 shadow-sm"
    >
      <div className="mx-auto max-w-7xl">
        <div className="mb-3 flex items-center justify-between gap-2">
          <h2 className="text-base font-extrabold text-[#163B2D]">
            {editingMed ? `עריכת תרופה: ${editingMed.label}` : 'הוספת תרופה בהגדרה מדויקת'}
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

        {/* Strict definition inputs */}
        <form
          onSubmit={(e) => {
            e.preventDefault();
            runSearch(query, form, strength);
          }}
          className="grid gap-2.5 sm:grid-cols-12"
        >
          <div className="sm:col-span-5">
            <label className="mb-1 block text-xs font-bold text-[#18221D]">
              שם תרופה / חומר פעיל (עברית או אנגלית)
            </label>
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="לדוגמה: Humalog lispro vial 10ml או אקמול"
              className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] px-3 py-2 text-sm text-[#18221D] placeholder:text-[#4A5A52]"
            />
          </div>

          <div className="sm:col-span-3">
            <label className="mb-1 block text-xs font-bold text-[#18221D]">צורת מתן</label>
            <select
              value={form}
              onChange={(e) => setForm(e.target.value as MedicationForm)}
              className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] px-2.5 py-2 text-sm text-[#18221D]"
            >
              {(Object.entries(HEBREW_FORM_LABELS) as [MedicationForm, string][]).map(
                ([val, text]) => (
                  <option key={val} value={val}>
                    {text}
                  </option>
                ),
              )}
            </select>
          </div>

          <div className="sm:col-span-2">
            <label className="mb-1 block text-xs font-bold text-[#18221D]">מינון / נפח</label>
            <input
              type="text"
              value={strength}
              onChange={(e) => setStrength(e.target.value)}
              placeholder="10ml / 500mg"
              className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] px-3 py-2 text-sm text-[#18221D] placeholder:text-[#4A5A52]"
            />
          </div>

          <div className="flex items-end sm:col-span-2">
            <button
              type="submit"
              disabled={loading}
              className="inline-flex w-full items-center justify-center gap-1.5 rounded bg-[#163B2D] px-3 py-2 text-sm font-extrabold text-white transition-colors hover:bg-[#214E3D] disabled:opacity-60"
            >
              {loading ? (
                <Loader2 className="h-4 w-4 animate-spin" />
              ) : (
                <Search className="h-4 w-4" />
              )}
              <span>חפש בשתי הרשתות</span>
            </button>
          </div>
        </form>

        {/* Quick precise examples */}
        <div className="mt-2 flex flex-wrap items-center gap-1.5 text-xs">
          <span className="font-semibold text-[#4A5A52]">דוגמאות חיפוש מדויק:</span>
          {QUICK_EXAMPLES.map((ex) => (
            <button
              key={ex.query}
              type="button"
              onClick={() => {
                setQuery(ex.query);
                setForm(ex.form);
                setStrength(ex.strength);
                setLabel(ex.query);
                runSearch(ex.query, ex.form, ex.strength);
              }}
              className="rounded border border-[#C8D6CE] bg-[#EEF3EF] px-2 py-0.5 text-[11px] font-bold text-[#163B2D] hover:bg-[#DFEAE2]"
            >
              {ex.query}
            </button>
          ))}
        </div>

        {searchErr && (
          <p className="mt-3 rounded border border-[#FECACA] bg-[#FEF2F2] px-3 py-2 text-xs font-bold text-[#B91C1C]">
            {searchErr}
          </p>
        )}

        {/* Dual-chain live candidate selector */}
        {(spResults.length > 0 ||
          macResults.length > 0 ||
          chainErrors.superPharm ||
          chainErrors.maccabi ||
          selectedSp ||
          selectedMac) && (
          <div className="mt-4 grid gap-4 border-t border-[#DCE4DF] pt-3 lg:grid-cols-2">
            {/* Super-Pharm matches */}
            <div>
              <div className="mb-2 flex items-center justify-between">
                <span className="inline-flex items-center gap-1.5 text-xs font-extrabold text-[#0D7A66]">
                  סופר-פארם ({spResults.length} תוצאות)
                </span>
                {selectedSp && (
                  <button
                    type="button"
                    onClick={() => setSelectedSp(null)}
                    className="text-[11px] font-bold text-[#4A5A52] underline"
                  >
                    ללא התאמה בסופר-פארם
                  </button>
                )}
              </div>

              {chainErrors.superPharm && (
                <p className="mb-2 rounded border border-[#FECACA] bg-[#FEF2F2] px-2.5 py-1.5 text-xs font-semibold text-[#B91C1C]">
                  {chainErrors.superPharm}
                </p>
              )}

              {spResults.length === 0 && !chainErrors.superPharm && !selectedSp ? (
                <p className="rounded border border-[#DCE4DF] bg-[#FAFAF8] px-3 py-2 text-xs text-[#4A5A52]">
                  לא נמצאו מוצרים תואמים בקטלוג סופר-פארם.
                </p>
              ) : (
                <div className="max-h-52 space-y-1.5 overflow-y-auto pl-1">
                  {(spResults.length > 0 ? spResults.slice(0, 8) : selectedSp ? [selectedSp] : []).map(
                    (cand) => {
                      const chosen = selectedSp?.id === cand.id;
                      return (
                        <button
                          key={cand.id}
                          type="button"
                          onClick={() => setSelectedSp(cand)}
                          className={`flex w-full items-start justify-between gap-2 rounded border px-2.5 py-2 text-right text-xs transition-colors ${
                            chosen
                              ? 'border-[#8E1F6B] bg-[#F9EFF6] text-[#18221D]'
                              : 'border-[#DCE4DF] bg-[#FAFAF8] text-[#18221D] hover:bg-[#EEF3EF]'
                          }`}
                        >
                          <div className="min-w-0 flex-1">
                            <div className="font-bold leading-snug">{cand.name}</div>
                            {cand.subtitle && (
                              <div className="mt-0.5 text-[11px] text-[#4A5A52]">{cand.subtitle}</div>
                            )}
                            <div className="mt-1 flex flex-wrap gap-1">
                              {cand.isPrescription && (
                                <span className="rounded border border-[#C8D6CE] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#163B2D]">
                                  מרשם
                                </span>
                              )}
                              {cand.matchedQualifiers?.map((q) => (
                                <span
                                  key={q}
                                  className="rounded bg-[#ECFDF5] px-1.5 py-0.5 text-[10px] font-bold text-[#15803D]"
                                >
                                  תואם: {q}
                                </span>
                              ))}
                              {cand.mismatchedQualifiers?.map((q) => (
                                <span
                                  key={q}
                                  className="rounded bg-[#FFFBEB] px-1.5 py-0.5 text-[10px] font-bold text-[#B45309]"
                                >
                                  {q}
                                </span>
                              ))}
                            </div>
                          </div>
                          <span
                            className={`mt-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full border ${
                              chosen
                                ? 'border-[#8E1F6B] bg-[#8E1F6B] text-white'
                                : 'border-[#C8D6CE] bg-white text-transparent'
                            }`}
                          >
                            <Check className="h-3 w-3" />
                          </span>
                        </button>
                      );
                    },
                  )}
                </div>
              )}
            </div>

            {/* Maccabi matches */}
            <div>
              <div className="mb-2 flex items-center justify-between">
                <span className="inline-flex items-center gap-1.5 text-xs font-extrabold text-[#1D4ED8]">
                  מכבי פארם ({macResults.length} תוצאות)
                </span>
                {selectedMac && (
                  <button
                    type="button"
                    onClick={() => setSelectedMac(null)}
                    className="text-[11px] font-bold text-[#4A5A52] underline"
                  >
                    ללא התאמה במכבי
                  </button>
                )}
              </div>

              {chainErrors.maccabi && (
                <p className="mb-2 rounded border border-[#FECACA] bg-[#FEF2F2] px-2.5 py-1.5 text-xs font-semibold text-[#B91C1C]">
                  {chainErrors.maccabi}
                </p>
              )}

              {macResults.length === 0 && !chainErrors.maccabi && !selectedMac ? (
                <p className="rounded border border-[#DCE4DF] bg-[#FAFAF8] px-3 py-2 text-xs text-[#4A5A52]">
                  לא נמצאה התאמה בקטלוג מכבי פארם (במכבי החיפוש הוא באנגלית — נסו שם לועזי מדויק).
                </p>
              ) : (
                <div className="max-h-52 space-y-1.5 overflow-y-auto pl-1">
                  {(macResults.length > 0 ? macResults.slice(0, 8) : selectedMac ? [selectedMac] : []).map(
                    (cand) => {
                      const chosen = selectedMac?.id === cand.id;
                      return (
                        <button
                          key={cand.id}
                          type="button"
                          onClick={() => setSelectedMac(cand)}
                          className={`flex w-full items-start justify-between gap-2 rounded border px-2.5 py-2 text-right text-xs transition-colors ${
                            chosen
                              ? 'border-[#8E1F6B] bg-[#F9EFF6] text-[#18221D]'
                              : 'border-[#DCE4DF] bg-[#FAFAF8] text-[#18221D] hover:bg-[#EEF3EF]'
                          }`}
                        >
                          <div className="min-w-0 flex-1">
                            <div className="font-bold leading-snug" dir="ltr">
                              {cand.name}
                            </div>
                            <div className="mt-1 flex flex-wrap gap-1">
                              <span className="tabular-nums rounded border border-[#C8D6CE] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#4A5A52]">
                                Largo {cand.id}
                              </span>
                              {cand.isPrescription && (
                                <span className="rounded border border-[#C8D6CE] bg-white px-1.5 py-0.5 text-[10px] font-bold text-[#163B2D]">
                                  מרשם
                                </span>
                              )}
                              {cand.matchedQualifiers?.map((q) => (
                                <span
                                  key={q}
                                  className="rounded bg-[#ECFDF5] px-1.5 py-0.5 text-[10px] font-bold text-[#15803D]"
                                >
                                  תואם: {q}
                                </span>
                              ))}
                              {cand.mismatchedQualifiers?.map((q) => (
                                <span
                                  key={q}
                                  className="rounded bg-[#FFFBEB] px-1.5 py-0.5 text-[10px] font-bold text-[#B45309]"
                                >
                                  {q}
                                </span>
                              ))}
                            </div>
                          </div>
                          <span
                            className={`mt-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-full border ${
                              chosen
                                ? 'border-[#8E1F6B] bg-[#8E1F6B] text-white'
                                : 'border-[#C8D6CE] bg-white text-transparent'
                            }`}
                          >
                            <Check className="h-3 w-3" />
                          </span>
                        </button>
                      );
                    },
                  )}
                </div>
              )}
            </div>
          </div>
        )}

        {/* Display label & save */}
        <div className="mt-4 flex flex-wrap items-end justify-between gap-3 border-t border-[#DCE4DF] pt-3">
          <div className="min-w-[220px] flex-1">
            <label className="mb-1 block text-xs font-bold text-[#18221D]">
              שם תצוגה בארון התרופות השמור
            </label>
            <input
              type="text"
              value={label}
              onChange={(e) => setLabel(e.target.value)}
              placeholder={query.trim() || 'לדוגמה: Humalog Vial 10ml'}
              className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] px-3 py-1.5 text-sm text-[#18221D]"
            />
          </div>

          <button
            type="button"
            disabled={!selectedSp && !selectedMac}
            onClick={handleSave}
            className="inline-flex items-center gap-1.5 rounded bg-[#8E1F6B] px-4 py-2 text-sm font-extrabold text-white transition-colors hover:bg-[#741757] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Check className="h-4 w-4" />
            <span>שמור לארון התרופות</span>
          </button>
        </div>
      </div>
    </section>
  );
}
