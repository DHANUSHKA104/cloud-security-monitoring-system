import React from 'react';
import { Button } from '@/components/ui/Button';

interface RiskAssessmentHeaderProps {
  coveragePercentage?: number;
  assessmentStatus?: string;
  isFetching?: boolean;
  onRefresh?: () => void;
  lastUpdated?: Date;
}

export const RiskAssessmentHeader: React.FC<RiskAssessmentHeaderProps> = ({
  coveragePercentage = 100,
  assessmentStatus = 'COMPLETE',
  isFetching = false,
  onRefresh,
  lastUpdated = new Date(),
}) => {
  const isPartial = assessmentStatus !== 'COMPLETE' || coveragePercentage < 100;

  return (
    <div className="relative overflow-hidden rounded-2xl bg-gradient-to-br from-[#130f24]/95 via-[#1a1435]/90 to-[#0e0b1d]/95 border border-purple-500/25 p-6 sm:p-7 shadow-2xl shadow-purple-950/40 backdrop-blur-xl">
      {/* Twilight atmospheric ambient glow */}
      <div className="absolute -top-20 -right-20 w-72 h-72 bg-purple-600/15 rounded-full blur-3xl pointer-events-none" />
      <div className="absolute -bottom-20 -left-16 w-72 h-72 bg-indigo-600/15 rounded-full blur-3xl pointer-events-none" />

      <div className="relative z-10 flex flex-col lg:flex-row lg:items-center lg:justify-between gap-6">
        <div className="space-y-3 max-w-2xl">
          <div className="flex flex-wrap items-center gap-2 text-xs">
            <span className="px-2.5 py-1 rounded-full font-mono text-[11px] font-semibold border border-purple-500/40 bg-purple-950/50 text-purple-300">
              RISK SCORING ENGINE
            </span>

            {/* Assessment Status Pill */}
            <span
              className={`inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full font-mono text-[11px] font-medium border ${
                isPartial
                  ? 'border-amber-500/40 bg-amber-950/40 text-amber-300'
                  : 'border-emerald-500/40 bg-emerald-950/40 text-emerald-300'
              }`}
            >
              <span className="flex h-2 w-2 relative">
                <span
                  className={`animate-ping absolute inline-flex h-full w-full rounded-full ${
                    isPartial ? 'bg-amber-400' : 'bg-emerald-400'
                  } opacity-75`}
                />
                <span
                  className={`relative inline-flex rounded-full h-2 w-2 ${
                    isPartial ? 'bg-amber-400' : 'bg-emerald-400'
                  }`}
                />
              </span>
              {assessmentStatus.toUpperCase()} ({coveragePercentage.toFixed(0)}% COVERAGE)
            </span>
          </div>

          <h1 className="text-2xl sm:text-3xl lg:text-4xl font-bold font-serif tracking-tight text-transparent bg-clip-text bg-gradient-to-r from-gray-100 via-purple-100 to-purple-300">
            Security Risk Assessment
          </h1>

          <p className="text-sm sm:text-base font-medium text-purple-200/90 leading-snug">
            Provisional enterprise risk scoring weighted across vulnerabilities, security incidents, asset criticality, and compliance gaps.
          </p>

          <p className="text-xs sm:text-sm text-gray-400 font-light leading-relaxed">
            Scores are normalized from 0 (minimal risk) to 100 (critical enterprise exposure) using asymptotic exponential modeling.
          </p>
        </div>

        {/* Telemetry and Refresh Action */}
        <div className="flex flex-col sm:flex-row lg:flex-col items-start lg:items-end justify-between gap-4 shrink-0">
          <div className="text-left lg:text-right">
            <div className="text-[10px] uppercase font-mono text-gray-400">Engine Evaluation Time</div>
            <div className="text-xs font-mono text-purple-300">
              {lastUpdated.toLocaleTimeString()}
            </div>
          </div>

          <Button
            variant="secondary"
            size="sm"
            loading={isFetching}
            onClick={onRefresh}
            className="bg-purple-900/40 hover:bg-purple-800/50 text-purple-200 border border-purple-700/50 hover:border-purple-500 transition-all shadow-md shadow-purple-950/30"
          >
            <svg
              className={`w-3.5 h-3.5 mr-1.5 ${isFetching ? 'animate-spin' : ''}`}
              fill="none"
              stroke="currentColor"
              viewBox="0 0 24 24"
            >
              <path
                strokeLinecap="round"
                strokeLinejoin="round"
                strokeWidth={2}
                d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15"
              />
            </svg>
            Re-evaluate Risk
          </Button>
        </div>
      </div>

      {isPartial && (
        <div className="mt-4 p-3 rounded-lg bg-amber-950/30 border border-amber-600/30 flex items-start gap-2.5 text-xs text-amber-200">
          <svg className="w-4 h-4 text-amber-400 shrink-0 mt-0.5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z" />
          </svg>
          <div>
            <span className="font-semibold text-amber-300">Partial Telemetry Assessment:</span>{' '}
            Only {coveragePercentage.toFixed(0)}% of the total factor weights are active in this evaluation. Unmonitored factors are normalized over the active factor weights.
          </div>
        </div>
      )}
    </div>
  );
};
