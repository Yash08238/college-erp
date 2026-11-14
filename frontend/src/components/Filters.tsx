/** Shared list filters: debounced search, status filter, parent-entity dropdown. */

import type { ReactNode } from "react";
import { ACTIVE_FILTER_OPTIONS, toActiveFilter } from "../lib/query";
import type { ActiveFilter } from "../lib/query";

const filterControlClasses =
  "rounded-md border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 shadow-sm focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500";

function FilterField({
  id,
  label,
  children,
}: {
  id: string;
  label: string;
  children: ReactNode;
}) {
  return (
    <div className="flex flex-col gap-1">
      <label
        htmlFor={id}
        className="text-xs font-semibold uppercase tracking-wide text-slate-500"
      >
        {label}
      </label>
      {children}
    </div>
  );
}

interface SearchInputProps {
  id: string;
  value: string;
  onChange: (value: string) => void;
  placeholder?: string;
  label?: string;
  disabled?: boolean;
}

export function SearchInput({
  id,
  value,
  onChange,
  placeholder = "Search…",
  label = "Search",
  disabled = false,
}: SearchInputProps) {
  return (
    <FilterField id={id} label={label}>
      <input
        id={id}
        type="search"
        value={value}
        placeholder={placeholder}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
        className={`${filterControlClasses} w-full sm:w-64`}
      />
    </FilterField>
  );
}

interface ActiveFilterSelectProps {
  id: string;
  value: ActiveFilter;
  onChange: (value: ActiveFilter) => void;
  label?: string;
}

export function ActiveFilterSelect({
  id,
  value,
  onChange,
  label = "Status",
}: ActiveFilterSelectProps) {
  return (
    <FilterField id={id} label={label}>
      <select
        id={id}
        value={value}
        onChange={(event) => onChange(toActiveFilter(event.target.value))}
        className={filterControlClasses}
      >
        {ACTIVE_FILTER_OPTIONS.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
    </FilterField>
  );
}

interface ParentFilterProps {
  id: string;
  label: string;
  allLabel: string;
  value: string;
  options: ReadonlyArray<{ value: string; label: string }>;
  onChange: (value: string) => void;
  disabled?: boolean;
}

export function ParentFilter({
  id,
  label,
  allLabel,
  value,
  options,
  onChange,
  disabled = false,
}: ParentFilterProps) {
  return (
    <FilterField id={id} label={label}>
      <select
        id={id}
        value={value}
        disabled={disabled}
        onChange={(event) => onChange(event.target.value)}
        className={filterControlClasses}
      >
        <option value="">{allLabel}</option>
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
    </FilterField>
  );
}

interface DateFilterProps {
  id: string;
  label: string;
  /** ISO date (`2026-11-09`); empty means "no bound". */
  value: string;
  onChange: (value: string) => void;
}

export function DateFilter({ id, label, value, onChange }: DateFilterProps) {
  return (
    <FilterField id={id} label={label}>
      <input
        id={id}
        type="date"
        value={value}
        onChange={(event) => onChange(event.target.value)}
        className={filterControlClasses}
      />
    </FilterField>
  );
}
