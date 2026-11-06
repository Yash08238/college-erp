/**
 * List state for one paginated resource: page, debounced search, status filter,
 * sort and parent filters. Pages only supply the fetcher.
 */

import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { PagePayload } from "../api/types";
import { DEFAULT_PAGE_SIZE, nextSort, useDebouncedValue } from "./query";
import type { ActiveFilter } from "./query";

export interface ResourceQuery {
  page: number;
  size: number;
  search: string;
  active: ActiveFilter;
  sort: string;
  filters: Record<string, string>;
}

export interface ResourceList<T> {
  data: PagePayload<T> | null;
  loading: boolean;
  error: ApiRequestError | null;
  query: ResourceQuery;
  /** Raw (not yet debounced) search text bound to the input. */
  searchText: string;
  setSearch: (value: string) => void;
  setActive: (value: ActiveFilter) => void;
  setPage: (page: number) => void;
  setSort: (field: string) => void;
  setFilter: (key: string, value: string) => void;
  reload: () => void;
}

export interface ResourceListOptions {
  size?: number;
  sort?: string;
  filters?: Record<string, string>;
  debounceMs?: number;
}

export function useResourceList<T>(
  fetcher: (query: ResourceQuery) => Promise<PagePayload<T>>,
  options: ResourceListOptions = {},
): ResourceList<T> {
  const pageSize = options.size ?? DEFAULT_PAGE_SIZE;
  const debounceMs = options.debounceMs ?? 350;

  const [page, setPageState] = useState(0);
  const [searchText, setSearchText] = useState("");
  const [active, setActiveState] = useState<ActiveFilter>("all");
  const [sort, setSortState] = useState(options.sort ?? "");
  const [filters, setFilters] = useState<Record<string, string>>(
    options.filters ?? {},
  );
  const [reloadToken, setReloadToken] = useState(0);

  const [data, setData] = useState<PagePayload<T> | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<ApiRequestError | null>(null);

  const debouncedSearch = useDebouncedValue(searchText, debounceMs);

  const fetcherRef = useRef(fetcher);
  useEffect(() => {
    fetcherRef.current = fetcher;
  }, [fetcher]);

  const query = useMemo<ResourceQuery>(
    () => ({
      page,
      size: pageSize,
      search: debouncedSearch,
      active,
      sort,
      filters,
    }),
    [page, pageSize, debouncedSearch, active, sort, filters],
  );

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);

    fetcherRef
      .current(query)
      .then((result) => {
        if (cancelled) {
          return;
        }
        setData(result);
        // A delete/status change can empty the last page; step back instead of
        // leaving the operator on a page that no longer exists.
        if (
          result.content.length === 0 &&
          result.totalPages > 0 &&
          query.page >= result.totalPages
        ) {
          setPageState(Math.max(0, result.totalPages - 1));
        }
      })
      .catch((cause: unknown) => {
        if (cancelled) {
          return;
        }
        setError(toApiRequestError(cause));
        setData(null);
      })
      .finally(() => {
        if (!cancelled) {
          setLoading(false);
        }
      });

    return () => {
      cancelled = true;
    };
  }, [query, reloadToken]);

  const setSearch = useCallback((value: string) => {
    setSearchText(value);
    setPageState(0);
  }, []);

  const setActive = useCallback((value: ActiveFilter) => {
    setActiveState(value);
    setPageState(0);
  }, []);

  const setSort = useCallback((field: string) => {
    setSortState((current) => nextSort(current, field));
    setPageState(0);
  }, []);

  const setFilter = useCallback((key: string, value: string) => {
    setFilters((current) => {
      if (current[key] === value) {
        return current;
      }
      return { ...current, [key]: value };
    });
    setPageState(0);
  }, []);

  const reload = useCallback(() => {
    setReloadToken((token) => token + 1);
  }, []);

  return {
    data,
    loading,
    error,
    query,
    searchText,
    setSearch,
    setActive,
    setPage: setPageState,
    setSort,
    setFilter,
    reload,
  };
}
