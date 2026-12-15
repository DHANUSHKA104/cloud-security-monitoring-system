import { Priority, IncidentStatus, SlaState } from '@/types';

export const APP_NAME = 'CloudSec Incident Monitor';
export const POLL_INTERVAL_MS = 5000;
export const PAGE_SIZE = 20;

export const PRIORITY_COLORS: Record<Priority, { bg: string; text: string; border: string }> = {
  P1: {
    bg: 'var(--color-priority-p1-subtle)',
    text: 'var(--color-priority-p1)',
    border: 'var(--color-priority-p1)',
  },
  P2: {
    bg: 'var(--color-priority-p2-subtle)',
    text: 'var(--color-priority-p2)',
    border: 'var(--color-priority-p2)',
  },
  P3: {
    bg: 'var(--color-priority-p3-subtle)',
    text: 'var(--color-priority-p3)',
    border: 'var(--color-priority-p3)',
  },
  P4: {
    bg: 'var(--color-priority-p4-subtle)',
    text: 'var(--color-priority-p4)',
    border: 'var(--color-priority-p4)',
  },
};

export const STATUS_COLORS: Record<IncidentStatus, { bg: string; text: string }> = {
  OPEN: { bg: 'rgba(59, 130, 246, 0.15)', text: 'var(--color-status-open-text)' },
  TRIAGED: { bg: 'rgba(245, 158, 11, 0.15)', text: 'var(--color-status-triaged-text)' },
  IN_PROGRESS: { bg: 'rgba(168, 85, 247, 0.15)', text: 'var(--color-status-progress-text)' },
  RESOLVED: { bg: 'rgba(16, 185, 129, 0.15)', text: 'var(--color-status-resolved-text)' },
  CLOSED: { bg: 'rgba(107, 114, 128, 0.15)', text: 'var(--color-status-closed-text)' },
};

export const SLA_STATE_COLORS: Record<SlaState, { bg: string; text: string }> = {
  ON_TRACK: { bg: 'rgba(16, 185, 129, 0.15)', text: 'var(--color-sla-ontrack-text)' },
  AT_RISK: { bg: 'rgba(245, 158, 11, 0.15)', text: 'var(--color-sla-atrisk-text)' },
  BREACHED: { bg: 'rgba(239, 68, 68, 0.15)', text: 'var(--color-sla-breached-text)' },
  RESOLVED_IN_SLA: { bg: 'rgba(16, 185, 129, 0.15)', text: 'var(--color-sla-ontrack-text)' },
  RESOLVED_LATE: { bg: 'rgba(239, 68, 68, 0.15)', text: 'var(--color-sla-breached-text)' },
};
