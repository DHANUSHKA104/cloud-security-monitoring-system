import React, { useState, useEffect, useCallback } from 'react';
import { Link } from 'react-router-dom';
import { apiClient } from '@/services/api/apiClient';
import { useAuth } from '@/contexts/AuthContext';
import { useManualRefresh } from '@/hooks/useManualRefresh';
import { formatDateTime } from '@/utils/formatters/dateFormatter';
import { AlertTriangle, ShieldCheck, CheckCircle2, ArrowRight, RefreshCw, X, Activity, Layers } from 'lucide-react';

interface AlertItem {
  id: string;
  ruleCode: string;
  ruleName: string;
  mitreTechnique: string;
  incidentId: string | null;
  title: string;
  severity: string;
  status: string;
  source?: string;
  sourceIp: string | null;
  username: string | null;
  hostName: string;
  correlationKey: string;
  eventCount: number;
  dedupKey: string;
  firstSeenAt: string;
  lastSeenAt: string;
  createdAt: string;
  evidence?: {
    id: number;
    stepOrder: number;
    rationale: string;
    event?: {
      id: string;
      eventType: string;
      eventTimestamp: string;
      sourceIp: string;
      rawPayload: string;
    };
  }[];
}

interface AlertStats {
  activeAlerts: number;
  critical: number;
  high: number;
  medium: number;
}

export const AlertWorkbench: React.FC = () => {
  const { user } = useAuth();
  const canModify = user?.role === 'ADMIN' || user?.role === 'ANALYST';
  const [alerts, setAlerts] = useState<AlertItem[]>([]);
  const [stats, setStats] = useState<AlertStats>({ activeAlerts: 0, critical: 0, high: 0, medium: 0 });
  const [loading, setLoading] = useState<boolean>(true);
  const [autoPoll, setAutoPoll] = useState<boolean>(true);
  const [selectedAlert, setSelectedAlert] = useState<AlertItem | null>(null);

  const fetchAlerts = useCallback(async () => {
    try {
      const data = await apiClient.get<{ content: AlertItem[] }>('/api/alerts?size=50');
      setAlerts(data.content || []);
      const statsData = await apiClient.get<AlertStats>('/api/alerts/stats');
      setStats(statsData);
    } catch (e) {
      console.error('Failed to fetch alerts:', e);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchAlerts();
  }, [fetchAlerts]);

  const { refreshing, triggerRefresh } = useManualRefresh(fetchAlerts);

  // 5s Auto Poll (pauses when tab is hidden)
  useEffect(() => {
    if (!autoPoll) return;
    const interval = setInterval(() => {
      if (document.visibilityState === 'visible') {
        fetchAlerts();
      }
    }, 5000);
    return () => clearInterval(interval);
  }, [autoPoll, fetchAlerts]);

  const handleResolve = async (alertId: string) => {
    try {
      await apiClient.post(`/api/alerts/${alertId}/resolve`);
      fetchAlerts();
    } catch (e) {
      console.error('Failed to resolve alert:', e);
    }
  };

  const handleViewEvidence = async (alert: AlertItem) => {
    try {
      const full = await apiClient.get<AlertItem>(`/api/alerts/${alert.id}`);
      setSelectedAlert(full);
    } catch {
      setSelectedAlert(alert);
    }
  };

  const getSeverityStyle = (sev: string) => {
    switch (sev.toUpperCase()) {
      case 'CRITICAL':
        return 'bg-red-950/80 text-red-400 border border-red-700/60';
      case 'HIGH':
        return 'bg-amber-950/80 text-amber-400 border border-amber-700/60';
      case 'MEDIUM':
        return 'bg-yellow-950/80 text-yellow-400 border border-yellow-700/60';
      default:
        return 'bg-slate-900 text-slate-400 border border-slate-700';
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-purple-900/20 pb-5">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-white tracking-tight">Alert Workbench & Evidence</h1>
            <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-violet-950/80 text-violet-300 border border-violet-800/40">
              MITRE ATT&CK Mapped
            </span>
          </div>
          <p className="text-sm text-slate-400 mt-1">
            Real-time correlated detections, active SHA-256 deduplication and multi-stage attack replay forensics.
          </p>
        </div>

        <div className="flex items-center gap-3">
          <button
            onClick={() => setAutoPoll(!autoPoll)}
            className={`flex items-center gap-2 px-3 py-1.5 rounded-lg text-xs font-medium border transition-all ${
              autoPoll
                ? 'bg-emerald-950/60 text-emerald-300 border-emerald-800/50 hover:bg-emerald-900/40'
                : 'bg-slate-900 text-slate-400 border-slate-800 hover:bg-slate-800'
            }`}
          >
            <span className={`w-2 h-2 rounded-full ${autoPoll ? 'bg-emerald-400 animate-pulse' : 'bg-slate-500'}`} />
            {autoPoll ? '5s Polling Active' : 'Polling Paused'}
          </button>

          <button
            type="button"
            onClick={triggerRefresh}
            disabled={refreshing}
            title="Refresh Now"
            className="p-2 rounded-lg bg-purple-950/50 text-purple-300 border border-purple-800/40 hover:bg-purple-900/40 transition-colors disabled:opacity-60"
          >
            <RefreshCw className={`w-4 h-4 ${loading || refreshing ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* Stats Cards */}
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/30">
          <div className="text-xs font-medium text-slate-400 uppercase tracking-wider">Active Alerts</div>
          <div className="text-2xl font-bold text-white mt-1">{stats.activeAlerts}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-red-900/30">
          <div className="text-xs font-medium text-red-400 uppercase tracking-wider">Critical Priority</div>
          <div className="text-2xl font-bold text-red-400 mt-1">{stats.critical}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-amber-900/30">
          <div className="text-xs font-medium text-amber-400 uppercase tracking-wider">High Severity</div>
          <div className="text-2xl font-bold text-amber-400 mt-1">{stats.high}</div>
        </div>
        <div className="p-4 rounded-xl bg-[#0e0c1f] border border-yellow-900/30">
          <div className="text-xs font-medium text-yellow-400 uppercase tracking-wider">Medium Severity</div>
          <div className="text-2xl font-bold text-yellow-400 mt-1">{stats.medium}</div>
        </div>
      </div>

      {/* Alerts Table */}
      <div className="rounded-xl bg-[#0e0c1f] border border-purple-900/20 overflow-hidden shadow-xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#15122b] text-slate-400 text-xs uppercase tracking-wider border-b border-purple-900/30">
              <tr>
                <th className="py-3 px-4">Severity</th>
                <th className="py-3 px-4">Alert Title & Detection Rule</th>
                <th className="py-3 px-4">MITRE Technique</th>
                <th className="py-3 px-4">Target Endpoint</th>
                <th className="py-3 px-4">Active Dedup</th>
                <th className="py-3 px-4">Linked Incident</th>
                <th className="py-3 px-4 text-right">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-purple-900/10">
              {alerts.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-12 text-center text-slate-500">
                    <ShieldCheck className="w-8 h-8 mx-auto mb-2 opacity-40 text-emerald-400" />
                    No security alerts currently active. System clear.
                  </td>
                </tr>
              ) : (
                alerts.map((alert) => (
                  <tr key={alert.id} className="hover:bg-purple-950/20 transition-colors">
                    <td className="py-3.5 px-4">
                      <span className={`px-2.5 py-1 rounded text-xs font-bold ${getSeverityStyle(alert.severity)}`}>
                        {alert.severity}
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className="font-semibold text-slate-200">{alert.title}</span>
                        {alert.source === 'SIMULATED' && (
                          <span className="px-1.5 py-0.5 rounded text-[10px] font-mono font-bold bg-amber-950 text-amber-300 border border-amber-700/60">
                            SIMULATED
                          </span>
                        )}
                      </div>
                      <div className="text-xs text-slate-400 font-mono mt-0.5">{alert.ruleCode}</div>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="px-2 py-0.5 rounded text-xs font-mono font-bold bg-violet-950 text-violet-300 border border-violet-800">
                        {alert.mitreTechnique || 'T1110'}
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      <div className="text-xs font-mono text-slate-300">{alert.hostName}</div>
                      <div className="text-xs text-slate-500">{alert.username || 'System'}</div>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="px-2 py-0.5 rounded-full text-xs font-medium bg-purple-950/80 text-purple-300 border border-purple-800/40">
                        ×{alert.eventCount} Events
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      {alert.incidentId ? (
                        <Link
                          to={`/incidents/${alert.incidentId}`}
                          className="inline-flex items-center gap-1.5 text-xs font-medium text-violet-400 hover:text-violet-300 bg-violet-950/40 px-2.5 py-1 rounded-md border border-violet-800/40"
                        >
                          View Incident <ArrowRight className="w-3 h-3" />
                        </Link>
                      ) : (
                        <span className="text-xs text-slate-500">Standalone</span>
                      )}
                    </td>
                    <td className="py-3.5 px-4 text-right">
                      <div className="flex items-center justify-end gap-2">
                        <button
                          onClick={() => handleViewEvidence(alert)}
                          className="px-2.5 py-1 rounded bg-[#1c1839] hover:bg-[#282252] text-xs font-medium text-purple-200 border border-purple-800/40 transition-colors"
                        >
                          Evidence Trail
                        </button>
                        {canModify && alert.status !== 'RESOLVED' && (
                          <button
                            onClick={() => handleResolve(alert.id)}
                            className="p-1 rounded bg-emerald-950/50 hover:bg-emerald-900/50 text-emerald-400 border border-emerald-800/40 transition-colors"
                            title="Mark Resolved"
                          >
                            <CheckCircle2 className="w-4 h-4" />
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Forensic Evidence Trail Modal */}
      {selectedAlert && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fadeIn">
          <div className="w-full max-w-3xl bg-[#0e0c1f] border border-purple-800/50 rounded-2xl shadow-2xl overflow-hidden flex flex-col max-h-[85vh]">
            <div className="flex items-center justify-between p-4 border-b border-purple-900/30 bg-[#15122b]">
              <div className="flex items-center gap-2.5">
                <Activity className="w-5 h-5 text-purple-400" />
                <div>
                  <h3 className="font-semibold text-white text-base">Forensic Evidence Trail</h3>
                  <p className="text-xs text-slate-400">{selectedAlert.title} ({selectedAlert.ruleCode})</p>
                </div>
              </div>
              <button
                onClick={() => setSelectedAlert(null)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800/50 transition-colors"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-5 space-y-4 overflow-y-auto">
              <div className="flex items-center justify-between p-3 rounded-xl bg-[#15122b] border border-purple-900/30 text-xs">
                <div><span className="text-slate-400">Target Host:</span> <span className="font-mono text-purple-300 font-bold">{selectedAlert.hostName}</span></div>
                <div><span className="text-slate-400">Attacker IP:</span> <span className="font-mono text-amber-300 font-bold">{selectedAlert.sourceIp || 'Local'}</span></div>
                <div><span className="text-slate-400">Dedup Key:</span> <span className="font-mono text-slate-400">{selectedAlert.dedupKey.substring(0, 16)}...</span></div>
              </div>

              <div className="space-y-3">
                <h4 className="text-xs font-bold text-slate-300 uppercase tracking-wider">Step-by-Step Evidence Chronology:</h4>

                {(!selectedAlert.evidence || selectedAlert.evidence.length === 0) ? (
                  <div className="p-4 rounded-lg bg-[#15122b]/50 text-center text-xs text-slate-500">
                    No telemetry events explicitly linked yet. Deduplication count: {selectedAlert.eventCount}.
                  </div>
                ) : (
                  selectedAlert.evidence.map((evItem) => (
                    <div key={evItem.id} className="p-3.5 rounded-xl bg-[#131026] border border-purple-900/30 space-y-2">
                      <div className="flex items-center justify-between">
                        <span className="px-2 py-0.5 rounded text-xs font-bold bg-violet-950 text-violet-300 border border-violet-800">
                          Step #{evItem.stepOrder}
                        </span>
                        <span className="text-xs text-slate-400 font-mono">
                          {evItem.event ? formatDateTime(evItem.event.eventTimestamp) : ''}
                        </span>
                      </div>
                      <div className="text-xs text-slate-300 font-medium">{evItem.rationale}</div>
                      {evItem.event && (
                        <div className="p-2.5 rounded-lg bg-black/50 border border-purple-900/20 font-mono text-[11px] text-purple-300/90 overflow-x-auto">
                          <div>Type: {evItem.event.eventType} | Source IP: {evItem.event.sourceIp || 'Local'}</div>
                          <div className="mt-1 text-slate-400 truncate">Payload: {evItem.event.rawPayload}</div>
                        </div>
                      )}
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="p-4 border-t border-purple-900/30 bg-[#15122b] flex justify-end">
              <button
                onClick={() => setSelectedAlert(null)}
                className="px-4 py-1.5 rounded-lg bg-slate-800 hover:bg-slate-700 text-sm font-medium text-white transition-colors"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
