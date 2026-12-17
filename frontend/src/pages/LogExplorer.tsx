import React, { useState, useEffect, useCallback } from 'react';
import { apiClient } from '@/services/api/apiClient';
import { useManualRefresh } from '@/hooks/useManualRefresh';
import { formatDateTime } from '@/utils/formatters/dateFormatter';
import { RefreshCw, Search, ShieldAlert, Terminal, Eye, X, Copy, Check } from 'lucide-react';

interface SecurityEvent {
  id: string;
  eventType: string;
  source: string;
  severity: string;
  sourceIp: string | null;
  username: string | null;
  hostName: string;
  correlationKey: string;
  blockedSource: boolean;
  eventTimestamp: string;
  rawPayload: string;
}

interface PageData {
  content: SecurityEvent[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export const LogExplorer: React.FC = () => {
  const [events, setEvents] = useState<SecurityEvent[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [autoPoll, setAutoPoll] = useState<boolean>(true);
  const [selectedEvent, setSelectedEvent] = useState<SecurityEvent | null>(null);
  const [copied, setCopied] = useState<boolean>(false);

  // Filters
  const [eventType, setEventType] = useState<string>('');
  const [severity, setSeverity] = useState<string>('');
  const [hostName, setHostName] = useState<string>('');
  const [username, setUsername] = useState<string>('');
  const [sourceIp, setSourceIp] = useState<string>('');
  const [searchQuery, setSearchQuery] = useState<string>('');
  const [page, setPage] = useState<number>(0);
  const [totalPages, setTotalPages] = useState<number>(0);
  const [totalElements, setTotalElements] = useState<number>(0);

  const handleClearFilters = () => {
    setEventType('');
    setSeverity('');
    setHostName('');
    setUsername('');
    setSourceIp('');
    setSearchQuery('');
    setPage(0);
  };

  const fetchEvents = useCallback(async () => {
    try {
      const params = new URLSearchParams();
      if (eventType) params.append('eventType', eventType);
      if (severity) params.append('severity', severity);
      if (hostName) params.append('hostName', hostName);
      if (username) params.append('username', username);
      if (sourceIp) params.append('sourceIp', sourceIp);
      if (searchQuery.trim()) params.append('q', searchQuery.trim());
      params.append('page', page.toString());
      params.append('size', '50');

      const data = await apiClient.get<PageData>(`/api/events?${params.toString()}`);
      setEvents(data.content || []);
      setTotalPages(data.totalPages || 0);
      setTotalElements(data.totalElements || 0);
    } catch (e) {
      console.error('Failed to fetch events:', e);
    } finally {
      setLoading(false);
    }
  }, [eventType, severity, hostName, username, sourceIp, searchQuery, page]);

  useEffect(() => {
    fetchEvents();
  }, [fetchEvents]);

  const { refreshing, triggerRefresh } = useManualRefresh(fetchEvents);

  // 5-second auto polling (paused when browser tab is hidden)
  useEffect(() => {
    if (!autoPoll) return;
    const interval = setInterval(() => {
      if (document.visibilityState === 'visible') {
        fetchEvents();
      }
    }, 5000);
    return () => clearInterval(interval);
  }, [autoPoll, fetchEvents]);

  const handleCopy = (text: string) => {
    navigator.clipboard.writeText(text);
    setCopied(true);
    setTimeout(() => setCopied(false), 2000);
  };

  const formatPayload = (raw: string) => {
    try {
      return JSON.stringify(JSON.parse(raw), null, 2);
    } catch {
      return raw;
    }
  };

  const getSeverityBadge = (sev: string) => {
    switch (sev.toUpperCase()) {
      case 'CRITICAL':
        return 'bg-red-950/80 text-red-400 border border-red-700/50';
      case 'HIGH':
        return 'bg-amber-950/80 text-amber-400 border border-amber-700/50';
      case 'MEDIUM':
        return 'bg-yellow-950/80 text-yellow-400 border border-yellow-700/50';
      default:
        return 'bg-slate-900 text-slate-400 border border-slate-700/50';
    }
  };

  const getEventTypeBadge = (type: string) => {
    if (type.includes('FAIL')) {
      return 'bg-rose-950/80 text-rose-300 border border-rose-800/40';
    }
    if (type.includes('SUCCESS')) {
      return 'bg-emerald-950/80 text-emerald-300 border border-emerald-800/40';
    }
    if (type.includes('ELEVATION') || type.includes('SUDO')) {
      return 'bg-orange-950/80 text-orange-300 border border-orange-800/40';
    }
    if (type.includes('BLOCKED')) {
      return 'bg-purple-950/80 text-purple-300 border border-purple-800/40';
    }
    return 'bg-indigo-950/80 text-indigo-300 border border-indigo-800/40';
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-purple-900/20 pb-5">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-white tracking-tight">SIEM Log Explorer</h1>
            <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-violet-950/80 text-violet-300 border border-violet-800/40">
              Live Pipeline
            </span>
          </div>
          <p className="text-sm text-slate-400 mt-1">
            Real-time security telemetry ingestion, normalized auth events & forensic raw payload drawer.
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
            className="p-2 rounded-lg bg-purple-950/50 text-purple-300 border border-purple-800/40 hover:bg-purple-900/40 transition-colors disabled:opacity-60"
            title="Refresh Now"
          >
            <RefreshCw className={`w-4 h-4 ${loading || refreshing ? 'animate-spin' : ''}`} />
          </button>
        </div>
      </div>

      {/* Filter Bar */}
      <div className="p-4 rounded-xl bg-[#0e0c1f] border border-purple-900/20 space-y-3">
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-3">
          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Event Type</label>
            <select
              value={eventType}
              onChange={(e) => { setEventType(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 focus:outline-none focus:border-violet-500"
            >
              <option value="">All Event Types</option>
              <option value="AUTH_LOGIN_FAILED">AUTH_LOGIN_FAILED</option>
              <option value="AUTH_LOGIN_SUCCESS">AUTH_LOGIN_SUCCESS</option>
              <option value="PRIVILEGE_ELEVATION">PRIVILEGE_ELEVATION</option>
              <option value="SECURITY_BLOCKED_REQUEST">SECURITY_BLOCKED_REQUEST</option>
              <option value="AUTH_ACCOUNT_LOCKED">AUTH_ACCOUNT_LOCKED</option>
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Severity</label>
            <select
              value={severity}
              onChange={(e) => { setSeverity(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 focus:outline-none focus:border-violet-500"
            >
              <option value="">All Severities</option>
              <option value="CRITICAL">Critical</option>
              <option value="HIGH">High</option>
              <option value="MEDIUM">Medium</option>
              <option value="INFO">Info</option>
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Host Name</label>
            <input
              type="text"
              placeholder="e.g. linux-prod-01"
              value={hostName}
              onChange={(e) => { setHostName(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 placeholder-slate-600 focus:outline-none focus:border-violet-500"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Username</label>
            <input
              type="text"
              placeholder="e.g. root, admin"
              value={username}
              onChange={(e) => { setUsername(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 placeholder-slate-600 focus:outline-none focus:border-violet-500"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Source IP</label>
            <input
              type="text"
              placeholder="e.g. 203.0.113.42"
              value={sourceIp}
              onChange={(e) => { setSourceIp(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 placeholder-slate-600 focus:outline-none focus:border-violet-500"
            />
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-400 mb-1">Search Payload</label>
            <input
              type="text"
              placeholder="Keyword / raw log"
              value={searchQuery}
              onChange={(e) => { setSearchQuery(e.target.value); setPage(0); }}
              className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-1.5 text-sm text-slate-200 placeholder-slate-600 focus:outline-none focus:border-violet-500"
            />
          </div>
        </div>
        {(eventType || severity || hostName || username || sourceIp || searchQuery) && (
          <div className="flex justify-end">
            <button
              type="button"
              onClick={handleClearFilters}
              className="text-xs text-purple-300 hover:text-white px-2.5 py-1 rounded bg-purple-950/50 border border-purple-800/40"
            >
              Clear Filters
            </button>
          </div>
        )}
      </div>

      {/* Events Table */}
      <div className="rounded-xl bg-[#0e0c1f] border border-purple-900/20 overflow-hidden shadow-xl">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#15122b] text-slate-400 text-xs uppercase tracking-wider border-b border-purple-900/30">
              <tr>
                <th className="py-3 px-3">Timestamp (IST)</th>
                <th className="py-3 px-3">Event Type</th>
                <th className="py-3 px-3">Severity</th>
                <th className="py-3 px-3">Host / Endpoint</th>
                <th className="py-3 px-3">User</th>
                <th className="py-3 px-3">Source IP</th>
                <th className="py-3 px-3">Correlation Key</th>
                <th className="py-3 px-3 text-right">Inspect</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-purple-900/10">
              {events.length === 0 ? (
                <tr>
                  <td colSpan={8} className="py-12 text-center text-slate-500">
                    <Terminal className="w-8 h-8 mx-auto mb-2 opacity-40" />
                    No security telemetry events matching filters found.
                  </td>
                </tr>
              ) : (
                events.map((ev) => (
                  <tr key={ev.id} className="hover:bg-purple-950/20 transition-colors">
                    <td className="py-3 px-3 text-xs font-mono text-slate-300 whitespace-nowrap">
                      {formatDateTime(ev.eventTimestamp)}
                    </td>
                    <td className="py-3 px-3">
                      <div className="flex items-center gap-1.5 flex-wrap">
                        <span className={`px-2 py-0.5 rounded text-xs font-medium font-mono ${getEventTypeBadge(ev.eventType)}`}>
                          {ev.eventType}
                        </span>
                        {ev.source === 'SIMULATED' && (
                          <span className="px-1.5 py-0.5 rounded text-[10px] font-mono font-bold bg-amber-950 text-amber-300 border border-amber-700/60">
                            SIMULATED
                          </span>
                        )}
                      </div>
                    </td>
                    <td className="py-3 px-3">
                      <span className={`px-2 py-0.5 rounded text-xs font-medium ${getSeverityBadge(ev.severity)}`}>
                        {ev.severity}
                      </span>
                    </td>
                    <td className="py-3 px-3 font-mono text-xs text-slate-300">
                      {ev.hostName}
                    </td>
                    <td className="py-3 px-3 text-xs font-medium text-slate-200 max-w-[160px] truncate" title={ev.username || undefined}>
                      {ev.username || <span className="text-slate-600">N/A</span>}
                    </td>
                    <td className="py-3 px-3">
                      {ev.sourceIp ? (
                        <div className="flex items-center gap-1.5 flex-wrap">
                          <span className="font-mono text-xs text-slate-300">{ev.sourceIp}</span>
                          {ev.blockedSource && (
                            <span className="px-1.5 py-0.2 rounded text-[10px] font-bold bg-rose-950 text-rose-400 border border-rose-800">
                              QUARANTINED
                            </span>
                          )}
                        </div>
                      ) : (
                        <span className="text-slate-600 text-xs">Local Host</span>
                      )}
                    </td>
                    <td className="py-3 px-3 font-mono text-xs text-purple-300/80 max-w-[170px] truncate" title={ev.correlationKey}>
                      {ev.correlationKey}
                    </td>
                    <td className="py-3 px-3 text-right whitespace-nowrap">
                      <button
                        onClick={() => setSelectedEvent(ev)}
                        className="inline-flex items-center gap-1 px-2.5 py-1 rounded bg-[#1c1839] hover:bg-[#282252] text-xs font-medium text-purple-200 border border-purple-800/40 transition-colors"
                      >
                        <Eye className="w-3.5 h-3.5" />
                        Payload
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
        {totalPages > 1 && (
          <div className="flex items-center justify-between px-4 py-3 border-t border-purple-900/20 bg-[#15122b] text-xs text-slate-400">
            <span>
              Page {page + 1} of {totalPages} ({totalElements} total events)
            </span>
            <div className="flex items-center gap-2">
              <button
                type="button"
                disabled={page <= 0}
                onClick={() => setPage((p) => Math.max(0, p - 1))}
                className="px-3 py-1 rounded bg-[#1c1839] hover:bg-[#282252] text-purple-200 border border-purple-800/40 disabled:opacity-40"
              >
                Previous
              </button>
              <button
                type="button"
                disabled={page + 1 >= totalPages}
                onClick={() => setPage((p) => p + 1)}
                className="px-3 py-1 rounded bg-[#1c1839] hover:bg-[#282252] text-purple-200 border border-purple-800/40 disabled:opacity-40"
              >
                Next
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Raw Payload Drawer / Modal */}
      {selectedEvent && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fadeIn">
          <div className="w-full max-w-2xl bg-[#0e0c1f] border border-purple-800/50 rounded-2xl shadow-2xl overflow-hidden flex flex-col max-h-[85vh]">
            <div className="flex items-center justify-between p-4 border-b border-purple-900/30 bg-[#15122b]">
              <div className="flex items-center gap-2.5">
                <Terminal className="w-5 h-5 text-purple-400" />
                <h3 className="font-semibold text-white text-base">Raw Security Event Payload</h3>
              </div>
              <button
                onClick={() => setSelectedEvent(null)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-white hover:bg-slate-800/50 transition-colors"
              >
                <X className="w-5 h-5" />
              </button>
            </div>

            <div className="p-4 space-y-3 overflow-y-auto font-mono text-xs text-slate-300">
              <div className="grid grid-cols-2 gap-2 p-3 rounded-lg bg-[#15122b]/50 border border-purple-900/20 text-xs">
                <div><span className="text-slate-500">Event ID:</span> {selectedEvent.id}</div>
                <div><span className="text-slate-500">Type:</span> {selectedEvent.eventType}</div>
                <div><span className="text-slate-500">Endpoint:</span> {selectedEvent.hostName}</div>
                <div><span className="text-slate-500">User:</span> {selectedEvent.username || 'N/A'}</div>
                <div><span className="text-slate-500">Source IP:</span> {selectedEvent.sourceIp || 'Local'}</div>
                <div><span className="text-slate-500">Timestamp:</span> {selectedEvent.eventTimestamp}</div>
              </div>

              <div>
                <div className="flex items-center justify-between mb-1.5">
                  <span className="text-slate-400 font-sans font-medium text-xs">JSON Payload:</span>
                  <button
                    onClick={() => handleCopy(formatPayload(selectedEvent.rawPayload))}
                    className="flex items-center gap-1 text-[11px] text-purple-400 hover:text-purple-300 transition-colors"
                  >
                    {copied ? <Check className="w-3.5 h-3.5 text-emerald-400" /> : <Copy className="w-3.5 h-3.5" />}
                    {copied ? 'Copied' : 'Copy JSON'}
                  </button>
                </div>
                <pre className="p-3.5 rounded-xl bg-black/60 border border-purple-900/40 text-purple-300 text-xs overflow-x-auto">
                  {formatPayload(selectedEvent.rawPayload)}
                </pre>
              </div>
            </div>

            <div className="p-4 border-t border-purple-900/30 bg-[#15122b] flex justify-end">
              <button
                onClick={() => setSelectedEvent(null)}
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
