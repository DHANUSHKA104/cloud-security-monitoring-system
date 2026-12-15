import React, { useState, useEffect } from 'react';
import { Link } from 'react-router-dom';
import { apiClient } from '@/services/api/apiClient';
import { ArrowRight, ExternalLink, Zap, AlertTriangle } from 'lucide-react';

interface DbRule {
  id: string;
  code: string;
  name: string;
  ruleType: string;
  matchEventType: string | null;
  groupByField: string | null;
  mitreTechnique: string;
  severity: string;
  timeWindowSeconds: number;
  thresholdCount: number | null;
  enabled: boolean;
}

interface AlertSummaryItem {
  id: string;
  ruleCode: string;
  title: string;
  severity: string;
  status: string;
}

interface TechniqueRef {
  id: string;
  name: string;
  tactics: string;
  mitreUrl: string;
  defaultSeverity: string;
  description: string;
  sopSteps: string[];
}

const CURATED_TECHNIQUES: TechniqueRef[] = [
  {
    id: 'T1110',
    name: 'Brute Force (Password Guessing & Password Spray)',
    tactics: 'Credential Access',
    mitreUrl: 'https://attack.mitre.org/techniques/T1110/',
    defaultSeverity: 'MEDIUM',
    description: 'Adversaries repeatedly attempt authentication against SSH or HTTP login endpoints to discover valid credentials.',
    sopSteps: [
      'Filter SIEM Log Explorer by source IP and AUTH_LOGIN_FAILED within a 120s window.',
      'Confirm playbook step ACTION_AUTO_BLOCK_IP quarantined the external source IP.',
      'Audit whether any AUTH_LOGIN_SUCCESS immediately followed the burst.',
    ],
  },
  {
    id: 'T1078',
    name: 'Valid Accounts (Stolen Credentials)',
    tactics: 'Initial Access, Persistence, Privilege Escalation, Defense Evasion',
    mitreUrl: 'https://attack.mitre.org/techniques/T1078/',
    defaultSeverity: 'HIGH',
    description: 'Adversaries abuse compromised credentials to establish persistent legitimate-looking access across systems.',
    sopSteps: [
      'Inspect Alert Workbench forensic trail linking brute force to valid session sign-in.',
      'Revoke user refresh tokens and deactivate compromised user accounts immediately.',
      'Export the OpenPDF Investigation Dossier for incident handover.',
    ],
  },
  {
    id: 'T1548.003',
    name: 'Abuse Elevation Control Mechanism: Sudo and Sudo Caching',
    tactics: 'Privilege Escalation, Defense Evasion',
    mitreUrl: 'https://attack.mitre.org/techniques/T1548/003/',
    defaultSeverity: 'HIGH',
    description: 'Adversaries execute elevated commands via sudo after gaining shell access (detected in Sequence Stage 3 alongside T1078).',
    sopSteps: [
      'Inspect sudo command arguments inside Log Explorer raw JSON payload.',
      'Check Vulnerabilities module for CVE-2021-3156 (Baron Samedit) if sudo binary is unpatched.',
      'Verify unauthorized sudoers rules or persistent crontabs were not created.',
    ],
  },
  {
    id: 'T1190',
    name: 'Exploit Public-Facing Application (e.g. CVE-2024-6387)',
    tactics: 'Initial Access',
    mitreUrl: 'https://attack.mitre.org/techniques/T1190/',
    defaultSeverity: 'CRITICAL',
    description: 'Exploitation of unpatched internet-facing services such as OpenSSH or Nginx to achieve code execution.',
    sopSteps: [
      'Review POTENTIALLY_VULNERABLE findings in the NVD Vulnerability Scanner.',
      'Compare Debian package versions against vendor fixed_version backports (e.g. 1:8.9p1-3ubuntu0.10).',
      'Upgrade packages and verify agent sync transitions findings to PATCHED.',
    ],
  },
];

export const KnowledgeBase: React.FC = () => {
  const [rules, setRules] = useState<DbRule[]>([]);
  const [alerts, setAlerts] = useState<AlertSummaryItem[]>([]);

  useEffect(() => {
    Promise.all([
      apiClient.get<DbRule[]>('/api/detection-rules').catch(() => []),
      apiClient.get<{ content: AlertSummaryItem[] }>('/api/alerts?size=100').catch(() => ({ content: [] })),
    ]).then(([dbRules, alertPage]) => {
      setRules(dbRules || []);
      setAlerts(alertPage?.content || []);
    });
  }, []);

  const getMatchingRules = (techId: string) =>
    rules.filter((r) => (r.mitreTechnique || '').toUpperCase().includes(techId.toUpperCase()));

  const getActiveAlertsForRules = (ruleCodes: string[]) =>
    alerts.filter((a) => ruleCodes.includes(a.ruleCode) && a.status !== 'RESOLVED' && a.status !== 'CLOSED');

  const uniqueActiveCount = alerts.filter(
    (a) => a.status !== 'RESOLVED' && a.status !== 'CLOSED'
  ).length;

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4 border-b border-purple-900/20 pb-5">
        <div>
          <div className="flex items-center gap-3 flex-wrap">
            <h1 className="text-2xl font-bold text-white tracking-tight">Curated Threat Reference & Coverage Matrix</h1>
            <span className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-violet-950/80 text-violet-300 border border-violet-800/40">
              MITRE ATT&amp;CK® Mapped
            </span>
            <Link
              to="/alerts"
              className="px-2.5 py-0.5 text-xs font-semibold rounded-full bg-rose-950/80 text-rose-300 border border-rose-800/40 hover:bg-rose-900/80"
            >
              {uniqueActiveCount} Unique Active Alert{uniqueActiveCount === 1 ? '' : 's'}
            </Link>
          </div>
          <p className="text-sm text-slate-400 mt-1">
            Curated MITRE ATT&amp;CK® technique reference dynamically linked to live database detection rules and active SIEM alerts. Multi-stage rules (e.g. T1078, T1548.003) count under each covered technique.
          </p>
        </div>
      </div>

      {/* Coverage Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
        {CURATED_TECHNIQUES.map((tech) => {
          const matchedRules = getMatchingRules(tech.id);
          const matchedAlerts = getActiveAlertsForRules(matchedRules.map((r) => r.code));

          return (
            <div
              key={tech.id}
              className="p-5 rounded-2xl bg-[#0e0c1f] border border-purple-900/30 hover:border-purple-700/50 transition-all shadow-xl flex flex-col justify-between"
            >
              <div>
                <div className="flex items-center justify-between gap-2 mb-2">
                  <span className="px-2 py-0.5 rounded text-xs font-mono font-bold bg-violet-950 text-violet-300 border border-violet-800">
                    {tech.id}
                  </span>
                  <div className="flex items-center gap-2">
                    {matchedAlerts.length > 0 && (
                      <Link
                        to="/alerts"
                        className="inline-flex items-center gap-1 px-2 py-0.5 rounded text-xs font-bold bg-rose-950/80 text-rose-300 border border-rose-800 hover:bg-rose-900/80"
                      >
                        <AlertTriangle className="w-3 h-3" />
                        {matchedAlerts.length} Active Alert{matchedAlerts.length > 1 ? 's' : ''}
                      </Link>
                    )}
                    <span className="px-2 py-0.5 rounded text-xs font-bold bg-amber-950 text-amber-300 border border-amber-800">
                      {tech.defaultSeverity}
                    </span>
                  </div>
                </div>

                <h3 className="font-bold text-white text-base mt-2">{tech.name}</h3>
                <div className="text-xs text-purple-400 font-medium mt-0.5">Tactics: {tech.tactics}</div>

                <p className="text-xs text-slate-300 mt-2.5 leading-relaxed">{tech.description}</p>

                {/* Live DB Rules Box */}
                <div className="mt-4 p-3 rounded-xl bg-[#15122b] border border-purple-900/30 space-y-1.5">
                  <div className="text-xs font-bold text-slate-300 flex items-center gap-1.5">
                    <Zap className="w-3.5 h-3.5 text-amber-400" />
                    Database Detection Rules ({matchedRules.length})
                  </div>
                  {matchedRules.length === 0 ? (
                    <div className="text-xs text-slate-500">Covered by Vulnerability Scanner / Asset Package Sync</div>
                  ) : (
                    matchedRules.map((r) => (
                      <div key={r.id} className="text-xs text-slate-400 flex items-center justify-between gap-2">
                        <span className="font-mono text-purple-300">{r.code}</span>
                        <span className="text-[11px] text-slate-400 truncate">
                          {r.ruleType} ({r.thresholdCount ? `${r.thresholdCount} / ` : ''}{r.timeWindowSeconds}s)
                        </span>
                      </div>
                    ))
                  )}
                </div>

                <div className="mt-4 space-y-1.5">
                  <div className="text-xs font-semibold text-slate-400">Response SOP:</div>
                  {tech.sopSteps.map((step, idx) => (
                    <div key={idx} className="flex items-start gap-2 text-xs text-slate-300">
                      <span className="w-4 h-4 rounded-full bg-violet-950 text-violet-300 flex items-center justify-center shrink-0 text-[10px] font-bold mt-0.5">
                        {idx + 1}
                      </span>
                      <span>{step}</span>
                    </div>
                  ))}
                </div>
              </div>

              <div className="pt-4 mt-4 border-t border-purple-900/20 flex items-center justify-between">
                <a
                  href={tech.mitreUrl}
                  target="_blank"
                  rel="noreferrer"
                  className="text-xs text-purple-400 hover:text-purple-300 inline-flex items-center gap-1 font-medium"
                >
                  View on MITRE ATT&amp;CK® <ExternalLink className="w-3 h-3" />
                </a>
                <Link to="/alerts" className="text-xs text-slate-400 hover:text-white inline-flex items-center gap-1">
                  Inspect Alerts <ArrowRight className="w-3 h-3" />
                </Link>
              </div>
            </div>
          );
        })}
      </div>

      <div className="text-[11px] text-slate-500 text-center pt-2">
        MITRE ATT&amp;CK® is a registered trademark of The MITRE Corporation. Rule definitions and active alerts shown above are queried live from PostgreSQL.
      </div>
    </div>
  );
};
