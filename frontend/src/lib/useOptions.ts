/** Loads a dropdown source once per mount (first page of active records only). */

import { useCallback, useEffect, useRef, useState } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";

export interface SelectOption {
  value: string;
  label: string;
}

export interface OptionsState {
  options: SelectOption[];
  loading: boolean;
  error: ApiRequestError | null;
  reload: () => void;
}

export function useOptions(
  loader: () => Promise<SelectOption[]>,
): OptionsState {
  const loaderRef = useRef(loader);
  loaderRef.current = loader;

  const [options, setOptions] = useState<SelectOption[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiRequestError | null>(null);
  const [reloadToken, setReloadToken] = useState(0);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    loaderRef
      .current()
      .then((items) => {
        if (!cancelled) {
          setOptions(items);
        }
      })
      .catch((cause: unknown) => {
        if (!cancelled) {
          setOptions([]);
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
  }, [reloadToken]);

  const reload = useCallback(() => {
    setReloadToken((token) => token + 1);
  }, []);

  return { options, loading, error, reload };
}
