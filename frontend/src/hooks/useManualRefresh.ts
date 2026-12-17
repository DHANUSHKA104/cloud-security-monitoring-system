import { useCallback, useEffect, useRef, useState } from 'react';

const MIN_SPIN_MS = 450;

/**
 * Wraps an async fetch callback for manual refresh buttons so clicking gives
 * visible spin feedback without flickering during background 5s polling.
 */
export function useManualRefresh(refreshFn: () => Promise<unknown> | void) {
  const [refreshing, setRefreshing] = useState(false);
  const mountedRef = useRef(true);

  useEffect(() => {
    mountedRef.current = true;
    return () => {
      mountedRef.current = false;
    };
  }, []);

  const triggerRefresh = useCallback(async () => {
    if (refreshing) return;
    setRefreshing(true);
    try {
      await Promise.all([
        Promise.resolve(refreshFn()),
        new Promise((resolve) => setTimeout(resolve, MIN_SPIN_MS)),
      ]);
    } finally {
      if (mountedRef.current) {
        setRefreshing(false);
      }
    }
  }, [refreshFn, refreshing]);

  return { refreshing, triggerRefresh };
}
