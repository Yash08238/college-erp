interface LoadingStateProps {
  label?: string;
}

export function LoadingState({ label = "Loading…" }: LoadingStateProps) {
  return (
    <div
      role="status"
      aria-live="polite"
      className="flex items-center justify-center gap-3 px-4 py-10 text-sm text-slate-500"
    >
      <span
        className="h-4 w-4 animate-spin rounded-full border-2 border-slate-300 border-t-indigo-600"
        aria-hidden="true"
      />
      <span>{label}</span>
    </div>
  );
}

export function FullPageLoading({
  label = "Checking your session…",
}: LoadingStateProps) {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100">
      <LoadingState label={label} />
    </div>
  );
}
