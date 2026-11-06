/** Pending/error state for a single submit action (create, update, delete, toggle). */

import { useCallback, useState } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";

export interface SubmitState {
  pending: boolean;
  error: string | null;
  /** Runs the action; returns true on success and never throws. */
  run: (
    action: () => Promise<void>,
    onError?: (error: ApiRequestError) => void,
  ) => Promise<boolean>;
  clearError: () => void;
}

export function useSubmit(): SubmitState {
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const run = useCallback(
    async (
      action: () => Promise<void>,
      onError?: (apiError: ApiRequestError) => void,
    ): Promise<boolean> => {
      setPending(true);
      setError(null);
      try {
        await action();
        return true;
      } catch (cause) {
        const apiError = toApiRequestError(cause);
        setError(apiError.message);
        if (onError !== undefined) {
          onError(apiError);
        }
        return false;
      } finally {
        setPending(false);
      }
    },
    [],
  );

  const clearError = useCallback(() => setError(null), []);

  return { pending, error, run, clearError };
}
