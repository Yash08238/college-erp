/**
 * Single-shot async load for detail screens. `resourceKey` identifies what is
 * being loaded, so navigating from one record to another refetches instead of
 * showing the previous record while the new one arrives.
 */

import { useCallback, useEffect, useRef, useState } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";

export interface AsyncResource<T> {
  data: T | null;
  loading: boolean;
  error: ApiRequestError | null;
  reload: () => void;
}

export function useAsyncResource<T>(
  loader: () => Promise<T>,
  resourceKey: string,
): AsyncResource<T> {
  const loaderRef = useRef(loader);
  loaderRef.current = loader;

  const [data, setData] = useState<T | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiRequestError | null>(null);
  const [reloadToken, setReloadToken] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    loaderRef
      .current()
      .then((result) => {
        if (!cancelled) {
          setData(result);
        }
      })
      .catch((cause: unknown) => {
        if (!cancelled) {
          setData(null);
          setError(toApiRequestError(cause));
        }
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [reloadToken, resourceKey]);

  const reload = useCallback(() => {
    setReloadToken((token) => token + 1);
  }, []);

  return { data, loading, error, reload };
}
