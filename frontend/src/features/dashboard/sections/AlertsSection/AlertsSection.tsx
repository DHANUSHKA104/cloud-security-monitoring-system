import React from 'react';
import { Incident, IncidentEvent } from '@/types/models.types';
import { formatRelative, formatDuration } from '@/utils/formatters/dateFormatter';
import { PRIORITY_COLORS } from '@/constants/app.constants';
import { Link } from 'react-router-dom';
import { ROUTES } from '@/constants/routes.constants';

interface AlertsSectionProps {
  atRisk?: Incident[];
  feed?: IncidentEvent[];
  breachedCount?: number;
  atRiskCount?: number;
}

function formatActivityMessage(evt: IncidentEvent): { label: string; description: string } {
  const type = evt.type;
  const note = typeof evt.payload?.note === 'string' ? evt.payload.note : null;

  if (note) {
    return { label: type.replace(/_/g, ' '), description: note };
  }

  switch (type) {
    case 'SLA_BREACHED':
      return { label: 'SLA breached', description: 'Resolution deadline elapsed without closure' };
    case 'SLA_AT_RISK':
      return { label: 'SLA at risk', description: 'Approaching resolution deadline threshold' };
    case 'ESCALATED': {
      const level = Number(evt.payload?.level || 1);
      const target = level >= 2 ? 'Admin' : 'Team Lead';
      return { label: `Escalated to ${target}`, description: `Escalated to ${target} due to SLA progression` };
    }
    case 'INCIDENT_PRIORITY_ESCALATED':
      return { label: 'Priority escalated', description: 'Escalated to P2 after high-severity correlation' };
    case 'ACKNOWLEDGED':
      return { label: 'Incident acknowledged', description: 'Acknowledged by responder' };
    case 'AUTO_ASSIGN_SKIPPED':
      return { label: 'Unassigned', description: 'No active analysts on shift; awaiting manual assignment' };
    case 'INCIDENT_CREATED_FROM_SIEM_ALERT':
      return { label: 'Incident opened from SIEM alert', description: 'Created from correlated detection alert' };
    case 'STATUS_CHANGED':
      return { label: 'Status updated', description: 'Incident workflow status updated' };
    default:
      return {
        label: type.toLowerCase().replace(/_/g, ' '),
        description: `Recorded ${type.toLowerCase().replace(/_/g, ' ')}`,
      };
  }
}

export const AlertsSection: React.FC<AlertsSectionProps> = ({
  atRisk = [],
  feed = [],
  breachedCount,
  atRiskCount,
}) => {
  const derivedBreached = breachedCount ?? atRisk.filter((i) => i.slaState === 'BREACHED' || i.timeRemainingSeconds < 0).length;
  const derivedAtRisk = atRiskCount ?? atRisk.filter((i) => i.slaState !== 'BREACHED' && i.timeRemainingSeconds >= 0).length;

  return (
    <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
      {/* At-Risk SLA Incidents */}
      <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
        <div className="flex items-center justify-between mb-3 gap-2">
          <div>
            <h3 className="text-sm font-semibold text-gray-200">SLA Breach &amp; At-Risk Queue</h3>
            <p className="text-[11px] text-gray-400">Open incidents breached or inside the SLA at-risk window</p>
          </div>
          <div className="flex items-center gap-1.5 shrink-0">
            <span className="text-xs font-mono font-semibold px-2 py-0.5 rounded bg-red-950 text-red-400 border border-red-800">
              {derivedBreached} Breached
            </span>
            <span className="text-xs font-mono font-semibold px-2 py-0.5 rounded bg-amber-950 text-amber-400 border border-amber-800">
              {derivedAtRisk} At Risk
            </span>
          </div>
        </div>

        <div className="space-y-2 overflow-y-auto max-h-64 pr-1">
          {atRisk.length === 0 ? (
            <div className="p-4 text-center text-xs text-gray-500">
              All active incidents currently within SLA target
            </div>
          ) : (
            atRisk.map((inc) => {
              const isBreached = inc.slaState === 'BREACHED' || inc.timeRemainingSeconds < 0;
              return (
                <Link
                  key={inc.id}
                  to={ROUTES.INCIDENT_DETAILS(inc.id)}
                  className="block p-3 rounded bg-gray-950 hover:bg-gray-800/80 border border-gray-800 transition-colors"
                >
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2">
                      <span
                        className="text-[10px] font-bold px-1.5 py-0.5 rounded border"
                        style={{
                          backgroundColor: PRIORITY_COLORS[inc.priority].bg,
                          color: PRIORITY_COLORS[inc.priority].text,
                          borderColor: PRIORITY_COLORS[inc.priority].border,
                        }}
                      >
                        {inc.priority}
                      </span>
                      <span className="text-xs font-mono text-gray-300 font-medium">
                        {inc.code}
                      </span>
                      <span
                        className={`text-[10px] font-mono font-bold px-1.5 py-0.5 rounded border ${
                          isBreached
                            ? 'bg-red-950 text-red-400 border-red-800'
                            : 'bg-amber-950 text-amber-400 border-amber-800'
                        }`}
                      >
                        {isBreached ? 'BREACHED' : 'AT RISK'}
                      </span>
                    </div>
                    <span className={`text-xs font-mono font-semibold ${isBreached ? 'text-red-400' : 'text-amber-300'}`}>
                      {formatDuration(inc.timeRemainingSeconds)}
                    </span>
                  </div>
                  <div className="text-xs text-gray-300 mt-1 truncate">{inc.title}</div>
                  <div className="text-[11px] text-gray-500 mt-1 flex justify-between">
                    <span>Assignee: {inc.assignee?.fullName || 'Unassigned'}</span>
                    <span className="capitalize">{inc.status.toLowerCase().replace('_', ' ')}</span>
                  </div>
                </Link>
              );
            })
          )}
        </div>
      </div>

      {/* Live Event Feed */}
      <div className="p-4 rounded-lg bg-gray-900 border border-gray-800 shadow-sm flex flex-col">
        <div className="flex items-center justify-between mb-3">
          <div>
            <h3 className="text-sm font-semibold text-gray-200">Live Incident Activity Feed</h3>
            <p className="text-[11px] text-gray-400">Real-time audit log & status transitions</p>
          </div>
          <span className="w-2 h-2 rounded-full bg-emerald-500 animate-ping"></span>
        </div>

        <div className="space-y-2 overflow-y-auto max-h-64 pr-1">
          {feed.length === 0 ? (
            <div className="p-4 text-center text-xs text-gray-500">
              No recent security event log entries
            </div>
          ) : (
            feed.map((evt) => {
              const formatted = formatActivityMessage(evt);
              return (
                <div
                  key={evt.id}
                  className="p-2.5 rounded bg-gray-950 border border-gray-800/80 text-xs"
                >
                  <div className="flex justify-between items-center text-[10px] text-gray-500">
                    <span className="font-mono text-blue-400 font-medium">{formatted.label}</span>
                    <span>{formatRelative(evt.createdAt)}</span>
                  </div>
                  <div className="text-gray-300 mt-1">
                    <span className="font-medium text-gray-200">
                      {evt.actorName || 'System'}:
                    </span>{' '}
                    {formatted.description}
                  </div>
                </div>
              );
            })
          )}
        </div>
      </div>
    </div>
  );
};
