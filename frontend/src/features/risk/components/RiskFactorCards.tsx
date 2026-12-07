import React from 'react';
import { RiskAssessment } from '@/types/models.types';

interface RiskFactorCardsProps {
  assessment: RiskAssessment;
}

interface FactorItem {
  id: string;
  name: string;
  weightPct: number;
  weightFactor: number;
  score: number | undefined;
  available: boolean;
  description: string;
  formula: string;
  icon: React.ReactNode;
  accentColor: string;
}

export const RiskFactorCards: React.FC<RiskFactorCardsProps> = ({ assessment }) => {
  const factors: FactorItem[] = [
    {
      id: 'vulnerability',
      name: 'Vulnerability Posture',
      weightPct: 35,
      weightFactor: 0.35,
      score: assessment.vulnerabilityScore,
      available: assessment.vulnerabilityScore !== undefined && assessment.vulnerabilityScore !== null,
      description: 'Calculated from open CVE vulnerabilities weighted by severity (Critical: 25, High: 10, Medium: 4, Low: 1).',
      formula: '35% weight · Exponential saturation (λ=45)',
      accentColor: 'border-red-500/30 text-red-400 bg-red-950/20',
      icon: (
        <svg className="w-5 h-5 text-red-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z" />
        </svg>
      ),
    },
    {
      id: 'incident',
      name: 'Active Incidents',
      weightPct: 30,
      weightFactor: 0.30,
      score: assessment.incidentScore,
      available: assessment.incidentScore !== undefined && assessment.incidentScore !== null,
      description: 'Telemetry from active, unclosed security incidents weighted by priority (P1: 35, P2: 18, P3: 8, P4: 2).',
      formula: '30% weight · Exponential saturation (λ=40)',
      accentColor: 'border-orange-500/30 text-orange-400 bg-orange-950/20',
      icon: (
        <svg className="w-5 h-5 text-orange-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M13 10V3L4 14h7v7l9-11h-7z" />
        </svg>
      ),
    },
    {
      id: 'criticality',
      name: 'Asset Criticality',
      weightPct: 20,
      weightFactor: 0.20,
      score: assessment.assetCriticalityScore,
      available:
        assessment.assetCriticalityScore !== undefined &&
        assessment.assetCriticalityScore !== null &&
        assessment.assetFactorAvailable !== false,
      description: 'Distribution of active monitored assets mapped across Critical (100), High (70), Medium (40), and Low (15).',
      formula: '20% weight · Proportional inventory average',
      accentColor: 'border-blue-500/30 text-blue-400 bg-blue-950/20',
      icon: (
        <svg className="w-5 h-5 text-blue-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M19 11H5m14 0a2 2 0 012 2v6a2 2 0 01-2 2H5a2 2 0 01-2-2v-6a2 2 0 012-2m14 0V9a2 2 0 00-2-2M5 11V9a2 2 0 012-2m0 0V5a2 2 0 012-2h6a2 2 0 012 2v2M7 7h10" />
        </svg>
      ),
    },
    {
      id: 'compliance',
      name: 'Compliance Gaps',
      weightPct: 15,
      weightFactor: 0.15,
      score: assessment.complianceScore,
      available: assessment.complianceScore !== undefined && assessment.complianceScore !== null,
      description: 'Audit findings and security control gaps across frameworks (NIST, CIS, ISO) weighted by gap severity.',
      formula: '15% weight · Exponential saturation (λ=40)',
      accentColor: 'border-purple-500/30 text-purple-400 bg-purple-950/20',
      icon: (
        <svg className="w-5 h-5 text-purple-400" fill="none" stroke="currentColor" viewBox="0 0 24 24">
          <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M9 12l2 2 4-4m6 2a9 9 0 11-18 0 9 9 0 0118 0z" />
        </svg>
      ),
    },
  ];

  const getScoreColor = (score: number) => {
    if (score < 25) return 'text-emerald-400';
    if (score < 50) return 'text-amber-400';
    if (score < 75) return 'text-orange-400';
    return 'text-red-400';
  };

  const getBarColor = (score: number) => {
    if (score < 25) return 'bg-emerald-500';
    if (score < 50) return 'bg-amber-500';
    if (score < 75) return 'bg-orange-500';
    return 'bg-red-500';
  };

  return (
    <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
      {factors.map((factor) => {
        const rawScore = factor.score ?? 0;
        const contribution = factor.available ? (rawScore * factor.weightFactor) : 0;

        return (
          <div
            key={factor.id}
            className="p-5 rounded-xl bg-gray-900/90 border border-gray-800 shadow-sm flex flex-col justify-between hover:border-gray-700 transition-all"
          >
            <div>
              <div className="flex items-center justify-between mb-3">
                <div className="flex items-center gap-2">
                  <div className={`p-2 rounded-lg border ${factor.accentColor}`}>
                    {factor.icon}
                  </div>
                  <div>
                    <h3 className="text-sm font-semibold text-gray-200">{factor.name}</h3>
                    <span className="text-[11px] font-mono text-gray-400">{factor.weightPct}% Weight</span>
                  </div>
                </div>

                {factor.available ? (
                  <span className="text-[10px] px-2 py-0.5 rounded font-mono font-medium border border-emerald-500/30 bg-emerald-950/40 text-emerald-300">
                    ACTIVE
                  </span>
                ) : (
                  <span className="text-[10px] px-2 py-0.5 rounded font-mono font-medium border border-gray-700 bg-gray-800/80 text-gray-400">
                    UNAVAILABLE
                  </span>
                )}
              </div>

              {factor.available ? (
                <>
                  <div className="flex items-baseline justify-between mt-4">
                    <div>
                      <div className="text-[10px] uppercase font-mono text-gray-400">Factor Score</div>
                      <div className={`text-3xl font-bold font-mono ${getScoreColor(rawScore)}`}>
                        {rawScore.toFixed(1)}
                      </div>
                    </div>
                    <div className="text-right">
                      <div className="text-[10px] uppercase font-mono text-gray-400">Effective Contribution</div>
                      <div className="text-xl font-bold font-mono text-purple-300">
                        +{contribution.toFixed(1)}
                      </div>
                    </div>
                  </div>

                  {/* Visual Bar */}
                  <div className="w-full bg-gray-950 h-2 rounded-full overflow-hidden mt-3 border border-gray-800">
                    <div
                      className={`h-full rounded-full transition-all duration-500 ${getBarColor(rawScore)}`}
                      style={{ width: `${Math.min(Math.max(rawScore, 4), 100)}%` }}
                    />
                  </div>
                </>
              ) : (
                <div className="my-6 p-3 rounded-lg bg-gray-950/60 border border-gray-800 text-center">
                  <span className="text-xs text-gray-500 italic">
                    Factor telemetry not available or excluded from this evaluation
                  </span>
                </div>
              )}

              <p className="text-xs text-gray-400 mt-3 leading-relaxed">
                {factor.description}
              </p>
            </div>

            <div className="mt-4 pt-3 border-t border-gray-800/70 text-[11px] font-mono text-gray-400">
              {factor.formula}
            </div>
          </div>
        );
      })}
    </div>
  );
};
