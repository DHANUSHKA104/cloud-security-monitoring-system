import { apiClient } from '@/services/api/apiClient';
import { API_ENDPOINTS } from '@/constants/api.constants';
import {
  DashboardSummary,
  DashboardTrends,
  AnalystWorkload,
  Incident,
  IncidentEvent,
  Insights,
} from '@/types/models.types';

export interface UnifiedDashboardOverview {
  summary: DashboardSummary;
  trends: DashboardTrends;
  workload: AnalystWorkload[];
  atRisk: Incident[];
  insights: Insights;
  feed: IncidentEvent[];
  incidentsByStatus: Record<string, number>;
  assetsByCriticality: Record<string, number>;
  assetsByProvider: Record<string, number>;
  alertsBySeverity: Record<string, number>;
  vulnsBySeverity: Record<string, number>;
  distinctVulnerablePackages: number;
  riskSummary?: {
    threatIndex: number;
    formula: string;
    assetCount: number;
    topRiskAssets: { assetId: string; assetName: string; criticality: string; score: number }[];
  };
  riskTrend?: { time: string; score: number }[];
  hourlyEvents?: { hour: string; normal: number; anomalous: number }[];
}

export interface SystemMetricSample {
  id: string;
  hostname: string;
  cpuPercent: number;
  ramPercent: number;
  diskPercent: number;
  diskDrive?: string;
  totalRamBytes: number;
  usedRamBytes: number;
  totalDiskBytes: number;
  usedDiskBytes: number;
  status: string;
  recordedAt: string;
}

export const dashboardService = {
  getOverview: () =>
    apiClient.get<UnifiedDashboardOverview>('/api/dashboard/overview'),

  getSummary: () =>
    apiClient.get<DashboardSummary>(API_ENDPOINTS.DASHBOARD.SUMMARY),

  getTrends: () =>
    apiClient.get<DashboardTrends>(API_ENDPOINTS.DASHBOARD.TRENDS),

  getWorkload: () =>
    apiClient.get<AnalystWorkload[]>(API_ENDPOINTS.DASHBOARD.WORKLOAD),

  getAtRisk: () =>
    apiClient.get<Incident[]>(API_ENDPOINTS.DASHBOARD.AT_RISK),

  getFeed: (limit = 30) =>
    apiClient.get<IncidentEvent[]>(`${API_ENDPOINTS.DASHBOARD.FEED}?limit=${limit}`),

  getInsights: () =>
    apiClient.get<Insights>(API_ENDPOINTS.DASHBOARD.INSIGHTS),

  getSystemMetricsHistory: (limit = 20) =>
    apiClient.get<SystemMetricSample[]>(`/api/monitoring/history?limit=${limit}`),

  collectSystemMetrics: () =>
    apiClient.post<SystemMetricSample>('/api/monitoring/collect'),
};
