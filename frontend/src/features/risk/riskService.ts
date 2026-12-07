import { apiClient } from '@/services/api/apiClient';
import { API_ENDPOINTS } from '@/constants/api.constants';
import type { RiskAssessment } from '@/types/models.types';

export const riskService = {
  getAssessment: () =>
    apiClient.get<RiskAssessment>(API_ENDPOINTS.RISK.ASSESSMENT),
};
