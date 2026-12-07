import React, { useState, useEffect } from 'react';
import { SlaState, IncidentStatus } from '@/types/common.types';
import { SLA_STATE_COLORS } from '@/constants/app.constants';
import { formatDuration } from '@/utils/formatters/dateFormatter';

export const SlaTimer: React.FC<{
  timeRemainingSeconds: number;
  slaState: SlaState;
  status?: IncidentStatus;
}> = ({ timeRemainingSeconds: initialSeconds, slaState: initialSlaState, status }) => {
  const isCompleted =
    status === 'RESOLVED' ||
    status === 'CLOSED' ||
    initialSlaState === 'RESOLVED_IN_SLA' ||
    initialSlaState === 'RESOLVED_LATE';

  const [seconds, setSeconds] = useState<number>(initialSeconds ?? 0);

  useEffect(() => {
    setSeconds(initialSeconds ?? 0);
  }, [initialSeconds]);

  useEffect(() => {
    if (isCompleted) return;
    const timer = setInterval(() => {
      setSeconds((prev) => prev - 1);
    }, 1000);
    return () => clearInterval(timer);
  }, [isCompleted]);

  if (isCompleted) {
    const wasBreached = initialSlaState === 'BREACHED' || initialSlaState === 'RESOLVED_LATE';
    const finalState: SlaState = wasBreached ? 'RESOLVED_LATE' : 'RESOLVED_IN_SLA';
    const c = SLA_STATE_COLORS[finalState] || (wasBreached ? SLA_STATE_COLORS.BREACHED : SLA_STATE_COLORS.ON_TRACK);

    return (
      <span
        className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded font-mono text-xs font-semibold whitespace-nowrap"
        style={{ backgroundColor: c.bg, color: c.text }}
      >
        <span className="w-1.5 h-1.5 rounded-full bg-current"></span>
        {wasBreached ? 'SLA Breached' : 'SLA Met'}
      </span>
    );
  }

  if (isNaN(seconds)) {
    return <span className="text-xs text-gray-500 font-mono">--:--</span>;
  }

  const isBreached = seconds <= 0 || initialSlaState === 'BREACHED';
  const isAtRisk = (!isBreached && seconds < 300) || initialSlaState === 'AT_RISK';

  let currentSlaState: SlaState = initialSlaState;
  if (isBreached) {
    currentSlaState = 'BREACHED';
  } else if (isAtRisk) {
    currentSlaState = 'AT_RISK';
  }

  const c = SLA_STATE_COLORS[currentSlaState] || { bg: '#fee2e2', text: '#991b1b' };

  return (
    <span
      className="inline-flex items-center gap-1.5 px-2 py-0.5 rounded font-mono text-xs font-semibold whitespace-nowrap"
      style={{ backgroundColor: c.bg, color: c.text }}
    >
      <span className="w-1.5 h-1.5 rounded-full bg-current"></span>
      {seconds < 0 ? `+${formatDuration(Math.abs(seconds))} overdue` : formatDuration(seconds)}
    </span>
  );
};

