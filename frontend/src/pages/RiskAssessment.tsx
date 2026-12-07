import React from 'react';
import { useRiskAssessment } from '@/features/risk/hooks/useRiskAssessment';
import { RiskAssessmentHeader } from '@/features/risk/components/RiskAssessmentHeader';
import { RiskGaugeCard } from '@/features/risk/components/RiskGaugeCard';
import { RiskSummaryPanel } from '@/features/risk/components/RiskSummaryPanel';
import { RiskFactorCards } from '@/features/risk/components/RiskFactorCards';
import { RiskVisualizationPanel } from '@/features/risk/components/RiskVisualizationPanel';
import { RiskSkeleton } from '@/features/risk/components/RiskSkeleton';
import { RiskErrorState } from '@/features/risk/components/RiskErrorState';

export const RiskAssessmentPage: React.FC = () => {
  const { assessment, isLoading, isFetching, isError, error, refetch } = useRiskAssessment();
  const [lastUpdated, setLastUpdated] = React.useState(new Date());

  const handleRefresh = React.useCallback(() => {
    refetch();
    setLastUpdated(new Date());
  }, [refetch]);

  if (isLoading) {
    return <RiskSkeleton />;
  }

  if (isError || !assessment) {
    return (
      <RiskErrorState
        message={error?.message ?? 'Failed to load risk assessment data.'}
        onRetry={handleRefresh}
      />
    );
  }

  return (
    <div className="space-y-6">
      {/* Page Header */}
      <RiskAssessmentHeader
        coveragePercentage={assessment.coveragePercentage}
        assessmentStatus={assessment.assessmentStatus}
        isFetching={isFetching}
        onRefresh={handleRefresh}
        lastUpdated={lastUpdated}
      />

      {/* Top Row: Gauge + Summary */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        {/* Score Gauge — spans 2 cols */}
        <div className="lg:col-span-2">
          <RiskGaugeCard
            score={assessment.provisionalScore}
            category={assessment.category}
            coveragePercentage={assessment.coveragePercentage}
            assessmentStatus={assessment.assessmentStatus}
          />
        </div>

        {/* Summary metadata panel */}
        <div className="lg:col-span-1">
          <RiskSummaryPanel assessment={assessment} />
        </div>
      </div>

      {/* Factor Cards */}
      <section>
        <div className="mb-3">
          <h2 className="text-sm font-semibold text-gray-200 uppercase tracking-wider">
            Risk Factor Breakdown
          </h2>
          <p className="text-xs text-gray-400 mt-0.5">
            Four weighted factors contributing to the provisional enterprise risk score.
          </p>
        </div>
        <RiskFactorCards assessment={assessment} />
      </section>

      {/* Charts */}
      <section>
        <div className="mb-3">
          <h2 className="text-sm font-semibold text-gray-200 uppercase tracking-wider">
            Risk Visualization
          </h2>
          <p className="text-xs text-gray-400 mt-0.5">
            Factor profile and weighted score contribution analysis.
          </p>
        </div>
        <RiskVisualizationPanel assessment={assessment} />
      </section>
    </div>
  );
};

export default RiskAssessmentPage;
