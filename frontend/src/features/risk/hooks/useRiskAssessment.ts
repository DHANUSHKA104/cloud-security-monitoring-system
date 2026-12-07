import { useQuery } from '@tanstack/react-query';
import { riskService } from '../riskService';
import { POLL_INTERVAL_MS } from '@/constants/app.constants';

export const useRiskAssessment = () => {
  const query = useQuery({
    queryKey: ['risk', 'assessment'],
    queryFn: riskService.getAssessment,
    refetchInterval: POLL_INTERVAL_MS * 6, // poll every 30s
    retry: 2,
  });

  return {
    assessment: query.data,
    isLoading: query.isLoading,
    isFetching: query.isFetching,
    isError: query.isError,
    error: query.error as Error | null,
    refetch: query.refetch,
  };
};
