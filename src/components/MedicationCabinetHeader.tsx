'use client';

import { useEffect, useRef, useState } from 'react';
import {
  Check,
  ChevronDown,
  LocateFixed,
  MapPin,
  Pencil,
  Plus,
  Search,
  Trash2,
  X,
} from 'lucide-react';
import type { SavedMedication, UserLocation } from '@/lib/types';
import { HEBREW_FORM_LABELS } from '@/lib/drug-matcher';

const QUICK_CITIES: UserLocation[] = [
  { lat: 32.0853, lng: 34.7818, label: 'תל אביב - יפו', cityName: 'תל אביב - יפו' },
  { lat: 31.7683, lng: 35.2137, label: 'ירושלים', cityName: 'ירושלים' },
  { lat: 32.794, lng: 34.9896, label: 'חיפה', cityName: 'חיפה' },
  { lat: 31.973, lng: 34.7925, label: 'ראשון לציון', cityName: 'ראשון לציון' },
  { lat: 31.253, lng: 34.7915, label: 'באר שבע', cityName: 'באר שבע' },
];

interface MedicationCabinetHeaderProps {
  location: UserLocation;
  onLocationChange: (loc: UserLocation) => void;
  cabinet: SavedMedication[];
  onToggleMedication: (id: string) => void;
  onEditMedication: (med: SavedMedication) => void;
  onRemoveMedication: (id: string) => void;
  onOpenAddDrawer: () => void;
  onCheckAvailability: () => void;
  isChecking: boolean;
  isDrawerOpen: boolean;
}

export default function MedicationCabinetHeader({
  location,
  onLocationChange,
  cabinet,
  onToggleMedication,
  onEditMedication,
  onRemoveMedication,
  onOpenAddDrawer,
  onCheckAvailability,
  isChecking,
  isDrawerOpen,
}: MedicationCabinetHeaderProps) {
  const [locOpen, setLocOpen] = useState(false);
  const [addrQuery, setAddrQuery] = useState('');
  const [predictions, setPredictions] = useState<UserLocation[]>([]);
  const [locLoading, setLocLoading] = useState(false);
  const [gpsError, setGpsError] = useState<string | null>(null);
  const panelRef = useRef<HTMLDivElement>(null);

  useEffect(() => {
    function handleOutside(e: MouseEvent) {
      if (panelRef.current && !panelRef.current.contains(e.target as Node)) {
        setLocOpen(false);
      }
    }
    if (locOpen) {
      document.addEventListener('mousedown', handleOutside);
      return () => document.removeEventListener('mousedown', handleOutside);
    }
  }, [locOpen]);

  useEffect(() => {
    const trimmed = addrQuery.trim();
    if (!locOpen || trimmed.length < 2) {
      setPredictions([]);
      return;
    }
    const timer = setTimeout(async () => {
      setLocLoading(true);
      try {
        const res = await fetch(`/api/locations/autocomplete?q=${encodeURIComponent(trimmed)}`);
        const data = (await res.json()) as { predictions?: UserLocation[] };
        setPredictions(data.predictions ?? []);
      } catch {
        setPredictions([]);
      } finally {
        setLocLoading(false);
      }
    }, 300);
    return () => clearTimeout(timer);
  }, [addrQuery, locOpen]);

  const handleUseGps = () => {
    setGpsError(null);
    if (!navigator.geolocation) {
      setGpsError('הדפדפן אינו תומך בזיהוי מיקום GPS');
      return;
    }
    setLocLoading(true);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const { latitude, longitude } = pos.coords;
        try {
          const res = await fetch(
            `/api/locations/reverse?lat=${encodeURIComponent(String(latitude))}&lng=${encodeURIComponent(String(longitude))}`,
          );
          const data = (await res.json()) as { location?: UserLocation; error?: string };
          if (res.ok && data.location) {
            onLocationChange(data.location);
            setLocOpen(false);
          } else {
            setGpsError(data.error ?? 'לא ניתן לזהות כתובת בישראל מה-GPS');
          }
        } catch {
          setGpsError('שגיאת רשת בזיהוי הכתובת');
        } finally {
          setLocLoading(false);
        }
      },
      () => {
        setLocLoading(false);
        setGpsError('הרשאת המיקום נדחתה. בחרו עיר או כתובת ידנית.');
      },
      { enableHighAccuracy: true, timeout: 8000 },
    );
  };

  const activeCount = cabinet.filter((m) => m.active).length;

  return (
    <header className="sticky top-0 z-30 border-b border-[#0E281E] bg-[#163B2D] text-[#FAFAF8]">
      <div className="mx-auto max-w-7xl px-4 py-3">
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h1 className="text-lg font-extrabold tracking-tight sm:text-xl">איתור מלאי תרופות</h1>

          <div className="relative" ref={panelRef}>
            <button
              type="button"
              onClick={() => setLocOpen((prev) => !prev)}
              className="inline-flex items-center gap-1.5 rounded border border-[#3B6B58] bg-[#214E3D] px-2.5 py-1.5 text-xs font-semibold text-[#FAFAF8] transition-colors hover:bg-[#2A5E4A]"
              aria-expanded={locOpen}
            >
              <MapPin className="h-3.5 w-3.5 text-[#C7DDD0]" />
              <span className="max-w-[180px] truncate">{location.label}</span>
              <ChevronDown className="h-3.5 w-3.5 text-[#C7DDD0]" />
            </button>

            {locOpen && (
              <div className="fixed inset-x-3 top-14 z-50 rounded border border-[#163B2D] bg-white p-3 text-[#18221D] shadow-xl sm:absolute sm:inset-x-auto sm:left-0 sm:top-full sm:mt-1.5 sm:w-80">
                <div className="mb-2 flex items-center justify-between">
                  <span className="text-xs font-bold text-[#163B2D]">בחירת אזור חיפוש</span>
                  <button
                    type="button"
                    onClick={() => setLocOpen(false)}
                    className="rounded p-1 text-[#4A5A52] hover:bg-[#EEF3EF]"
                    aria-label="סגור חלון מיקום"
                  >
                    <X className="h-4 w-4" />
                  </button>
                </div>

                <button
                  type="button"
                  onClick={handleUseGps}
                  disabled={locLoading}
                  className="mb-2.5 flex w-full items-center justify-center gap-1.5 rounded border border-[#163B2D] bg-[#EEF3EF] px-3 py-2 text-xs font-bold text-[#163B2D] transition-colors hover:bg-[#DFEAE2] disabled:opacity-60"
                >
                  <LocateFixed className="h-3.5 w-3.5" />
                  <span>{locLoading ? 'מאתר מיקום...' : 'השתמש במיקום הנוכחי (GPS)'}</span>
                </button>

                {gpsError && (
                  <p className="mb-2 rounded border border-[#FECACA] bg-[#FEF2F2] px-2.5 py-1.5 text-xs font-medium text-[#B91C1C]">
                    {gpsError}
                  </p>
                )}

                <label className="relative block">
                  <Search className="pointer-events-none absolute right-2.5 top-2.5 h-3.5 w-3.5 text-[#4A5A52]" />
                  <input
                    type="text"
                    value={addrQuery}
                    onChange={(e) => setAddrQuery(e.target.value)}
                    placeholder="הקלד רחוב או עיר בישראל..."
                    className="w-full rounded border border-[#C8D6CE] bg-[#FAFAF8] py-1.5 pr-8 pl-2.5 text-xs text-[#18221D] placeholder:text-[#4A5A52]"
                  />
                </label>

                {predictions.length > 0 && (
                  <ul className="mt-2 max-h-44 overflow-y-auto divide-y divide-[#DCE4DF] rounded border border-[#DCE4DF]">
                    {predictions.map((pred) => (
                      <li key={`${pred.label}-${pred.lat}`}>
                        <button
                          type="button"
                          onClick={() => {
                            onLocationChange(pred);
                            setAddrQuery('');
                            setPredictions([]);
                            setLocOpen(false);
                          }}
                          className="flex w-full items-center justify-between px-2.5 py-2 text-right text-xs font-medium hover:bg-[#EEF3EF]"
                        >
                          <span>{pred.label}</span>
                          <span className="text-[11px] text-[#4A5A52]">{pred.cityName}</span>
                        </button>
                      </li>
                    ))}
                  </ul>
                )}

                <div className="mt-2.5 border-t border-[#DCE4DF] pt-2">
                  <div className="mb-1.5 text-[11px] font-semibold text-[#4A5A52]">ערים מרכזיות:</div>
                  <div className="flex flex-wrap gap-1.5">
                    {QUICK_CITIES.map((city) => (
                      <button
                        key={city.cityName}
                        type="button"
                        onClick={() => {
                          onLocationChange(city);
                          setLocOpen(false);
                        }}
                        className="rounded border border-[#C8D6CE] bg-[#FAFAF8] px-2 py-1 text-[11px] font-semibold text-[#163B2D] hover:bg-[#EEF3EF]"
                      >
                        {city.label}
                      </button>
                    ))}
                  </div>
                </div>
              </div>
            )}
          </div>
        </div>

        {/* Saved personal medication cabinet chips */}
        <div className="mt-2.5 flex flex-wrap items-center gap-1.5">
          {cabinet.map((med) => {
            const formTag =
              med.spec.form !== 'any' ? HEBREW_FORM_LABELS[med.spec.form].split(' ')[0] : '';
            const hasWarning = !med.superPharm && !med.maccabi;
            return (
              <div
                key={med.id}
                className={`inline-flex items-center rounded border text-xs transition-colors ${
                  med.active
                    ? 'border-[#FAFAF8] bg-[#FAFAF8] text-[#18221D]'
                    : 'border-[#3B6B58] bg-[#214E3D] text-[#C7DDD0]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => onToggleMedication(med.id)}
                  className="inline-flex items-center gap-1.5 px-2.5 py-1 font-bold"
                  aria-pressed={med.active}
                >
                  <span
                    className={`inline-flex h-4 w-4 items-center justify-center rounded-full border ${
                      med.active
                        ? 'border-[#8E1F6B] bg-[#8E1F6B] text-white'
                        : 'border-[#C7DDD0] text-transparent'
                    }`}
                  >
                    <Check className="h-2.5 w-2.5" />
                  </span>
                  <span className="max-w-[175px] truncate">{med.label}</span>
                  {formTag && (
                    <span
                      className={`text-[10px] font-semibold ${
                        med.active ? 'text-[#4A5A52]' : 'text-[#C7DDD0]'
                      }`}
                    >
                      · {formTag}
                    </span>
                  )}
                  {hasWarning && (
                    <span className="text-[10px] font-bold text-[#B91C1C]">(לא ממופה)</span>
                  )}
                </button>
                <button
                  type="button"
                  onClick={() => onEditMedication(med)}
                  className={`border-r px-1.5 py-1 hover:opacity-80 ${
                    med.active ? 'border-[#DCE4DF] text-[#4A5A52]' : 'border-[#3B6B58] text-[#C7DDD0]'
                  }`}
                  aria-label={`ערוך התאמת תרופה ${med.label}`}
                  title="ערוך הגדרה והתאמה לרשתות"
                >
                  <Pencil className="h-3 w-3" />
                </button>
                <button
                  type="button"
                  onClick={() => onRemoveMedication(med.id)}
                  className={`border-r px-1.5 py-1 hover:opacity-80 ${
                    med.active ? 'border-[#DCE4DF] text-[#B91C1C]' : 'border-[#3B6B58] text-[#C7DDD0]'
                  }`}
                  aria-label={`הסר ${med.label}`}
                  title="הסר מארון התרופות"
                >
                  <Trash2 className="h-3 w-3" />
                </button>
              </div>
            );
          })}

          <button
            type="button"
            onClick={onOpenAddDrawer}
            className={`inline-flex items-center gap-1 rounded border px-2.5 py-1 text-xs font-extrabold transition-colors ${
              isDrawerOpen
                ? 'border-[#FAFAF8] bg-[#8E1F6B] text-white'
                : 'border-[#C7DDD0] bg-transparent text-[#FAFAF8] hover:bg-[#214E3D]'
            }`}
          >
            <Plus className="h-3.5 w-3.5" />
            <span>הוסף תרופה</span>
          </button>

          <button
            type="button"
            onClick={onCheckAvailability}
            disabled={activeCount === 0 || isChecking}
            className="mr-auto inline-flex items-center gap-1.5 rounded border border-[#8E1F6B] bg-[#8E1F6B] px-3.5 py-1.5 text-xs font-extrabold text-white transition-colors hover:bg-[#741757] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Search className="h-3.5 w-3.5" />
            <span>
              {isChecking
                ? 'בודק מלאי חי...'
                : activeCount > 0
                  ? `בדוק מלאי (${activeCount})`
                  : 'בחר תרופה לבדיקה'}
            </span>
          </button>
        </div>
      </div>
    </header>
  );
}
