import React from 'react';
import {
  ResponsiveContainer,
  PieChart,
  Pie,
  Cell,
  Tooltip,
  BarChart,
  Bar,
  XAxis,
  YAxis,
  CartesianGrid,
  LineChart,
  Line,
  AreaChart,
  Area,
  Legend,
} from 'recharts';
import {
  DashboardHeader,
  OverviewSection,
  AnalyticsSection,
  AlertsSection,
  useDashboardData,
} from '@/features/dashboard';
import { useTheme } from '@/contexts/ThemeContext';

const STATUS_COLORS: Record<string, string> = {
  OPEN: '#ef4444',
  ACKNOWLEDGED: '#f59e0b',
  IN_PROGRESS: '#3b82f6',
  RESOLVED: '#10b981',
  CLOSED: '#6b7280',
};

const SEVERITY_COLORS: Record<string, string> = {
  CRITICAL: '#ef4444',
  HIGH: '#f97316',
  MEDIUM: '#eab308',
  LOW: '#3b82f6',
};

const PROVIDER_COLORS: Record<string, string> = {
  AWS: '#f59e0b',
  GCP: '#3b82f6',
  AZURE: '#06b6d4',
  ON_PREMISE: '#8b5cf6',
};

const mapToChartArray = (record?: Record<string, number>) =>
  record
    ? Object.entries(record)
        .filter(([, v]) => v > 0)
        .map(([name, value]) => ({ name, value }))
    : [];

export const Dashboard: React.FC = () => {
  const { overview, summary, trends, workload, atRisk, insights, feed, isLoading, refetchAll } =
    useDashboardData();
  const { theme } = useTheme();
  const isLight = theme === 'light';

  const incidentStatusData = mapToChartArray(overview?.incidentsByStatus);
  const assetProviderData = mapToChartArray(overview?.assetsByProvider);
  const assetCritData = mapToChartArray(overview?.assetsByCriticality);
  const vulnSevData = mapToChartArray(overview?.vulnsBySeverity);
  const riskTrendData = overview?.riskTrend || [];
  const hourlyEventsData = overview?.hourlyEvents || [];
  const orgThreatIndex = overview?.riskSummary?.threatIndex ?? Math.round(summary?.threatScore ?? 0);

  const tooltipStyle = {
    backgroundColor: isLight ? '#ffffff' : '#111827',
    borderColor: isLight ? '#e2e8f0' : '#374151',
    color: isLight ? '#0f172a' : '#f9fafb',
    borderRadius: '0.375rem',
    fontSize: '12px',
  };

  return (
    <div className="space-y-6">
      <DashboardHeader
        threatLevel={summary?.threatLevel}
        onRefresh={refetchAll}
        loading={isLoading}
      />
      <OverviewSection summary={summary} />
      <AnalyticsSection trends={trends} workload={workload} insights={insights} />

      {/* SIEM Telemetry & Posture Visualizations */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
        {/* Incidents by Status Donut */}
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
          <div className="flex items-center justify-between mb-2">
            <h3 className="text-sm font-semibold text-gray-200">Incidents by Status</h3>
            <span className="text-[11px] font-mono text-gray-400">Live Kanban</span>
          </div>
          <div className="h-44 w-full">
            {incidentStatusData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">No incidents</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={incidentStatusData} dataKey="value" nameKey="name" innerRadius={40} outerRadius={62} paddingAngle={2}>
                    {incidentStatusData.map((entry) => (
                      <Cell key={entry.name} fill={STATUS_COLORS[entry.name] || '#6366f1'} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '10px' }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        {/* Assets by Criticality Tier Donut */}
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
          <div className="flex items-center justify-between mb-2">
            <h3 className="text-sm font-semibold text-gray-200">Assets by Criticality</h3>
            <span className="text-[11px] font-mono text-purple-400">Index: {orgThreatIndex}/100</span>
          </div>
          <div className="h-44 w-full">
            {assetCritData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">No active assets</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={assetCritData} dataKey="value" nameKey="name" innerRadius={40} outerRadius={62} paddingAngle={2}>
                    {assetCritData.map((entry) => (
                      <Cell key={entry.name} fill={SEVERITY_COLORS[entry.name] || '#6366f1'} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '10px' }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        {/* Assets by Cloud Provider Donut */}
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
          <div className="flex items-center justify-between mb-2">
            <h3 className="text-sm font-semibold text-gray-200">Assets by Provider</h3>
            <span className="text-[11px] font-mono text-gray-400">Multi-Cloud</span>
          </div>
          <div className="h-44 w-full">
            {assetProviderData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">No provider data</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={assetProviderData} dataKey="value" nameKey="name" innerRadius={40} outerRadius={62} paddingAngle={2}>
                    {assetProviderData.map((entry) => (
                      <Cell key={entry.name} fill={PROVIDER_COLORS[entry.name] || '#6366f1'} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '10px' }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        {/* CVEs by Severity Donut */}
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
          <div className="flex items-center justify-between mb-2">
            <h3 className="text-sm font-semibold text-gray-200">CVEs by Severity</h3>
            <span className="text-[11px] font-mono text-gray-400">
              {overview?.distinctVulnerablePackages ?? 0} distinct pkgs
            </span>
          </div>
          <div className="h-44 w-full">
            {vulnSevData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">0 active findings</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={vulnSevData} dataKey="value" nameKey="name" innerRadius={40} outerRadius={62} paddingAngle={2}>
                    {vulnSevData.map((entry) => (
                      <Cell key={entry.name} fill={SEVERITY_COLORS[entry.name] || '#6366f1'} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '10px' }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>

      {/* Risk Velocity Trend & 24h Event Telemetry (Normal vs Anomalous) */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h3 className="text-sm font-semibold text-gray-200">24h SIEM Telemetry (Normal vs Anomalous)</h3>
              <p className="text-[11px] text-gray-400">Bucketed by UTC event_timestamp (failed auth, sudo, blocked IPs = anomalous)</p>
            </div>
          </div>
          <div className="h-52 w-full">
            {hourlyEventsData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">No telemetry recorded in past 24h</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={hourlyEventsData} margin={{ top: 5, right: 10, left: -20, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={isLight ? '#e2e8f0' : '#1f2937'} vertical={false} />
                  <XAxis dataKey="hour" stroke="#6b7280" fontSize={10} />
                  <YAxis stroke="#6b7280" fontSize={10} allowDecimals={false} />
                  <Tooltip contentStyle={tooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '11px' }} />
                  <Area type="monotone" dataKey="normal" name="Normal Events" stackId="1" stroke="#10b981" fill="#10b981" fillOpacity={0.25} />
                  <Area type="monotone" dataKey="anomalous" name="Anomalous / Blocked" stackId="1" stroke="#ef4444" fill="#ef4444" fillOpacity={0.35} />
                </AreaChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm">
          <div className="flex items-center justify-between mb-3">
            <div>
              <h3 className="text-sm font-semibold text-gray-200">Organization Threat Risk Trend</h3>
              <p className="text-[11px] text-gray-400">Tier-weighted asset exposure index snapshots (0–100)</p>
            </div>
            <span className="px-2 py-0.5 rounded text-xs font-mono font-bold bg-purple-950/60 text-purple-300 border border-purple-800/40">
              Current: {orgThreatIndex}/100
            </span>
          </div>
          <div className="h-52 w-full">
            {riskTrendData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-gray-500">
                First risk snapshot collects automatically every 5 minutes
              </div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <LineChart data={riskTrendData} margin={{ top: 5, right: 10, left: -20, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={isLight ? '#e2e8f0' : '#1f2937'} vertical={false} />
                  <XAxis dataKey="time" stroke="#6b7280" fontSize={10} />
                  <YAxis domain={[0, 100]} stroke="#6b7280" fontSize={10} />
                  <Tooltip contentStyle={tooltipStyle} />
                  <Line type="monotone" dataKey="score" name="Risk Score" stroke="#8b5cf6" strokeWidth={2.5} dot={{ r: 3 }} />
                </LineChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>

      <AlertsSection atRisk={atRisk} feed={feed} />
    </div>
  );
};
export default Dashboard;
