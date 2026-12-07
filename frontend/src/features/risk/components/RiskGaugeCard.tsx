import React from 'react';
import { RiskCategory } from '@/types/models.types';

interface RiskGaugeCardProps {
  score: number;
  category: RiskCategory;
  coveragePercentage: number;
  assessmentStatus: string;
}

export const RiskGaugeCard: React.FC<RiskGaugeCardProps> = ({
  score,
  category,
  coveragePercentage,
  assessmentStatus,
}) => {
  const categoryConfig: Record<
    RiskCategory,
    {
      badge: string;
      text: string;
      barColor: string;
      gradient: string;
      glow: string;
      description: string;
    }
  > = {
    LOW: {
      badge: 'border-emerald-500/40 bg-emerald-950/50 text-emerald-300',
      text: 'text-emerald-400',
      barColor: 'bg-emerald-500',
      gradient: 'from-emerald-500/20 via-emerald-600/10 to-transparent',
      glow: 'shadow-emerald-950/50 border-emerald-500/30',
      description: 'System posture is within acceptable risk tolerance thresholds. Routine monitoring active.',
    },
    MEDIUM: {
      badge: 'border-amber-500/40 bg-amber-950/50 text-amber-300',
      text: 'text-amber-400',
      barColor: 'bg-amber-500',
      gradient: 'from-amber-500/20 via-amber-600/10 to-transparent',
      glow: 'shadow-amber-950/50 border-amber-500/30',
      description: 'Elevated telemetry signals detected. Remediate open medium vulnerabilities and triaged incidents.',
    },
    HIGH: {
      badge: 'border-orange-500/40 bg-orange-950/50 text-orange-300',
      text: 'text-orange-400',
      barColor: 'bg-orange-500',
      gradient: 'from-orange-500/20 via-orange-600/10 to-transparent',
      glow: 'shadow-orange-950/50 border-orange-500/30',
      description: 'High enterprise risk exposure. Critical assets affected or high-priority incidents unmitigated.',
    },
    CRITICAL: {
      badge: 'border-red-500/40 bg-red-950/50 text-red-300',
      text: 'text-red-400',
      barColor: 'bg-red-500',
      gradient: 'from-red-500/20 via-red-600/10 to-transparent',
      glow: 'shadow-red-950/50 border-red-500/30',
      description: 'Critical enterprise vulnerability or multiple P1 security incidents requiring immediate SOC intervention.',
    },
  };

  const current = categoryConfig[category] || categoryConfig.LOW;
  const clampedScore = Math.min(Math.max(score, 0), 100);

  return (
    <div
      className={`relative overflow-hidden rounded-xl bg-gray-900/90 border p-6 shadow-xl flex flex-col justify-between ${current.glow} bg-gradient-to-b ${current.gradient}`}
    >
      <div>
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2">
            <span className="text-xs font-semibold uppercase tracking-wider text-gray-400">
              Provisional Risk Score
            </span>
            <span className="text-[10px] px-1.5 py-0.5 rounded font-mono text-purple-300 bg-purple-950/60 border border-purple-800/40">
              0 - 100
            </span>
          </div>
          <span
            className={`text-xs px-2.5 py-1 rounded-full font-mono font-bold tracking-wider border shadow-sm ${current.badge}`}
          >
            {category} RISK
          </span>
        </div>

        <div className="flex items-baseline gap-3 my-2">
          <span className={`text-5xl sm:text-6xl font-extrabold font-mono tracking-tight ${current.text}`}>
            {score.toFixed(1)}
          </span>
          <span className="text-sm text-gray-400 font-mono">/ 100.0</span>
        </div>

        {/* Progress Bar with Category Threshold Markers */}
        <div className="mt-4 mb-2">
          <div className="w-full bg-gray-950 h-3 rounded-full overflow-hidden p-0.5 border border-gray-800">
            <div
              className={`h-full rounded-full transition-all duration-700 ${current.barColor}`}
              style={{ width: `${Math.max(clampedScore, 3)}%` }}
            />
          </div>

          <div className="flex justify-between text-[10px] font-mono text-gray-500 mt-1.5 px-0.5">
            <span className="text-emerald-400">0 LOW</span>
            <span className="text-amber-400">25 MED</span>
            <span className="text-orange-400">50 HIGH</span>
            <span className="text-red-400">75 CRIT</span>
            <span>100</span>
          </div>
        </div>

        <p className="text-xs text-gray-300 mt-3 leading-relaxed">
          {current.description}
        </p>
      </div>

      <div className="mt-6 pt-4 border-t border-gray-800/80 flex items-center justify-between text-[11px] text-gray-400">
        <div className="flex items-center gap-1.5 font-mono">
          <span className="text-gray-500">STATUS:</span>
          <span className={assessmentStatus === 'COMPLETE' ? 'text-emerald-400' : 'text-amber-400'}>
            {assessmentStatus}
          </span>
        </div>
        <div className="flex items-center gap-1.5 font-mono">
          <span className="text-gray-500">COVERAGE:</span>
          <span className="text-purple-300 font-semibold">{coveragePercentage.toFixed(0)}%</span>
        </div>
      </div>
    </div>
  );
};
