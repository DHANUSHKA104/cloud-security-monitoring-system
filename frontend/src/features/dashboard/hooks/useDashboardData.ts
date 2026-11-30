import { useQuery } from '@tanstack/react-query';
import { dashboardService } from '../services/dashboardService';
import { POLL_INTERVAL_MS } from '@/constants/app.constants';

export const useDashboardData = () => {
  // Single aggregate endpoint, deduplicates in-flight calls and pauses when tab is hidden
  const overviewQuery = useQuery({
    queryKey: ['dashboard', 'overview'],
    queryFn: dashboardService.getOverview,
    refetchInterval: POLL_INTERVAL_MS,
    refetchIntervalInBackground: false,
  });

  const data = overviewQuery.data;

  return {
    overview: data,
    summary: data?.summary,
    trends: data?.trends,
    workload: data?.workload,
    atRisk: data?.atRisk,
    insights: data?.insights,
    feed: data?.feed,
    isLoading: overviewQuery.isLoading,
    refetchAll: () => {
      if (!overviewQuery.isFetching) {
        overviewQuery.refetch();
      }
    },
  };
};
