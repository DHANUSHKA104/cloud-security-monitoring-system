import { apiClient } from '@/services/api/apiClient';
import { API_ENDPOINTS } from '@/constants/api.constants';
import type {
  ComplianceGap,
  CreateComplianceGapRequest,
  UpdateComplianceGapRequest,
  ComplianceSeverity,
  ComplianceStatus,
} from '@/types/models.types';
import type { PageResponse } from '@/types/api.types';

export interface ComplianceFilters {
  assetId?: string;
  framework?: string;
  severity?: ComplianceSeverity;
  status?: ComplianceStatus;
  search?: string;
  page?: number;
  size?: number;
  sortBy?: string;
  sortDir?: 'asc' | 'desc';
}

function buildParams(filters: ComplianceFilters): Record<string, string> {
  const params: Record<string, string> = {};
  if (filters.assetId) params['assetId'] = filters.assetId;
  if (filters.framework) params['framework'] = filters.framework;
  if (filters.severity) params['severity'] = filters.severity;
  if (filters.status) params['status'] = filters.status;
  if (filters.search) params['search'] = filters.search;
  if (filters.page != null) params['page'] = String(filters.page);
  if (filters.size != null) params['size'] = String(filters.size);
  if (filters.sortBy) params['sortBy'] = filters.sortBy;
  if (filters.sortDir) params['sortDir'] = filters.sortDir;
  return params;
}

export const complianceGapService = {
  list: (filters: ComplianceFilters = {}) =>
    apiClient.get<PageResponse<ComplianceGap>>(API_ENDPOINTS.COMPLIANCE_GAPS.BASE, {
      params: buildParams(filters),
    }),

  getById: (id: string) =>
    apiClient.get<ComplianceGap>(API_ENDPOINTS.COMPLIANCE_GAPS.BY_ID(id)),

  create: (data: CreateComplianceGapRequest) =>
    apiClient.post<ComplianceGap, CreateComplianceGapRequest>(
      API_ENDPOINTS.COMPLIANCE_GAPS.BASE,
      data
    ),

  update: (id: string, data: UpdateComplianceGapRequest) =>
    apiClient.patch<ComplianceGap, UpdateComplianceGapRequest>(
      API_ENDPOINTS.COMPLIANCE_GAPS.BY_ID(id),
      data
    ),

  delete: (id: string) =>
    apiClient.delete<void>(API_ENDPOINTS.COMPLIANCE_GAPS.BY_ID(id)),
};
