import type { ReactNode } from "react";
import { parseSort } from "../lib/query";

export interface Column<T> {
  key: string;
  header: string;
  /** Backend sortable field, when the column can be sorted. */
  sortField?: string | undefined;
  render: (row: T) => ReactNode;
  className?: string | undefined;
}

interface DataTableProps<T> {
  caption: string;
  columns: ReadonlyArray<Column<T>>;
  rows: ReadonlyArray<T>;
  getRowKey: (row: T) => string | number;
  sort: string;
  onSort?: ((field: string) => void) | undefined;
  loading: boolean;
  skeletonRowCount?: number;
}

export function DataTable<T>({
  caption,
  columns,
  rows,
  getRowKey,
  sort,
  onSort,
  loading,
  skeletonRowCount = 5,
}: DataTableProps<T>) {
  const sortState = parseSort(sort);

  return (
    <div className="overflow-x-auto">
      <table className="min-w-full divide-y divide-slate-200 text-sm">
        <caption className="sr-only">{caption}</caption>
        <thead className="bg-slate-50">
          <tr>
            {columns.map((column) => {
              const sortField = column.sortField;
              const isSorted =
                sortField !== undefined && sortState.field === sortField;
              const ariaSort = !isSorted
                ? "none"
                : sortState.direction === "asc"
                  ? "ascending"
                  : "descending";

              return (
                <th
                  key={column.key}
                  scope="col"
                  aria-sort={sortField === undefined ? undefined : ariaSort}
                  className={`whitespace-nowrap px-4 py-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500 ${column.className ?? ""}`}
                >
                  {sortField !== undefined && onSort !== undefined ? (
                    <button
                      type="button"
                      onClick={() => onSort(sortField)}
                      className="inline-flex items-center gap-1 hover:text-slate-800"
                    >
                      <span>{column.header}</span>
                      <span aria-hidden="true">
                        {isSorted
                          ? sortState.direction === "asc"
                            ? "↑"
                            : "↓"
                          : "↕"}
                      </span>
                    </button>
                  ) : (
                    column.header
                  )}
                </th>
              );
            })}
          </tr>
        </thead>
        <tbody className="divide-y divide-slate-100 bg-white">
          {loading
            ? Array.from({ length: skeletonRowCount }, (_, index) => (
                <tr key={`skeleton-${String(index)}`}>
                  {columns.map((column) => (
                    <td key={column.key} className="px-4 py-3">
                      <span className="block h-4 w-full max-w-[12rem] animate-pulse rounded bg-slate-200" />
                    </td>
                  ))}
                </tr>
              ))
            : rows.map((row) => (
                <tr key={getRowKey(row)} className="hover:bg-slate-50">
                  {columns.map((column) => (
                    <td
                      key={column.key}
                      className={`px-4 py-3 align-top text-slate-700 ${column.className ?? ""}`}
                    >
                      {column.render(row)}
                    </td>
                  ))}
                </tr>
              ))}
        </tbody>
      </table>
    </div>
  );
}
