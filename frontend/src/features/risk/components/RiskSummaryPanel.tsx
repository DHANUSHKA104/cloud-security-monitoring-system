import React from 'react';
import { RiskAssessment, RiskCategory } from '@/types/models.types';
import { Card, CardHeader, CardBody } from '@/components/ui/Card';

interface RiskSummaryPanelProps {
  assessment: RiskAssessment;
}

const CATEGORY_THRESHOLDS: { label: RiskCategory; min: number; max: number; color: string; bg: string }[] = [
  { label: 'LOW', min: 0, max: 24.99, color: 'text-emerald-400', bg: 'bg-emerald-500' },
  { label: 'MEDIUM', min: 25, max: 49.99, color: 'text-amber-400', bg: 'bg-amber-500' },
  { label: 'HIGH', min: 50, max: 74.99, color: 'text-orange-400', bg: 'bg-orange-500' },
  { label: 'CRITICAL', min: 75, max: 100, color: 'text-red-400', bg: 'bg-red-500' },
];

export const RiskSummaryPanel: React.FC<RiskSummaryPanelProps> = ({ assessment }) => {
  const categoryBadge: Record<RiskCategory, string> = {
    LOW: 'border-emerald-500/40 bg-emerald-950/50 text-emerald-300',
    MEDIUM: 'border-amber-500/40 bg-amber-950/50 text-amber-300',
    HIGH: 'border-orange-500/40 bg-orange-950/50 text-orange-300',
    CRITICAL: 'border-red-500/40 bg-red-950/50 text-red-300',
  };

  const activeFactor = assessment.assessmentStatus === 'COMPLETE' ? 4 :
    [assessment.vulnerabilityScore, assessment.incidentScore, assessment.assetCriticalityScore, assessment.complianceScore]
      .filter((s) => s !== undefined && s !== null).length;

  return (
    <Card>
      <CardHeader
        title="Assessment Summary"
        subtitle="Current evaluation metrics and engine metadata"
      />
      <CardBody className="space-y-4">
        {/* Score and category row */}
        <div className="flex items-center justify-between gap-4">
          <div>
            <div className="text-[11px] uppercase font-mono text-gray-400 mb-1">Provisional Score</div>
            <div className="text-4xl font-bold font-mono text-gray-100">
              {assessment.provisionalScore.toFixed(1)}
              <span className="text-sm text-gray-400 ml-1 font-normal">/ 100</span>
            </div>
          </div>
          <div className="text-right">
            <div className="text-[11px] uppercase font-mono text-gray-400 mb-1">Risk Category</div>
            <span className={`text-sm px-3 py-1 rounded-full font-mono font-bold tracking-wider border ${categoryBadge[assessment.category]}`}>
              {assessment.category}
            </span>
          </div>
        </div>

        {/* Category range gradient bar */}
        <div>
          <div className="text-[11px] uppercase font-mono text-gray-500 mb-1.5">Score Position</div>
          <div className="relative h-4 rounded-full overflow-hidden flex">
            {CATEGORY_THRESHOLDS.map((t) => (
              <div key={t.label} className={`flex-1 ${t.bg} opacity-30`} />
            ))}
            {/* Needle */}
            <div
              className="absolute top-0 bottom-0 w-0.5 bg-white shadow shadow-white/60"
              style={{ left: `${Math.min(Math.max(assessment.provisionalScore, 1), 99)}%` }}
            />
          </div>
          <div className="flex justify-between text-[10px] font-mono text-gray-500 mt-1">
            <span className="text-emerald-400">LOW</span>
            <span className="text-amber-400">MEDIUM</span>
            <span className="text-orange-400">HIGH</span>
            <span className="text-red-400">CRITICAL</span>
          </div>
        </div>

        {/* Meta rows */}
        <div className="border-t border-gray-800 pt-4 space-y-2">
          {[
            {
              label: 'Assessment Status',
              value: assessment.assessmentStatus,
              valueClass: assessment.assessmentStatus === 'COMPLETE' ? 'text-emerald-400' : 'text-amber-400',
            },
            {
              label: 'Factor Coverage',
              value: `${assessment.coveragePercentage.toFixed(0)}%`,
              valueClass: assessment.coveragePercentage >= 100 ? 'text-emerald-400' : 'text-amber-400',
            },
            {
              label: 'Active Factors',
              value: `${activeFactor} / 4`,
              valueClass: 'text-purple-300',
            },
          ].map(({ label, value, valueClass }) => (
            <div key={label} className="flex items-center justify-between text-xs">
              <span className="text-gray-400 font-mono">{label}</span>
              <span className={`font-semibold font-mono ${valueClass}`}>{value}</span>
            </div>
          ))}
        </div>

        {/* Category thresholds table */}
        <div className="border-t border-gray-800 pt-4">
          <div className="text-[11px] uppercase font-mono text-gray-500 mb-2">Category Thresholds</div>
          <div className="space-y-1">
            {CATEGORY_THRESHOLDS.map((t) => {
              const isActive = assessment.category === t.label;
              return (
                <div
                  key={t.label}
                  className={`flex items-center justify-between text-[11px] font-mono px-2 py-1 rounded ${
                    isActive ? 'bg-gray-800/80 ring-1 ring-gray-700' : ''
                  }`}
                >
                  <span className={t.color}>{t.label}</span>
                  <span className="text-gray-400">
                    {t.min.toFixed(0)} – {t.max === 100 ? '100.0' : t.max.toFixed(0)}
                  </span>
                  {isActive && (
                    <span className="text-[10px] text-purple-300 font-semibold">◀ current</span>
                  )}
                </div>
              );
            })}
          </div>
        </div>
      </CardBody>
    </Card>
  );
};
