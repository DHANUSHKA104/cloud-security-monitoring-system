import React from 'react';
import { RiskAssessment } from '@/types/models.types';
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  Cell,
  ResponsiveContainer,
  ReferenceLine,
} from 'recharts';

interface RiskContributionChartProps {
  assessment: RiskAssessment;
}

const WEIGHTS: Record<string, number> = {
  Vulnerabilities: 0.35,
  'Incidents': 0.30,
  'Asset Criticality': 0.20,
  'Compliance Gaps': 0.15,
};

export const RiskContributionChart: React.FC<RiskContributionChartProps> = ({ assessment }) => {
  const rawFactors = [
    {
      name: 'Vulnerabilities',
      score: assessment.vulnerabilityScore,
      weight: WEIGHTS['Vulnerabilities'],
    },
    {
      name: 'Incidents',
      score: assessment.incidentScore,
      weight: WEIGHTS['Incidents'],
    },
    {
      name: 'Asset Criticality',
      score: assessment.assetCriticalityScore,
      weight: WEIGHTS['Asset Criticality'],
    },
    {
      name: 'Compliance Gaps',
      score: assessment.complianceScore,
      weight: WEIGHTS['Compliance Gaps'],
    },
  ].filter((f) => f.score !== undefined && f.score !== null);

  const chartData = rawFactors.map((f) => ({
    name: f.name,
    contribution: parseFloat(((f.score ?? 0) * f.weight).toFixed(2)),
    score: parseFloat((f.score ?? 0).toFixed(1)),
  }));

  const getBarColor = (contribution: number) => {
    if (contribution >= 20) return '#ef4444'; // red
    if (contribution >= 12) return '#f97316'; // orange
    if (contribution >= 6) return '#f59e0b';  // amber
    return '#10b981';                          // emerald
  };

  if (chartData.length === 0) {
    return (
      <div className="h-full flex items-center justify-center text-xs text-gray-500">
        No factor data available for visualization
      </div>
    );
  }

  return (
    <ResponsiveContainer width="100%" height="100%">
      <BarChart
        data={chartData}
        layout="vertical"
        margin={{ top: 5, right: 30, left: 100, bottom: 5 }}
      >
        <CartesianGrid strokeDasharray="3 3" stroke="#1f2937" horizontal={false} />
        <XAxis
          type="number"
          domain={[0, 35]}
          tick={{ fill: '#9ca3af', fontSize: 11 }}
          tickLine={false}
          axisLine={{ stroke: '#374151' }}
          label={{ value: 'Contribution to Total Score', position: 'insideBottom', offset: -2, fill: '#6b7280', fontSize: 10 }}
        />
        <YAxis
          type="category"
          dataKey="name"
          tick={{ fill: '#d1d5db', fontSize: 11 }}
          tickLine={false}
          axisLine={false}
          width={96}
        />
        <Tooltip
          contentStyle={{
            backgroundColor: '#111827',
            borderColor: '#374151',
            color: '#f9fafb',
            borderRadius: '0.375rem',
            fontSize: '12px',
          }}
          formatter={(value: number, _name: string, item: { payload?: { score?: number } }) => [
            `+${value.toFixed(2)} pts (factor score: ${item?.payload?.score?.toFixed(1) ?? '—'})`,
            'Contribution',
          ]}
        />
        <ReferenceLine x={0} stroke="#374151" />
        <Bar dataKey="contribution" radius={[0, 4, 4, 0]} maxBarSize={28}>
          {chartData.map((entry) => (
            <Cell key={entry.name} fill={getBarColor(entry.contribution)} />
          ))}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  );
};
