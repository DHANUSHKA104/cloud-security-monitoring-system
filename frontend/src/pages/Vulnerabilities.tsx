import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '@/services/api/apiClient';
import { useAuth } from '@/contexts/AuthContext';
import { useTheme } from '@/contexts/ThemeContext';
import { ShieldCheck, Play, CheckCircle2 } from 'lucide-react';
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
  Legend,
} from 'recharts';

interface VulnerabilityFinding {
  id: string;
  assetId: string;
  assetName: string;
  assetCode: string;
  cveId: string;
  cveDescription: string;
  cveProduct: string;
  installedVersion: string;
  fixedVersion: string | null;
  cvssScore: number;
  severity: string;
  status: string;
  detectedAt: string;
  lastSeenAt: string;
  patchedAt: string | null;
}

interface TopAsset {
  assetName: string;
  assetCode: string;
  findingCount: number;
  maxCvss: number;
}

interface PackageCoverageItem {
  assetId: string;
  assetName: string;
  assetCode: string;
  packageCount: number;
}

interface ScanRunResult {
  scannedAssets: number;
  assetsWithPackages: number;
  packagesEvaluated: number;
  cveCatalogCount: number;
  newFindingsInRun: number;
  patchedInRun: number;
  totalActiveFindings: number;
  totalPatchedFindings: number;
  scannedAt: string;
}

interface SummaryData {
  activeVulnerabilities: number;
  distinctVulnerablePackages?: number;
  critical: number;
  high: number;
  medium: number;
  low: number;
  patched: number;
  topAssets?: TopAsset[];
  totalAssets?: number;
  assetsWithPackages?: number;
  packagesEvaluated?: number;
  cveCatalogCount?: number;
  packageCoverage?: PackageCoverageItem[];
}

const SEV_COLORS: Record<string, string> = {
  Critical: '#ef4444',
  High: '#f97316',
  Medium: '#eab308',
  Low: '#3b82f6',
};

export const Vulnerabilities: React.FC = () => {
  const { user } = useAuth();
  const { theme } = useTheme();
  const isLight = theme === 'light';
  const canScan = user?.role === 'ADMIN' || user?.role === 'ANALYST';

  const chartTooltipStyle = {
    backgroundColor: isLight ? '#ffffff' : '#15122b',
    borderColor: isLight ? '#cbd5e1' : '#4c1d95',
    color: isLight ? '#0f172a' : '#e2e8f0',
    borderRadius: '0.5rem',
    fontSize: '12px',
  };

  const [findings, setFindings] = useState<VulnerabilityFinding[]>([]);
  const [summary, setSummary] = useState<SummaryData>({
    activeVulnerabilities: 0,
    distinctVulnerablePackages: 0,
    critical: 0,
    high: 0,
    medium: 0,
    low: 0,
    patched: 0,
    topAssets: [],
  });
  const [loading, setLoading] = useState<boolean>(true);
  const [scanning, setScanning] = useState<boolean>(false);
  const [scanMessage, setScanMessage] = useState<string | null>(null);
  const [lastScanResult, setLastScanResult] = useState<ScanRunResult | null>(null);

  const fetchFindings = useCallback(async () => {
    try {
      const data = await apiClient.get<{ content: VulnerabilityFinding[] }>('/api/vulnerabilities?size=100');
      setFindings(data.content || []);
      const sum = await apiClient.get<SummaryData>('/api/vulnerabilities/summary');
      setSummary(sum);
    } catch (e) {
      console.error('Failed to load vulnerability findings:', e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchFindings();
  }, [fetchFindings]);

  const handleRunScan = async () => {
    setScanning(true);
    setScanMessage(null);
    try {
      const res = await apiClient.post<ScanRunResult>('/api/vulnerabilities/scan');
      setLastScanResult(res);
      setScanMessage(
        `Scan complete (${new Date(res.scannedAt).toLocaleTimeString()}): Checked ${res.scannedAssets} assets (${res.assetsWithPackages} with package telemetry, ${res.packagesEvaluated} packages vs ${res.cveCatalogCount} CVEs) — ${res.totalActiveFindings} active, ${res.newFindingsInRun} newly detected, ${res.patchedInRun} patched in this run.`
      );
      fetchFindings();
    } catch {
      setScanMessage('Failed to trigger scan (Admin or Analyst role required).');
    } finally {
      setScanning(false);
    }
  };

  const getCvssBadge = (score: number) => {
    if (score >= 9.0) return 'bg-red-950/80 text-red-400 border-red-700/60';
    if (score >= 7.0) return 'bg-amber-950/80 text-amber-400 border-amber-700/60';
    if (score >= 4.0) return 'bg-yellow-950/80 text-yellow-400 border-yellow-700/60';
    return 'bg-blue-950/80 text-blue-400 border-blue-700/60';
  };

  const donutData = [
    { name: 'Critical', value: summary.critical },
    { name: 'High', value: summary.high },
    { name: 'Medium', value: summary.medium },
    { name: 'Low', value: summary.low },
  ].filter((d) => d.value > 0);

  const topAssetsData = (summary.topAssets || []).map((a) => ({
    name: a.assetName,
    findings: a.findingCount,
  }));

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-purple-900/20 pb-5">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-white tracking-tight">NVD Vulnerability Scanner</h1>
            <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-violet-950/80 text-violet-300 border border-violet-800/40">
              Debian Policy 5.6.12
            </span>
          </div>
          <p className="text-sm text-slate-400 mt-1">
            Upstream CVE range matching (epoch/revision stripped) paired with distro fixed-version backport checks.
          </p>
        </div>

        {canScan && (
          <div className="flex items-center gap-3">
            <button
              onClick={handleRunScan}
              disabled={scanning}
              className="flex items-center gap-2 px-4 py-2 rounded-lg bg-gradient-to-r from-violet-600 to-indigo-600 hover:from-violet-500 hover:to-indigo-500 text-white text-sm font-semibold shadow-lg shadow-violet-900/30 transition-all disabled:opacity-50"
            >
              <Play className={`w-4 h-4 ${scanning ? 'animate-spin' : ''}`} />
              {scanning ? 'Scanning Fleet...' : 'Run On-Demand Scan'}
            </button>
          </div>
        )}
      </div>

      {scanMessage && (
        <div className="p-3.5 rounded-xl bg-violet-950/60 border border-violet-800/50 text-violet-200 text-sm flex items-center justify-between gap-3 animate-fadeIn">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
            <span>{scanMessage}</span>
          </div>
          {lastScanResult && (
            <span className="text-[11px] font-mono text-emerald-300 shrink-0">
              Active: {lastScanResult.totalActiveFindings} | Patched: {lastScanResult.totalPatchedFindings}
            </span>
          )}
        </div>
      )}

      {/* Package Telemetry Coverage Strip */}
      <div className="p-3.5 rounded-xl bg-[#0e0c1f] border border-purple-900/25 flex flex-wrap items-center justify-between gap-3 text-xs">
        <div className="flex flex-wrap items-center gap-2 text-slate-300">
          <span className="font-semibold text-purple-300 uppercase tracking-wider text-[11px]">
            Package Telemetry Coverage:
          </span>
          <span className="font-mono text-white">
            {summary.assetsWithPackages ?? 0} / {summary.totalAssets ?? 0} assets reporting
          </span>
          <span className="text-slate-500">·</span>
          <span className="font-mono text-slate-300">
            {summary.packagesEvaluated ?? 0} packages synced
          </span>
          <span className="text-slate-500">·</span>
          <span className="font-mono text-slate-300">
            {summary.cveCatalogCount ?? 0} NVD CVE rules
          </span>
        </div>
        {summary.packageCoverage && summary.packageCoverage.length > 0 && (
          <div className="flex flex-wrap items-center gap-1.5">
            {summary.packageCoverage.map((cov) => (
              <span
                key={cov.assetId}
                className="px-2 py-0.5 rounded bg-[#15122b] border border-purple-800/40 font-mono text-[11px] text-slate-200"
                title={cov.assetCode}
              >
                {cov.assetName}: {cov.packageCount} pkgs
              </span>
            ))}
          </div>
        )}
      </div>

      {/* Summary Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/30">
          <div className="text-xs font-medium text-slate-400 uppercase tracking-wider">Potentially Vulnerable</div>
          <div className="text-2xl font-bold text-white mt-1">{summary.activeVulnerabilities}</div>
          <div className="text-[11px] text-slate-500 mt-0.5">{summary.distinctVulnerablePackages || 0} distinct asset packages</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-red-900/40">
          <div className="text-xs font-medium text-red-400 uppercase tracking-wider">Critical</div>
          <div className="text-2xl font-bold text-red-400 mt-1">{summary.critical}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-amber-900/40">
          <div className="text-xs font-medium text-amber-400 uppercase tracking-wider">High</div>
          <div className="text-2xl font-bold text-amber-400 mt-1">{summary.high}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-yellow-900/40">
          <div className="text-xs font-medium text-yellow-400 uppercase tracking-wider">Medium</div>
          <div className="text-2xl font-bold text-yellow-400 mt-1">{summary.medium}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-emerald-900/40">
          <div className="text-xs font-medium text-emerald-400 uppercase tracking-wider">Patched / Resolved</div>
          <div className="text-2xl font-bold text-emerald-400 mt-1">{summary.patched}</div>
        </div>
      </div>

      {/* Charts Row: Severity Donut & Top-5 Vulnerable Assets Bar */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="p-5 rounded-xl bg-[#0e0c1f] border border-purple-900/20 shadow-xl">
          <h3 className="text-sm font-semibold text-white mb-1">Findings by Severity</h3>
          <p className="text-xs text-slate-400 mb-3">Active POTENTIALLY_VULNERABLE CVE distribution</p>
          <div className="h-52 w-full">
            {donutData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-slate-500">No active findings to chart</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <PieChart>
                  <Pie data={donutData} dataKey="value" nameKey="name" innerRadius={48} outerRadius={75} paddingAngle={3}>
                    {donutData.map((d) => (
                      <Cell key={d.name} fill={SEV_COLORS[d.name] || '#6366f1'} />
                    ))}
                  </Pie>
                  <Tooltip contentStyle={chartTooltipStyle} />
                  <Legend wrapperStyle={{ fontSize: '11px' }} />
                </PieChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>

        <div className="p-5 rounded-xl bg-[#0e0c1f] border border-purple-900/20 shadow-xl">
          <h3 className="text-sm font-semibold text-white mb-1">Top 5 Vulnerable Assets</h3>
          <p className="text-xs text-slate-400 mb-3">Endpoints ranked by active unpatched CVE count</p>
          <div className="h-52 w-full">
            {topAssetsData.length === 0 ? (
              <div className="h-full flex items-center justify-center text-xs text-slate-500">No vulnerable assets recorded</div>
            ) : (
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={topAssetsData} margin={{ top: 5, right: 10, left: -20, bottom: 0 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke={isLight ? '#e2e8f0' : '#2e1065'} vertical={false} />
                  <XAxis dataKey="name" stroke={isLight ? '#475569' : '#94a3b8'} fontSize={11} />
                  <YAxis stroke={isLight ? '#475569' : '#94a3b8'} fontSize={11} allowDecimals={false} />
                  <Tooltip contentStyle={chartTooltipStyle} />
                  <Bar dataKey="findings" name="Active CVEs" fill="#8b5cf6" radius={[4, 4, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            )}
          </div>
        </div>
      </div>

      {/* Findings Table */}
      <div className="rounded-xl bg-[#0e0c1f] border border-purple-900/20 overflow-hidden shadow-xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#15122b] text-slate-400 text-xs uppercase tracking-wider border-b border-purple-900/30">
              <tr>
                <th className="py-3 px-4">CVE ID & Vulnerability</th>
                <th className="py-3 px-4">CVSS Score</th>
                <th className="py-3 px-4">Asset / Endpoint</th>
                <th className="py-3 px-4">Package</th>
                <th className="py-3 px-4">Installed Version</th>
                <th className="py-3 px-4">Fixed Version</th>
                <th className="py-3 px-4 text-right">Status</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-purple-900/10">
              {findings.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-slate-500">
                    <ShieldCheck className="w-8 h-8 mx-auto mb-2 opacity-40 text-emerald-400" />
                    {loading ? 'Loading findings...' : 'No vulnerability findings detected. Packages scan automatically on sync.'}
                  </td>
                </tr>
              ) : (
                findings.map((f) => (
                  <tr key={f.id} className="hover:bg-purple-950/20 transition-colors">
                    <td className="py-3.5 px-4">
                      <div className="font-mono text-sm font-bold text-purple-300">{f.cveId}</div>
                      <div className="text-xs text-slate-400 line-clamp-1 max-w-sm mt-0.5">{f.cveDescription}</div>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className={`px-2.5 py-1 rounded text-xs font-bold border ${getCvssBadge(f.cvssScore)}`}>
                        {f.cvssScore} {f.severity}
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      <div className="text-sm font-semibold text-slate-200">{f.assetName}</div>
                      <div className="text-xs font-mono text-slate-500">{f.assetCode}</div>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="font-mono text-xs text-slate-300">{f.cveProduct}</span>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="font-mono text-xs text-rose-300 bg-rose-950/40 px-2 py-0.5 rounded border border-rose-900/30">
                        {f.installedVersion}
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="font-mono text-xs text-emerald-300 bg-emerald-950/40 px-2 py-0.5 rounded border border-emerald-900/30">
                        {f.fixedVersion || 'Unspecified'}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 text-right">
                      <span
                        className={`px-2.5 py-1 rounded text-xs font-bold ${
                          f.status === 'PATCHED'
                            ? 'bg-emerald-950 text-emerald-300 border border-emerald-800'
                            : 'bg-amber-950 text-amber-300 border border-amber-800'
                        }`}
                      >
                        {f.status}
                      </span>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
};
