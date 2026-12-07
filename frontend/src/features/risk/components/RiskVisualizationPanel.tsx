import React from 'react';
import { Card, CardHeader, CardBody } from '@/components/ui/Card';
import { RiskAssessment } from '@/types/models.types';
import { RiskRadarChart } from './RiskRadarChart';
import { RiskContributionChart } from './RiskContributionChart';

interface RiskVisualizationPanelProps {
  assessment: RiskAssessment;
}

export const RiskVisualizationPanel: React.FC<RiskVisualizationPanelProps> = ({ assessment }) => {
  const isComplete = assessment.assessmentStatus === 'COMPLETE';

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
      {/* Radar Chart */}
      <Card>
        <CardHeader
          title="Factor Profile — Radar View"
          subtitle="Risk factor scores normalized to 100 per dimension"
          actions={
            !isComplete && (
              <span className="text-[10px] px-2 py-0.5 rounded font-mono border border-amber-500/40 bg-amber-950/40 text-amber-300">
                PARTIAL
              </span>
            )
          }
        />
        <CardBody>
          <div className="h-72 w-full">
            <RiskRadarChart assessment={assessment} />
          </div>
        </CardBody>
      </Card>

      {/* Bar / Contribution Chart */}
      <Card>
        <CardHeader
          title="Score Contribution Breakdown"
          subtitle="Weighted contribution of each factor to the provisional total score"
          actions={
            !isComplete && (
              <span className="text-[10px] px-2 py-0.5 rounded font-mono border border-amber-500/40 bg-amber-950/40 text-amber-300">
                PARTIAL
              </span>
            )
          }
        />
        <CardBody>
          <div className="h-72 w-full">
            <RiskContributionChart assessment={assessment} />
          </div>
          <p className="text-[11px] text-gray-500 mt-3 font-mono">
            Scoring formula: V×35% + I×30% + A×20% + C×15% = {assessment.provisionalScore.toFixed(1)} pts
          </p>
        </CardBody>
      </Card>
    </div>
  );
};
