'use client';

import type {
  BranchMultiAvailability,
  RequestedMedicationSummary,
  SplitPlan,
} from '@/lib/types';
import BranchRow from './BranchRow';

interface BranchListProps {
  branches: BranchMultiAvailability[];
  medications: RequestedMedicationSummary[];
  selectedBranchId: string | null;
  splitPlan: SplitPlan | null;
  onlyAvailable: boolean;
  googleHoursConfigured: boolean | null;
  onShowAllBranches: () => void;
  onSelectBranch: (id: string) => void;
}

export default function BranchList({
  branches,
  medications,
  selectedBranchId,
  splitPlan,
  onlyAvailable,
  googleHoursConfigured,
  onShowAllBranches,
  onSelectBranch,
}: BranchListProps) {
  const splitStopIndexMap = new Map<string, number>();
  splitPlan?.stops.forEach((s, idx) => {
    splitStopIndexMap.set(s.branch.id, idx);
  });

  if (branches.length === 0) {
    return (
      <div className="p-6 text-center">
        <p className="text-sm font-extrabold text-[#18221D]">
          {onlyAvailable
            ? 'לא נמצאו סניפים עם מלאי זמין לתרופות שנבחרו בסינון הנוכחי.'
            : 'לא נמצאו סניפים באזור המבוקש.'}
        </p>
        {onlyAvailable && (
          <button
            type="button"
            onClick={onShowAllBranches}
            className="mt-3 rounded border border-[#163B2D] bg-[#EEF3EF] px-3.5 py-1.5 text-xs font-extrabold text-[#163B2D] hover:bg-[#DFEAE2]"
          >
            הצג גם סניפים שאזלו מהמלאי
          </button>
        )}
      </div>
    );
  }

  return (
    <div>
      {branches.map((branch) => (
        <BranchRow
          key={branch.id}
          branch={branch}
          medications={medications}
          isSelected={selectedBranchId === branch.id}
          splitStopIndex={splitStopIndexMap.get(branch.id) ?? null}
          googleHoursConfigured={googleHoursConfigured}
          onSelect={() => onSelectBranch(branch.id)}
        />
      ))}
    </div>
  );
}
