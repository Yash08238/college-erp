/** Query-string, sort and debounce helpers shared by every list screen. */

import { useEffect, useState } from "react";

export const DEFAULT_PAGE_SIZE = 20;

export type ActiveFilter = "all" | "active" | "inactive";

export const ACTIVE_FILTER_OPTIONS: ReadonlyArray<{
  value: ActiveFilter;
  label: string;
}> = [
  { value: "all", label: "All statuses" },
  { value: "active", label: "Active only" },
  { value: "inactive", label: "Inactive only" },
];

export function toActiveFilter(value: string): ActiveFilter {
  if (value === "active" || value === "inactive") {
    return value;
  }
  return "all";
}

/** `undefined` means "do not send the filter at all". */
export function activeToParam(filter: ActiveFilter): boolean | undefined {
  if (filter === "active") {
    return true;
  }
  if (filter === "inactive") {
    return false;
  }
  return undefined;
}

export type QueryValue = string | number | boolean | undefined;

/** Builds `?a=1&b=two`; undefined and empty strings are dropped. */
export function buildQuery(params: Record<string, QueryValue>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value === undefined || value === "") {
      continue;
    }
    search.set(key, String(value));
  }
  const query = search.toString();
  return query.length > 0 ? `?${query}` : "";
}

export interface SortState {
  field: string | null;
  direction: "asc" | "desc";
}

/** Parses the backend `field:asc;other:desc` syntax (first segment only). */
export function parseSort(sort: string): SortState {
  const [field, direction] = sort.split(":");
  if (field === undefined || field === "") {
    return { field: null, direction: "asc" };
  }
  return { field, direction: direction === "desc" ? "desc" : "asc" };
}

/** Clicking a header toggles asc -> desc on the same field, otherwise starts at asc. */
export function nextSort(current: string, field: string): string {
  const parsed = parseSort(current);
  if (parsed.field === field) {
    return `${field}:${parsed.direction === "asc" ? "desc" : "asc"}`;
  }
  return `${field}:asc`;
}

export function useDebouncedValue<T>(value: T, delayMs: number): T {
  const [debounced, setDebounced] = useState(value);

  useEffect(() => {
    const timer = window.setTimeout(() => setDebounced(value), delayMs);
    return () => window.clearTimeout(timer);
  }, [value, delayMs]);

  return debounced;
}
