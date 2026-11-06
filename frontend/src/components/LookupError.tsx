import type { ApiRequestError } from "../api/client";
import { ErrorBanner } from "./ErrorBanner";

export interface LookupSource {
  label: string;
  error: ApiRequestError | null;
  reload: () => void;
}

/** One banner for every dropdown source that failed to load on this page. */
export function LookupError({
  sources,
}: {
  sources: ReadonlyArray<LookupSource>;
}) {
  const failed = sources.filter((source) => source.error !== null);
  if (failed.length === 0) {
    return null;
  }

  const labels = failed.map((source) => source.label).join(", ");
  const firstMessage = failed[0].error?.message ?? "";

  return (
    <div className="px-4 pt-3">
      <ErrorBanner
        message={`Could not load ${labels}. ${firstMessage}`.trim()}
        onRetry={() => {
          failed.forEach((source) => source.reload());
        }}
      />
    </div>
  );
}
