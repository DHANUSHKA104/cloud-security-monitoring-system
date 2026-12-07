import React from 'react';
import { RiskAssessment } from '@/types/models.types';
import {
  RadarChart,
  Radar,
  PolarGrid,
  PolarAngleAxis,
  PolarRadiusAxis,
  ResponsiveContainer,
  Tooltip,
} from 'recharts';

interface RiskRadarChartProps {
  assessment: RiskAssessment;
}

export const RiskRadarChart: React.FC<RiskRadarChartProps> = ({ assessment }) => {
  // Build factor array only from fields that the backend actually returned
  const factors = [
    {
      factor: 'Vulnerabilities',
      score: assessment.vulnerabilityScore,
      fullMark: 100,
    },
    {
      factor: 'Incidents',
      score: assessment.incidentScore,
      fullMark: 100,
    },
    {
      factor: 'Asset Criticality',
      score: assessment.assetCriticalityScore,
      fullMark: 100,
    },
    {
      factor: 'Compliance Gaps',
      score: assessment.complianceScore,
      fullMark: 100,
    },
  ].filter((f) => f.score !== undefined && f.score !== null);

  if (factors.length === 0) {
    return (
      <div className="h-full flex items-center justify-center text-xs text-gray-500">
        No factor telemetry available for visualization
      </div>
    );
  }

  return (
    <ResponsiveContainer width="100%" height="100%">
      <RadarChart data={factors} margin={{ top: 10, right: 30, bottom: 10, left: 30 }}>
        <defs>
          <linearGradient id="radarFill" x1="0" y1="0" x2="0" y2="1">
            <stop offset="0%" stopColor="#8b5cf6" stopOpacity={0.4} />
            <stop offset="100%" stopColor="#6366f1" stopOpacity={0.1} />
          </linearGradient>
        </defs>
        <PolarGrid stroke="#374151" strokeOpacity={0.6} />
        <PolarAngleAxis
          dataKey="factor"
          tick={{ fill: '#9ca3af', fontSize: 11, fontFamily: 'ui-monospace, monospace' }}
        />
        <PolarRadiusAxis
          angle={90}
          domain={[0, 100]}
          tick={{ fill: '#6b7280', fontSize: 10 }}
          tickCount={4}
          stroke="#374151"
        />
        <Radar
          name="Risk Score"
          dataKey="score"
          stroke="#8b5cf6"
          strokeWidth={2}
          fill="url(#radarFill)"
          dot={{ r: 3, fill: '#a78bfa', strokeWidth: 0 }}
        />
        <Tooltip
          contentStyle={{
            backgroundColor: '#111827',
            borderColor: '#374151',
            color: '#f9fafb',
            borderRadius: '0.375rem',
            fontSize: '12px',
          }}
          formatter={(value: number) => [value.toFixed(1), 'Factor Score']}
        />
      </RadarChart>
    </ResponsiveContainer>
  );
};
