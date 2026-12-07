import React from 'react';

interface RiskSkeletonProps {
  rows?: number;
}

export const RiskSkeleton: React.FC<RiskSkeletonProps> = ({ rows = 4 }) => {
  return (
    <div className="space-y-6 animate-pulse">
      {/* Header skeleton */}
      <div className="rounded-2xl bg-[#1a1435]/60 border border-purple-900/20 p-7 h-40" />

      {/* Top cards row */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <div className="lg:col-span-2 h-56 rounded-xl bg-gray-900/60 border border-gray-800" />
        <div className="lg:col-span-1 h-56 rounded-xl bg-gray-900/60 border border-gray-800" />
      </div>

      {/* Factor cards */}
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-4">
        {Array.from({ length: rows }).map((_, i) => (
          <div key={i} className="h-56 rounded-xl bg-gray-900/60 border border-gray-800" />
        ))}
      </div>

      {/* Charts */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <div className="rounded-xl bg-gray-900/60 border border-gray-800 h-80" />
        <div className="rounded-xl bg-gray-900/60 border border-gray-800 h-80" />
      </div>
    </div>
  );
};
