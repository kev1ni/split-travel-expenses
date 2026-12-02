import { useCallback, useEffect, useState } from 'react';
import { isMockMode } from '../services/apiClient';
import { cardEventService } from '../services/cardEventService';
import { expenseService } from '../services/expenseService';
import { supportsNativeCollector } from '../utils/nativeCollector';

// New phone receipts are registered by the server even when the web app is closed.
export function useLiveTripData(tripId, load, { hasPendingReceipts, waitForRefresh = false } = {}) {
  const [result, setResult] = useState(null);
  const [request, setRequest] = useState(null);
  const activeRequest = request?.tripId === tripId ? request : null;
  const autoRefresh = supportsNativeCollector() && !isMockMode();
  const shouldLoad = autoRefresh || !waitForRefresh || Boolean(activeRequest);
  const refresh = useCallback(() => setRequest({ tripId }), [tripId]);

  useEffect(() => {
    if (!tripId || !shouldLoad) return;
    const controller = new AbortController();
    const { signal } = controller;
    let busy = false;
    let firstSync = true;
    let cursor = null;
    let retryAfter = 0;
    let data;
    let revision;

    async function update() {
      if (busy || signal.aborted) return;
      busy = true;
      try {
        if (!autoRefresh) {
          // A browser imports pending card receipts only when the user requests them.
          if (waitForRefresh && !isMockMode()) {
            do {
              const { next_cursor } = await cardEventService.sync(tripId, cursor, signal);
              cursor = next_cursor;
            } while (cursor && !signal.aborted);
          }
          if (!signal.aborted) data = await load(tripId, signal);
          if (!signal.aborted) setResult({ tripId, request: activeRequest, data });
          return;
        }
        // A trip detail includes balances, splits and settlements. Only reread it
        // when expenses change. The inbox itself is already a lightweight read.
        const nextRevision = data && !hasPendingReceipts
          ? await expenseService.getRevision(tripId, signal) : null;
        if (!data || nextRevision === null || nextRevision !== revision) {
          data = await load(tripId, signal);
          revision = nextRevision;
        }
        if (signal.aborted) return;
        setResult({ tripId, request: activeRequest, data });
        if (Date.now() < retryAfter || !(firstSync || cursor || hasPendingReceipts?.(data))) return;
        retryAfter = Date.now() + 60000;
        const synced = await cardEventService.sync(tripId, cursor, signal);
        if (signal.aborted) return;
        firstSync = false;
        cursor = synced.next_cursor;
        if (cursor) retryAfter = 0;
        if (synced.registered_count > 0) {
          data = await load(tripId, signal);
          if (!signal.aborted) setResult({ tripId, request: activeRequest, data });
        }
      } catch (err) {
        if ([401, 403].includes(err.status)) data = null;
        if (!signal.aborted) setResult(previous => ({
          tripId,
          request: activeRequest,
          data: data === undefined && previous?.tripId === tripId ? previous.data : data,
          error: err.message,
        }));
      } finally {
        busy = false;
      }
    }
    update();
    const updateIfVisible = () => { if (!document.hidden) update(); };
    if (!autoRefresh) return () => controller.abort();

    const timer = window.setInterval(updateIfVisible, 10000);
    document.addEventListener('visibilitychange', updateIfVisible);
    return () => {
      controller.abort();
      window.clearInterval(timer);
      document.removeEventListener('visibilitychange', updateIfVisible);
    };
  }, [tripId, load, hasPendingReceipts, waitForRefresh, autoRefresh, shouldLoad, activeRequest]);

  const current = result?.tripId === tripId ? result : null;
  const isRefreshing = Boolean(tripId && shouldLoad && (!current || current.request !== activeRequest));
  return { data: current?.data, isLoading: isRefreshing && !current, isRefreshing, error: current?.error, refresh };
}
