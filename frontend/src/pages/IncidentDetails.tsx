import React, { useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { useAuth } from '@/contexts/AuthContext';
import { useIncident, useIncidentTimeline } from '@/features/incidents';
import { PriorityBadge, StatusBadge, SlaTimer } from '@/features/incidents';
import { PlaybookChecklist } from '@/features/playbooks/components/PlaybookChecklist';
import { formatDateTime } from '@/utils/formatters/dateFormatter';
import { ROUTES } from '@/constants/routes.constants';
import { rawAxiosInstance } from '@/lib/axios';
import { apiClient } from '@/services/api/apiClient';
import { useAppStore } from '@/store/useAppStore';
import { useQueryClient } from '@tanstack/react-query';
import { FileText, Download, CheckCircle2 } from 'lucide-react';

export const IncidentDetails: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { user } = useAuth();
  const { addToast } = useAppStore();
  const queryClient = useQueryClient();
  const { data: rawIncident, isLoading } = useIncident(id || '');
  const incident = (rawIncident as any)?.incident || rawIncident;
  const { data: timeline, refetch: refetchTimeline } = useIncidentTimeline(id || '');
  const [downloadingFormat, setDownloadingFormat] = useState<'pdf' | 'csv' | null>(null);
  const [acknowledging, setAcknowledging] = useState(false);

  const handleAcknowledge = async () => {
    if (!incident) return;
    setAcknowledging(true);
    try {
      await apiClient.post(`/api/incidents/${incident.id}/acknowledge`);
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['incident', incident.id] }),
        queryClient.invalidateQueries({ queryKey: ['incidents'] }),
        queryClient.invalidateQueries({ queryKey: ['dashboard'] }),
        refetchTimeline(),
      ]);
      addToast({ type: 'success', message: `Incident ${incident.code} acknowledged` });
    } catch (e: unknown) {
      const msg = (e as { message?: string })?.message || 'Failed to acknowledge incident';
      addToast({ type: 'error', message: msg });
    } finally {
      setAcknowledging(false);
    }
  };

  const handleDownload = async (format: 'pdf' | 'csv') => {
    if (!incident) return;
    setDownloadingFormat(format);
    try {
      const response = await rawAxiosInstance.get(
        `/api/reports/incident/${incident.id}/${format}`,
        { responseType: 'blob' }
      );
      const blob = new Blob([response.data], {
        type: format === 'pdf' ? 'application/pdf' : 'text/csv;charset=utf-8',
      });
      if (blob.size === 0) {
        throw new Error(`Received empty ${format.toUpperCase()} response`);
      }
      const url = window.URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = format === 'pdf'
        ? `incident-${incident.code}-dossier.pdf`
        : `incident-${incident.code}.csv`;
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(() => window.URL.revokeObjectURL(url), 1000);
    } catch (e: unknown) {
      const msg =
        (e as { response?: { data?: { message?: string } }; message?: string })?.response?.data?.message ||
        (e as { message?: string })?.message ||
        `Failed to export ${format.toUpperCase()} report`;
      addToast({ type: 'error', message: msg });
    } finally {
      setDownloadingFormat(null);
    }
  };

  if (isLoading) {
    return (
      <div className="flex items-center justify-center p-12">
        <div className="animate-spin rounded-full h-8 w-8 border-b-2 border-purple-500"></div>
      </div>
    );
  }

  if (!incident) {
    return (
      <div className="p-8 text-center text-xs text-gray-400">
        Incident not found. <Link to={ROUTES.INCIDENTS} className="text-purple-400 underline">Return to incidents</Link>
      </div>
    );
  }

  const canExecutePlaybook = user?.role === 'ANALYST' || user?.role === 'ADMIN';

  // Circular SLA Countdown calculations (priority-aware and closed-state aware)
  const isClosed = incident.status === 'RESOLVED' || incident.status === 'CLOSED';
  const priorityWindowFallback: Record<string, number> = { P1: 900, P2: 3600, P3: 14400, P4: 86400 };
  const computedWindowSec =
    incident.createdAt && incident.slaDueAt
      ? Math.round((new Date(incident.slaDueAt).getTime() - new Date(incident.createdAt).getTime()) / 1000)
      : 0;
  const totalSlaSeconds = computedWindowSec > 0 ? computedWindowSec : (priorityWindowFallback[incident.priority] || 3600);
  const remainingSeconds = Math.max(incident.timeRemainingSeconds ?? 0, 0);
  const slaPct = isClosed
    ? 100
    : Math.min(Math.max((remainingSeconds / totalSlaSeconds) * 100, 0), 100);
  const ringRadius = 20;
  const circumference = 2 * Math.PI * ringRadius;
  const strokeDashoffset = circumference - (slaPct / 100) * circumference;
  const isClosedLate = incident.slaState === 'BREACHED' || incident.slaState === 'RESOLVED_LATE';
  const ringColor = isClosed
    ? isClosedLate
      ? '#ef4444'
      : '#10b981'
    : remainingSeconds <= 0 || incident.slaState === 'BREACHED'
    ? '#ef4444'
    : incident.slaState === 'AT_RISK'
    ? '#f59e0b'
    : '#10b981';

  return (
    <div className="space-y-6 max-w-5xl mx-auto">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
        <Link to={ROUTES.INCIDENTS} className="text-xs text-purple-400 hover:underline">
          &larr; Back to Incidents
        </Link>
        
        <div className="flex items-center gap-3">
          {/* Circular SLA Countdown Ring */}
          <div className="flex items-center gap-2 px-3 py-1.5 rounded-lg bg-gray-900 border border-gray-800">
            <div className="relative w-10 h-10 flex items-center justify-center">
              <svg className="w-full h-full transform -rotate-90">
                <circle cx="20" cy="20" r={ringRadius} stroke="#1f2937" strokeWidth="3" fill="transparent" />
                <circle
                  cx="20"
                  cy="20"
                  r={ringRadius}
                  stroke={ringColor}
                  strokeWidth="3"
                  strokeDasharray={circumference}
                  strokeDashoffset={strokeDashoffset}
                  strokeLinecap="round"
                  fill="transparent"
                  className="transition-all duration-700"
                />
              </svg>
              <span className="absolute text-[9px] font-mono font-bold text-gray-200">
                {isClosed ? 'DONE' : `${Math.round(remainingSeconds / 60)}m`}
              </span>
            </div>
            <div>
              <div className="text-[10px] text-gray-500 uppercase font-semibold">SLA Window</div>
              <div className="text-xs font-mono font-bold text-gray-200">
                {isClosed
                  ? isClosedLate
                    ? 'Closed · SLA Breached'
                    : 'Closed · In SLA'
                  : remainingSeconds > 0
                  ? `${Math.floor(remainingSeconds / 60)}m left`
                  : 'BREACHED'}
              </div>
            </div>
          </div>

          {user?.role !== 'VIEWER' && (
            <>
              {incident.acknowledgedAt ? (
                <span
                  className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-950/40 text-emerald-300 border border-emerald-800/40 text-xs font-semibold"
                  title={`Acknowledged at ${formatDateTime(incident.acknowledgedAt)}`}
                >
                  <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" />
                  Acknowledged
                </span>
              ) : (
                incident.status !== 'RESOLVED' && incident.status !== 'CLOSED' && (
                  <button
                    type="button"
                    onClick={handleAcknowledge}
                    disabled={acknowledging}
                    className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-950/60 hover:bg-emerald-900/60 text-emerald-300 border border-emerald-800/50 text-xs font-semibold transition-colors disabled:opacity-50"
                  >
                    <CheckCircle2 className="w-3.5 h-3.5 text-emerald-400" />
                    {acknowledging ? 'Acknowledging...' : 'Acknowledge'}
                  </button>
                )
              )}
              <button
                onClick={() => handleDownload('pdf')}
                disabled={downloadingFormat !== null}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-purple-950/60 hover:bg-purple-900/60 text-purple-300 border border-purple-800/40 text-xs font-semibold transition-colors disabled:opacity-50"
                title="Export OpenPDF Dossier"
              >
                <FileText className="w-3.5 h-3.5 text-purple-400" />
                {downloadingFormat === 'pdf' ? 'Generating PDF...' : 'PDF Dossier'}
              </button>

              <button
                onClick={() => handleDownload('csv')}
                disabled={downloadingFormat !== null}
                className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-gray-900 hover:bg-gray-800 text-gray-300 border border-gray-800 text-xs font-semibold transition-colors disabled:opacity-50"
                title="Export CSV"
              >
                <Download className="w-3.5 h-3.5 text-gray-400" />
                {downloadingFormat === 'csv' ? 'Exporting CSV...' : 'CSV'}
              </button>
            </>
          )}
        </div>
      </div>

      <div className="p-6 rounded-lg bg-gray-900 border border-gray-800 space-y-4">
        <div className="flex items-center gap-3">
          <PriorityBadge priority={incident.priority} />
          <span className="font-mono text-sm text-gray-300 font-bold">{incident.code}</span>
          <StatusBadge status={incident.status} />
        </div>

        <h1 className="text-lg font-bold text-gray-100">{incident.title}</h1>
        <p className="text-xs text-gray-300 leading-relaxed">{incident.description}</p>

        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 pt-4 border-t border-gray-800 text-xs">
          <div>
            <span className="text-gray-500 block">Category</span>
            <span className="text-gray-200 font-mono text-[11px]">{incident.category}</span>
          </div>
          <div>
            <span className="text-gray-500 block">Assignee</span>
            <span className="text-gray-200 font-medium">
              {incident.assignee?.fullName || 'Unassigned'}
            </span>
          </div>
          <div>
            <span className="text-gray-500 block">Created At</span>
            <span className="text-gray-300">{formatDateTime(incident.createdAt)}</span>
          </div>
          <div>
            <span className="text-gray-500 block">SLA Target Due</span>
            <span className="text-gray-300">{formatDateTime(incident.slaDueAt)}</span>
          </div>
          {incident.assetId && (
            <div className="sm:col-span-2">
              <span className="text-gray-500 block">Affected Asset</span>
              <Link
                to={`${ROUTES.ASSETS}?q=${encodeURIComponent(incident.assetId)}`}
                className="text-purple-400 hover:text-purple-300 font-mono text-[11px] underline"
              >
                {incident.assetId} &rarr;
              </Link>
            </div>
          )}
        </div>
      </div>

      {/* Guided Incident Response Playbook Checklist */}
      <PlaybookChecklist
        incidentId={incident.id}
        canExecute={canExecutePlaybook}
        onStepExecuted={() => refetchTimeline()}
      />

      {/* Why this analyst explanation */}
      {incident.assignmentExplanation && (
        <div className="p-4 rounded-lg bg-gray-900 border border-gray-800">
          <h3 className="text-xs font-semibold text-gray-200 mb-2">
            Why this analyst? (100-Point Scoring Algorithm)
          </h3>
          <div className="space-y-2">
            {incident.assignmentExplanation.candidates.map((cand: any) => (
              <div
                key={cand.userId}
                className="p-2.5 rounded bg-gray-950 border border-gray-800 flex items-center justify-between text-xs"
              >
                <div>
                  <span className="font-medium text-gray-200">{cand.fullName}</span>
                  <div className="text-[10px] text-gray-500 mt-0.5">
                    Skill: {cand.skill}/40 | Queue: {cand.workload}/30 | History: {cand.history}/15 | Runway: {cand.runway}/15
                  </div>
                </div>
                <div className="text-right">
                  <span className="font-mono font-bold text-purple-400">{cand.total} pts</span>
                  {incident.assignmentExplanation?.winner === cand.userId && (
                    <span className="ml-2 text-[10px] bg-emerald-950 text-emerald-400 border border-emerald-800 px-1.5 py-0.5 rounded">
                      Selected
                    </span>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>
      )}

      {/* Audit Timeline */}
      <div className="p-4 rounded-lg bg-gray-900 border border-gray-800">
        <h3 className="text-xs font-semibold text-gray-200 mb-3">Audit Timeline</h3>
        <div className="space-y-2">
          {timeline?.map((evt) => (
            <div key={evt.id} className="p-2 text-xs border-l-2 border-purple-500 pl-3">
              <div className="flex justify-between text-[10px] text-gray-500">
                <span className="font-mono text-gray-400">{evt.type}</span>
                <span>{formatDateTime(evt.createdAt)}</span>
              </div>
              <div className="text-gray-300 mt-0.5">
                {evt.actorName || 'System'}: {JSON.stringify(evt.payload || {})}
              </div>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
};

export default IncidentDetails;
