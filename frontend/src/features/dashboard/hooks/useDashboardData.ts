import { useState, useCallback } from 'react';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { dashboardService } from '../services/dashboardService';
import { POLL_INTERVAL_MS } from '@/constants/app.constants';

export const useDashboardData = () => {
  const queryClient = useQueryClient();
  const [isRefreshing, setIsRefreshing] = useState(false);

  // Single aggregate endpoint, deduplicates in-flight calls and pauses when tab is hidden
  const overviewQuery = useQuery({
    queryKey: ['dashboard', 'overview'],
    queryFn: dashboardService.getOverview,
    refetchInterval: POLL_INTERVAL_MS,
    refetchIntervalInBackground: false,
  });

  const monitoringQuery = useQuery({
    queryKey: ['monitoring', 'history'],
    queryFn: () => dashboardService.getSystemMetricsHistory(20),
    refetchInterval: POLL_INTERVAL_MS,
    refetchIntervalInBackground: false,
  });

  const collectMutation = useMutation({
    mutationFn: dashboardService.collectSystemMetrics,
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['monitoring', 'history'] });
    },
  });

  const refetchAll = useCallback(async () => {
    setIsRefreshing(true);
    try {
      await Promise.all([overviewQuery.refetch(), monitoringQuery.refetch()]);
    } finally {
      setIsRefreshing(false);
    }
  }, [overviewQuery, monitoringQuery]);

  const data = overviewQuery.data;

  return {
    overview: data,
    summary: data?.summary,
    trends: data?.trends,
    workload: data?.workload,
    atRisk: data?.atRisk,
    insights: data?.insights,
    feed: data?.feed,
    systemMetrics: monitoringQuery.data || [],
    collectSystemMetrics: () => collectMutation.mutate(),
    isCollectingMetrics: collectMutation.isPending,
    isLoading: overviewQuery.isLoading || isRefreshing,
    lastUpdated: overviewQuery.dataUpdatedAt ? new Date(overviewQuery.dataUpdatedAt) : undefined,
    refetchAll,
  };
};
