import React from 'react';
import { Button } from '@/components/ui/Button';

interface RiskErrorStateProps {
  message: string;
  onRetry?: () => void;
}

export const RiskErrorState: React.FC<RiskErrorStateProps> = ({ message, onRetry }) => {
  return (
    <div className="flex flex-col items-center justify-center min-h-[400px] gap-6">
      <div className="p-5 rounded-full bg-red-950/30 border border-red-500/30">
        <svg
          className="w-10 h-10 text-red-400"
          fill="none"
          stroke="currentColor"
          viewBox="0 0 24 24"
        >
          <path
            strokeLinecap="round"
            strokeLinejoin="round"
            strokeWidth={1.5}
            d="M12 9v2m0 4h.01m-6.938 4h13.856c1.54 0 2.502-1.667 1.732-3L13.732 4c-.77-1.333-2.694-1.333-3.464 0L3.34 16c-.77 1.333.192 3 1.732 3z"
          />
        </svg>
      </div>
      <div className="text-center space-y-2">
        <h3 className="text-base font-semibold text-gray-200">Risk Engine Unreachable</h3>
        <p className="text-sm text-gray-400 max-w-sm">
          Unable to retrieve the risk assessment from the backend.
        </p>
        <p className="text-xs text-red-400 font-mono bg-red-950/20 px-3 py-1.5 rounded border border-red-900/40 mt-2 max-w-sm break-all">
          {message}
        </p>
      </div>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry}>
          <svg className="w-3.5 h-3.5 mr-1.5" fill="none" stroke="currentColor" viewBox="0 0 24 24">
            <path strokeLinecap="round" strokeLinejoin="round" strokeWidth={2} d="M4 4v5h.582m15.356 2A8.001 8.001 0 004.582 9m0 0H9m11 11v-5h-.581m0 0a8.003 8.003 0 01-15.357-2m15.357 2H15" />
          </svg>
          Retry
        </Button>
      )}
    </div>
  );
};
