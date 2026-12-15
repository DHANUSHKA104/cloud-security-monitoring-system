import React, { useEffect, useState, useCallback } from 'react';
import { apiClient } from '@/services/api/apiClient';
import { useAuth } from '@/contexts/AuthContext';
import { ThreatLevel } from '@/types/common.types';
import { ShieldAlert, Cpu, Users, RefreshCw, Info } from 'lucide-react';

interface TopRiskAsset {
  assetId: string;
  assetName: string;
  criticality: string;
  score: number;
}

interface TopRiskUser {
  userId: string;
  fullName: string;
  email?: string;
  role: string;
  score: number;
  failedLogins24h?: number;
  mfaEnabled?: boolean;
}

interface RiskSummary {
  threatIndex: number;
  threatLevel: ThreatLevel;
  thresholds?: Record<string, [number, number]>;
  formula: string;
  assetCount: number;
  topRiskAssets: TopRiskAsset[];
  topRiskUsers?: TopRiskUser[];
}

interface AssetRiskBreakdown {
  assetId: string;
  assetName: string;
  totalScore: number;
  criticalityScore: number;
  maxCvssScore: number;
  cveScore: number;
  activeAlerts: number;
  alertScore: number;
  eventsLastHour: number;
  baselineMean: number;
  zScore: number;
  anomalyScore: number;
  weights: Record<string, number>;
}

interface UserRiskBreakdown {
  userId: string;
  email: string;
  fullName: string;
  totalScore: number;
  privilegeScore: number;
  failedLogins24h: number;
  failScore: number;
  activeAlerts: number;
  alertScore: number;
  mfaMissingScore: number;
  weights: Record<string, number>;
}

interface RiskWeight {
  configKey: string;
  weightValue: number;
  description?: string;
}

export const RiskScoring: React.FC = () => {
  const { user } = useAuth();
  const canInspectUsers = user?.role === 'ADMIN' || user?.role === 'ANALYST';

  const [summary, setSummary] = useState<RiskSummary | null>(null);
  const [weights, setWeights] = useState<RiskWeight[]>([]);
  const [selectedAsset, setSelectedAsset] = useState<AssetRiskBreakdown | null>(null);
  const [selectedUser, setSelectedUser] = useState<UserRiskBreakdown | null>(null);
  const [loading, setLoading] = useState(true);

  const loadAssetBreakdown = useCallback(async (assetId: string) => {
    try {
      const data = await apiClient.get<AssetRiskBreakdown>(`/api/risk/assets/${assetId}`);
      setSelectedAsset(data);
    } catch {
      setSelectedAsset(null);
    }
  }, []);

  const loadUserBreakdown = useCallback(async (userId: string) => {
    if (!canInspectUsers) return;
    try {
      const data = await apiClient.get<UserRiskBreakdown>(`/api/risk/users/${userId}`);
      setSelectedUser(data);
    } catch {
      setSelectedUser(null);
    }
  }, [canInspectUsers]);

  const fetchRiskData = useCallback(async () => {
    setLoading(true);
    try {
      const [sumData, weightsData] = await Promise.all([
        apiClient.get<RiskSummary>('/api/risk/summary'),
        apiClient.get<RiskWeight[]>('/api/risk/weights'),
      ]);
      setSummary(sumData);
      setWeights(Array.isArray(weightsData) ? weightsData : []);

      if (sumData.topRiskAssets?.length > 0) {
        await loadAssetBreakdown(sumData.topRiskAssets[0].assetId);
      } else {
        setSelectedAsset(null);
      }

      if (canInspectUsers && sumData.topRiskUsers && sumData.topRiskUsers.length > 0) {
        await loadUserBreakdown(sumData.topRiskUsers[0].userId);
      } else {
        setSelectedUser(null);
      }
    } finally {
      setLoading(false);
    }
  }, [canInspectUsers, loadAssetBreakdown, loadUserBreakdown]);

  useEffect(() => {
    fetchRiskData();
  }, [fetchRiskData]);

  const levelTone: Record<ThreatLevel, string> = {
    LOW: 'bg-emerald-950/60 text-emerald-300 border-emerald-700/60',
    ELEVATED: 'bg-amber-950/60 text-amber-300 border-amber-700/60',
    HIGH: 'bg-orange-950/60 text-orange-300 border-orange-700/60',
    CRITICAL: 'bg-red-950/60 text-red-300 border-red-700/60',
  };

  const level = summary?.threatLevel || 'LOW';

  return (
    <div className="space-y-6 animate-fadeIn">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white flex items-center gap-2.5">
            <ShieldAlert className="w-6 h-6 text-purple-400" />
            Risk Scoring
          </h1>
          <p className="text-sm text-slate-400 mt-1">
            Read-only asset and identity exposure index computed from live posture, CVEs, alerts, and static reference baseline anomalies.
          </p>
        </div>

        <button
          type="button"
          onClick={fetchRiskData}
          disabled={loading}
          className="inline-flex items-center gap-2 px-3 py-1.5 rounded-lg bg-[#15122b] hover:bg-[#1f1a3d] text-xs font-medium text-purple-200 border border-purple-800/40 transition-colors"
        >
          <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
          Refresh Scores
        </button>
      </div>

      {/* Org Threat Index Summary Banner */}
      <div className="p-5 rounded-xl bg-[#0e0c1f] border border-purple-900/30 grid grid-cols-1 lg:grid-cols-3 gap-4 items-center">
        <div>
          <div className="text-xs uppercase font-mono text-slate-400">Organization Threat Index</div>
          <div className="flex items-baseline gap-3 mt-1">
            <span className="text-4xl font-bold font-mono text-white">
              {summary?.threatIndex ?? 0}
            </span>
            <span className="text-xs text-slate-400">/ 100</span>
            <span className={`px-2.5 py-0.5 rounded text-xs font-mono font-bold border ${levelTone[level]}`}>
              {level}
            </span>
          </div>
        </div>

        <div className="lg:col-span-2 space-y-1.5 text-xs text-slate-300">
          <div className="font-mono text-purple-300">{summary?.formula || 'Tier-weighted average of active assets'}</div>
          <div className="flex flex-wrap gap-3 text-[11px] text-slate-400">
            <span>Scale: 0–24 LOW · 25–49 ELEVATED · 50–74 HIGH · 75–100 CRITICAL</span>
            <span>Active Assets Evaluated: {summary?.assetCount ?? 0}</span>
          </div>
          <div className="flex items-center gap-1.5 text-[11px] text-amber-300/90">
            <Info className="w-3.5 h-3.5 shrink-0" />
            <span>Anomaly term uses the seeded 168-hour static reference baseline (`baseline_event_stats`).</span>
          </div>
        </div>
      </div>

      {/* Top Assets + Breakdown */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/20 space-y-3">
          <div className="flex items-center gap-2">
            <Cpu className="w-4 h-4 text-cyan-400" />
            <h2 className="text-sm font-semibold text-white">Top Assets by Risk Score</h2>
          </div>

          {!summary || summary.topRiskAssets.length === 0 ? (
            <div className="py-8 text-center text-xs text-slate-500">
              No active assets registered to score.
            </div>
          ) : (
            <div className="space-y-2">
              {summary.topRiskAssets.map((a) => (
                <button
                  key={a.assetId}
                  type="button"
                  onClick={() => loadAssetBreakdown(a.assetId)}
                  className={`w-full text-left p-3 rounded-lg border transition-colors flex items-center justify-between ${
                    selectedAsset?.assetId === a.assetId
                      ? 'bg-purple-950/40 border-purple-500/60'
                      : 'bg-[#15122b] border-purple-900/30 hover:border-purple-700/50'
                  }`}
                >
                  <div>
                    <div className="text-sm font-medium text-slate-100">{a.assetName}</div>
                    <div className="text-[11px] font-mono text-slate-400">Tier: {a.criticality}</div>
                  </div>
                  <div className="text-right">
                    <span className="text-lg font-bold font-mono text-purple-300">{a.score}</span>
                    <span className="text-[10px] text-slate-500 block">/ 100</span>
                  </div>
                </button>
              ))}
            </div>
          )}

          {selectedAsset && (
            <div className="p-3.5 rounded-lg bg-black/30 border border-purple-900/30 space-y-2 text-xs">
              <div className="font-semibold text-purple-200">
                Factor Breakdown: {selectedAsset.assetName}
              </div>
              <div className="grid grid-cols-2 gap-2 text-[11px] font-mono">
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Criticality ({Math.round((selectedAsset.weights?.criticality ?? 0.3) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">{selectedAsset.criticalityScore.toFixed(1)}</span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Unpatched CVEs ({Math.round((selectedAsset.weights?.cve ?? 0.3) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">
                    {selectedAsset.cveScore.toFixed(1)} (Max CVSS {selectedAsset.maxCvssScore.toFixed(1)})
                  </span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Active Alerts ({Math.round((selectedAsset.weights?.alerts ?? 0.25) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">
                    {selectedAsset.alertScore.toFixed(1)} ({selectedAsset.activeAlerts} active)
                  </span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Baseline Anomaly ({Math.round((selectedAsset.weights?.anomaly ?? 0.15) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">
                    {selectedAsset.anomalyScore.toFixed(1)} (z={selectedAsset.zScore.toFixed(2)}, 1h={selectedAsset.eventsLastHour})
                  </span>
                </div>
              </div>
            </div>
          )}
        </div>

        {/* Top Users + Breakdown */}
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/20 space-y-3">
          <div className="flex items-center gap-2">
            <Users className="w-4 h-4 text-violet-400" />
            <h2 className="text-sm font-semibold text-white">Top Users by Risk Score</h2>
          </div>

          {!summary?.topRiskUsers || summary.topRiskUsers.length === 0 ? (
            <div className="py-8 text-center text-xs text-slate-500">
              No active user accounts evaluated.
            </div>
          ) : (
            <div className="space-y-2">
              {summary.topRiskUsers.map((u) => (
                <button
                  key={u.userId}
                  type="button"
                  disabled={!canInspectUsers}
                  onClick={() => loadUserBreakdown(u.userId)}
                  className={`w-full text-left p-3 rounded-lg border transition-colors flex items-center justify-between ${
                    selectedUser?.userId === u.userId
                      ? 'bg-purple-950/40 border-purple-500/60'
                      : 'bg-[#15122b] border-purple-900/30 hover:border-purple-700/50'
                  } ${!canInspectUsers ? 'cursor-default' : ''}`}
                >
                  <div>
                    <div className="text-sm font-medium text-slate-100">{u.fullName}</div>
                    <div className="text-[11px] font-mono text-slate-400">
                      {u.email ? `${u.email} · ` : ''}Role: {u.role} · MFA: {u.mfaEnabled ? 'Enabled' : 'Disabled'}
                    </div>
                  </div>
                  <div className="text-right">
                    <span className="text-lg font-bold font-mono text-violet-300">{u.score}</span>
                    <span className="text-[10px] text-slate-500 block">/ 100</span>
                  </div>
                </button>
              ))}
            </div>
          )}

          {canInspectUsers && selectedUser && (
            <div className="p-3.5 rounded-lg bg-black/30 border border-purple-900/30 space-y-2 text-xs">
              <div className="font-semibold text-violet-200">
                User Factor Breakdown: {selectedUser.fullName}{selectedUser.email ? ` (${selectedUser.email})` : ''}
              </div>
              <div className="grid grid-cols-2 gap-2 text-[11px] font-mono">
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Privilege ({Math.round((selectedUser.weights?.privilege ?? 0.35) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">{selectedUser.privilegeScore.toFixed(1)}</span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">Failed Logins 24h ({Math.round((selectedUser.weights?.failedLogins ?? 0.3) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">
                    {selectedUser.failScore.toFixed(1)} ({selectedUser.failedLogins24h} fails)
                  </span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">User Alerts ({Math.round((selectedUser.weights?.alerts ?? 0.25) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">
                    {selectedUser.alertScore.toFixed(1)} ({selectedUser.activeAlerts} active)
                  </span>
                </div>
                <div className="p-2 rounded bg-[#15122b]">
                  <span className="text-slate-400 block">MFA Missing ({Math.round((selectedUser.weights?.mfaMissing ?? 0.1) * 100)}%)</span>
                  <span className="text-slate-100 font-bold">{selectedUser.mfaMissingScore.toFixed(1)}</span>
                </div>
              </div>
            </div>
          )}
        </div>
      </div>

      {/* Configured Read-Only Weights Table */}
      <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/20">
        <h2 className="text-sm font-semibold text-white mb-3">Configured Risk Model Weights (Read-Only)</h2>
        {weights.length === 0 ? (
          <p className="text-xs text-slate-500">No weights configured.</p>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3">
            {weights.map((w) => (
              <div key={w.configKey} className="p-3 rounded-lg bg-[#15122b] border border-purple-900/30">
                <div className="text-xs font-mono text-purple-300">{w.configKey}</div>
                <div className="text-lg font-bold font-mono text-white mt-1">
                  {Number(w.weightValue).toFixed(2)}
                </div>
                {w.description && (
                  <div className="text-[11px] text-slate-400 mt-1">{w.description}</div>
                )}
              </div>
            ))}
          </div>
        )}
      </div>
    </div>
  );
};
export default RiskScoring;
