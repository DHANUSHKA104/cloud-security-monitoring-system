import React, { useState, useEffect, useCallback, useRef } from 'react';
import { apiClient } from '@/services/api/apiClient';
import { useAuth } from '@/contexts/AuthContext';
import { useManualRefresh } from '@/hooks/useManualRefresh';
import { formatDateTime } from '@/utils/formatters/dateFormatter';
import { ShieldX, Plus, RefreshCw, Trash2, CheckCircle2, ShieldCheck } from 'lucide-react';

interface BlockedIp {
  id: string;
  ipAddress: string;
  blockedByPlaybook: string;
  reason: string;
  expiresAt: string;
  blockedAt: string;
}

interface AllowlistEntry {
  id: string;
  cidr: string;
  description: string;
  createdAt: string;
}

export const Blocklist: React.FC = () => {
  const { user } = useAuth();
  const isAdmin = user?.role === 'ADMIN';

  const [blockedIps, setBlockedIps] = useState<BlockedIp[]>([]);
  const [allowlist, setAllowlist] = useState<AllowlistEntry[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [showModal, setShowModal] = useState<boolean>(false);
  const [showAllowModal, setShowAllowModal] = useState<boolean>(false);
  const [newIp, setNewIp] = useState<string>('');
  const [newReason, setNewReason] = useState<string>('Admin manual quarantine');
  const [newCidr, setNewCidr] = useState<string>('');
  const [newCidrDesc, setNewCidrDesc] = useState<string>('Trusted office / gateway subnet');
  const [actionMessage, setActionMessage] = useState<string | null>(null);
  const inFlightRef = useRef(false);

  const fetchData = useCallback(async () => {
    if (inFlightRef.current) return;
    inFlightRef.current = true;
    try {
      const [bl, al] = await Promise.all([
        apiClient.get<BlockedIp[]>('/api/blocklist'),
        apiClient.get<AllowlistEntry[]>('/api/blocklist/allowlist'),
      ]);
      setBlockedIps(bl || []);
      setAllowlist(al || []);
    } catch (e) {
      console.error('Failed to load blocklist/allowlist:', e);
    } finally {
      inFlightRef.current = false;
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchData();
    const interval = setInterval(() => {
      if (document.visibilityState === 'visible') {
        fetchData();
      }
    }, 5000);
    return () => clearInterval(interval);
  }, [fetchData]);

  const { refreshing, triggerRefresh } = useManualRefresh(fetchData);

  const handleUnblock = async (ip: string) => {
    try {
      await apiClient.delete(`/api/blocklist/${encodeURIComponent(ip)}`);
      setActionMessage(`IP ${ip} successfully removed from active quarantine.`);
      fetchData();
    } catch (e: any) {
      setActionMessage(e?.response?.data?.message || `Failed to unblock IP ${ip} (Admin role required).`);
    } finally {
      setTimeout(() => setActionMessage(null), 4000);
    }
  };

  const handleManualBlock = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newIp.trim()) return;
    try {
      await apiClient.post('/api/blocklist', { ip: newIp.trim(), reason: newReason.trim() });
      setActionMessage(`IP ${newIp} successfully quarantined.`);
      setNewIp('');
      setShowModal(false);
      fetchData();
    } catch (e: any) {
      setActionMessage(e?.response?.data?.message || 'Failed to quarantine IP (Admin role required).');
    } finally {
      setTimeout(() => setActionMessage(null), 4000);
    }
  };

  const handleAddAllowlist = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newCidr.trim()) return;
    try {
      await apiClient.post('/api/blocklist/allowlist', { cidr: newCidr.trim(), description: newCidrDesc.trim() });
      setActionMessage(`Trusted CIDR ${newCidr} added to allowlist.`);
      setNewCidr('');
      setShowAllowModal(false);
      fetchData();
    } catch (e: any) {
      setActionMessage(e?.response?.data?.message || 'Failed to add allowlist CIDR.');
    } finally {
      setTimeout(() => setActionMessage(null), 4000);
    }
  };

  const handleDeleteAllowlist = async (id: string, cidr: string) => {
    try {
      await apiClient.delete(`/api/blocklist/allowlist/${id}`);
      setActionMessage(`Removed ${cidr} from allowlist.`);
      fetchData();
    } catch (e: any) {
      setActionMessage(e?.response?.data?.message || `Cannot remove protected CIDR ${cidr}.`);
    } finally {
      setTimeout(() => setActionMessage(null), 4000);
    }
  };

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-purple-900/20 pb-5">
        <div>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-white tracking-tight">Application-Layer Quarantine Blocklist</h1>
            <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-rose-950/80 text-rose-300 border border-rose-800/40">
              HTTP Filter Enforced
            </span>
          </div>
          <p className="text-sm text-slate-400 mt-1">
            Application/API layer quarantine enforced before Spring Security (SSH/host firewall untouched). Managed via automated playbooks or Admins.
          </p>
        </div>

        <div className="flex items-center gap-3">
          {isAdmin && (
            <>
              <button
                onClick={() => setShowAllowModal(true)}
                className="flex items-center gap-2 px-3.5 py-1.5 rounded-lg bg-emerald-950/70 hover:bg-emerald-900/70 text-emerald-300 border border-emerald-800/50 text-sm font-semibold transition-all"
              >
                <Plus className="w-4 h-4" />
                Add Allowlist CIDR
              </button>
              <button
                onClick={() => setShowModal(true)}
                className="flex items-center gap-2 px-3.5 py-1.5 rounded-lg bg-rose-950/80 hover:bg-rose-900/80 text-rose-300 border border-rose-800/50 text-sm font-semibold transition-all shadow-lg shadow-rose-950/30"
              >
                <Plus className="w-4 h-4" />
                Manual Quarantine
              </button>
            </>
          )}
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

      {actionMessage && (
        <div className="p-3.5 rounded-xl bg-violet-950/60 border border-violet-800/50 text-violet-300 text-sm flex items-center gap-2 animate-fadeIn">
          <CheckCircle2 className="w-4 h-4 text-emerald-400" />
          {actionMessage}
        </div>
      )}

      {/* Blocklist Table */}
      <div className="rounded-xl bg-[#0e0c1f] border border-purple-900/20 overflow-hidden shadow-xl">
        <div className="px-4 py-3 bg-[#15122b] border-b border-purple-900/30 text-xs font-semibold uppercase tracking-wider text-slate-300">
          Active Quarantined IPs ({blockedIps.length})
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#15122b]/70 text-slate-400 text-xs uppercase tracking-wider border-b border-purple-900/30">
              <tr>
                <th className="py-3 px-4">Quarantined IP</th>
                <th className="py-3 px-4">Blocked By</th>
                <th className="py-3 px-4">Quarantine Rationale</th>
                <th className="py-3 px-4">Blocked At</th>
                <th className="py-3 px-4">Expires At</th>
                {isAdmin && <th className="py-3 px-4 text-right">Action</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-purple-900/10">
              {blockedIps.length === 0 ? (
                <tr>
                  <td colSpan={isAdmin ? 6 : 5} className="py-12 text-center text-slate-500">
                    <ShieldCheck className="w-8 h-8 mx-auto mb-2 opacity-40 text-emerald-400" />
                    No IP addresses currently under quarantine.
                  </td>
                </tr>
              ) : (
                blockedIps.map((b) => (
                  <tr key={b.id} className="hover:bg-purple-950/20 transition-colors">
                    <td className="py-3.5 px-4">
                      <div className="flex items-center gap-2">
                        <span className="font-mono text-sm font-bold text-rose-400">{b.ipAddress}</span>
                        <span className="px-1.5 py-0.2 rounded text-[10px] font-bold bg-rose-950 text-rose-400 border border-rose-800">
                          403 IP_BLOCKED
                        </span>
                      </div>
                    </td>
                    <td className="py-3.5 px-4 font-mono text-xs text-purple-300">{b.blockedByPlaybook}</td>
                    <td className="py-3.5 px-4 text-xs text-slate-300 max-w-xs">{b.reason}</td>
                    <td className="py-3.5 px-4 font-mono text-xs text-slate-400">{formatDateTime(b.blockedAt)}</td>
                    <td className="py-3.5 px-4 font-mono text-xs text-amber-300/90">{formatDateTime(b.expiresAt)}</td>
                    {isAdmin && (
                      <td className="py-3.5 px-4 text-right">
                        <button
                          onClick={() => handleUnblock(b.ipAddress)}
                          className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded bg-[#1c1839] hover:bg-rose-950/60 text-xs font-medium text-slate-300 hover:text-rose-300 border border-purple-800/40 hover:border-rose-700/50 transition-colors"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                          Unblock
                        </button>
                      </td>
                    )}
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Trusted CIDR Allowlist Table */}
      <div className="rounded-xl bg-[#0e0c1f] border border-purple-900/20 overflow-hidden shadow-xl">
        <div className="px-4 py-3 bg-[#15122b] border-b border-purple-900/30 text-xs font-semibold uppercase tracking-wider text-emerald-300">
          Trusted CIDR Immunity Allowlist ({allowlist.length})
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="bg-[#15122b]/70 text-slate-400 text-xs uppercase tracking-wider border-b border-purple-900/30">
              <tr>
                <th className="py-2.5 px-4">CIDR Subnet</th>
                <th className="py-2.5 px-4">Description</th>
                <th className="py-2.5 px-4">Created At</th>
                {isAdmin && <th className="py-2.5 px-4 text-right">Action</th>}
              </tr>
            </thead>
            <tbody className="divide-y divide-purple-900/10">
              {allowlist.map((a) => (
                <tr key={a.id} className="hover:bg-purple-950/20 transition-colors">
                  <td className="py-2.5 px-4 font-mono text-xs font-bold text-emerald-400">{a.cidr}</td>
                  <td className="py-2.5 px-4 text-xs text-slate-300">{a.description}</td>
                  <td className="py-2.5 px-4 font-mono text-xs text-slate-400">{formatDateTime(a.createdAt)}</td>
                  {isAdmin && (
                    <td className="py-2.5 px-4 text-right">
                      <button
                        onClick={() => handleDeleteAllowlist(a.id, a.cidr)}
                        className="inline-flex items-center gap-1 px-2 py-1 rounded bg-[#1c1839] hover:bg-rose-950/60 text-xs text-slate-400 hover:text-rose-300 border border-purple-800/40"
                      >
                        <Trash2 className="w-3 h-3" />
                        Remove
                      </button>
                    </td>
                  )}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {/* Manual Block Modal */}
      {showModal && isAdmin && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fadeIn">
          <div className="w-full max-w-md bg-[#0e0c1f] border border-purple-800/50 rounded-2xl shadow-2xl p-5 space-y-4">
            <h3 className="font-bold text-white text-base flex items-center gap-2">
              <ShieldX className="w-5 h-5 text-rose-400" />
              Manual IP Quarantine
            </h3>
            <p className="text-xs text-slate-400">Drops HTTP/REST requests from this IP with HTTP 403 IP_BLOCKED.</p>
            <form onSubmit={handleManualBlock} className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Target IP Address</label>
                <input type="text" required placeholder="e.g. 198.51.100.42" value={newIp} onChange={(e) => setNewIp(e.target.value)}
                  className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-2 text-sm text-slate-200 font-mono" />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Quarantine Reason</label>
                <input type="text" required value={newReason} onChange={(e) => setNewReason(e.target.value)}
                  className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-2 text-sm text-slate-200" />
              </div>
              <div className="flex items-center justify-end gap-2 pt-2">
                <button type="button" onClick={() => setShowModal(false)} className="px-3.5 py-1.5 rounded-lg bg-slate-800 text-slate-300 text-xs font-semibold">Cancel</button>
                <button type="submit" className="px-3.5 py-1.5 rounded-lg bg-rose-600 hover:bg-rose-500 text-white text-xs font-semibold">Enforce Quarantine</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Allowlist CIDR Modal */}
      {showAllowModal && isAdmin && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-black/70 backdrop-blur-sm animate-fadeIn">
          <div className="w-full max-w-md bg-[#0e0c1f] border border-emerald-800/50 rounded-2xl shadow-2xl p-5 space-y-4">
            <h3 className="font-bold text-white text-base flex items-center gap-2">
              <ShieldCheck className="w-5 h-5 text-emerald-400" />
              Add Trusted CIDR to Allowlist
            </h3>
            <form onSubmit={handleAddAllowlist} className="space-y-3">
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">CIDR / IP</label>
                <input type="text" required placeholder="e.g. 10.20.0.0/16" value={newCidr} onChange={(e) => setNewCidr(e.target.value)}
                  className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-2 text-sm text-slate-200 font-mono" />
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Description</label>
                <input type="text" required value={newCidrDesc} onChange={(e) => setNewCidrDesc(e.target.value)}
                  className="w-full bg-[#15122b] border border-purple-900/40 rounded-lg px-3 py-2 text-sm text-slate-200" />
              </div>
              <div className="flex items-center justify-end gap-2 pt-2">
                <button type="button" onClick={() => setShowAllowModal(false)} className="px-3.5 py-1.5 rounded-lg bg-slate-800 text-slate-300 text-xs font-semibold">Cancel</button>
                <button type="submit" className="px-3.5 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold">Save Allowlist CIDR</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
