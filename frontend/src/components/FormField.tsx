/**
 * Labelled form controls. Every control keeps its label tied to its input and
 * wires `aria-invalid` / `aria-describedby` to the visible error or hint.
 */

import type { ReactNode } from "react";

interface FieldShellProps {
  id: string;
  label: string;
  error?: string | undefined;
  hint?: string | undefined;
  required?: boolean;
  className?: string | undefined;
}

function describedBy(
  id: string,
  error?: string,
  hint?: string,
): string | undefined {
  if (error !== undefined) {
    return `${id}-error`;
  }
  if (hint !== undefined) {
    return `${id}-hint`;
  }
  return undefined;
}

function controlClasses(invalid: boolean): string {
  const base =
    "w-full rounded-md border bg-white px-3 py-2 text-sm text-slate-900 shadow-sm placeholder:text-slate-400 focus:outline-none focus-visible:ring-2 disabled:cursor-not-allowed disabled:bg-slate-100";
  return invalid
    ? `${base} border-rose-400 focus-visible:ring-rose-500`
    : `${base} border-slate-300 focus-visible:ring-indigo-500`;
}

export function FormField({
  id,
  label,
  error,
  hint,
  required = false,
  className,
  children,
}: FieldShellProps & { children: ReactNode }) {
  return (
    <div className={`flex flex-col gap-1 ${className ?? ""}`}>
      <label htmlFor={id} className="text-sm font-medium text-slate-700">
        {label}
        {required ? (
          <span className="ml-1 text-rose-600" aria-hidden="true">
            *
          </span>
        ) : null}
      </label>
      {children}
      {error !== undefined ? (
        <p
          id={`${id}-error`}
          role="alert"
          className="text-xs font-medium text-rose-600"
        >
          {error}
        </p>
      ) : hint !== undefined ? (
        <p id={`${id}-hint`} className="text-xs text-slate-500">
          {hint}
        </p>
      ) : null}
    </div>
  );
}

interface TextFieldProps extends FieldShellProps {
  value: string;
  onChange: (value: string) => void;
  type?: "text" | "email" | "password" | "date" | "time";
  placeholder?: string;
  autoComplete?: string;
  disabled?: boolean;
}

export function TextField({
  value,
  onChange,
  type = "text",
  placeholder,
  autoComplete,
  disabled = false,
  ...shell
}: TextFieldProps) {
  return (
    <FormField {...shell}>
      <input
        id={shell.id}
        type={type}
        value={value}
        placeholder={placeholder}
        autoComplete={autoComplete}
        disabled={disabled}
        aria-invalid={shell.error !== undefined}
        aria-describedby={describedBy(shell.id, shell.error, shell.hint)}
        onChange={(event) => onChange(event.target.value)}
        className={controlClasses(shell.error !== undefined)}
      />
    </FormField>
  );
}

interface NumberFieldProps extends FieldShellProps {
  value: string;
  onChange: (value: string) => void;
  min?: number;
  max?: number;
  step?: number;
  placeholder?: string;
  disabled?: boolean;
}

export function NumberField({
  value,
  onChange,
  min,
  max,
  step,
  placeholder,
  disabled = false,
  ...shell
}: NumberFieldProps) {
  return (
    <FormField {...shell}>
      <input
        id={shell.id}
        type="number"
        inputMode="numeric"
        value={value}
        min={min}
        max={max}
        step={step}
        placeholder={placeholder}
        disabled={disabled}
        aria-invalid={shell.error !== undefined}
        aria-describedby={describedBy(shell.id, shell.error, shell.hint)}
        onChange={(event) => onChange(event.target.value)}
        className={controlClasses(shell.error !== undefined)}
      />
    </FormField>
  );
}

interface SelectFieldProps extends FieldShellProps {
  value: string;
  onChange: (value: string) => void;
  options: ReadonlyArray<{ value: string; label: string }>;
  placeholder?: string;
  disabled?: boolean;
}

export function SelectField({
  value,
  onChange,
  options,
  placeholder,
  disabled = false,
  ...shell
}: SelectFieldProps) {
  return (
    <FormField {...shell}>
      <select
        id={shell.id}
        value={value}
        disabled={disabled}
        aria-invalid={shell.error !== undefined}
        aria-describedby={describedBy(shell.id, shell.error, shell.hint)}
        onChange={(event) => onChange(event.target.value)}
        className={controlClasses(shell.error !== undefined)}
      >
        {placeholder !== undefined ? (
          <option value="">{placeholder}</option>
        ) : null}
        {options.map((option) => (
          <option key={option.value} value={option.value}>
            {option.label}
          </option>
        ))}
      </select>
    </FormField>
  );
}

interface TextareaFieldProps extends FieldShellProps {
  value: string;
  onChange: (value: string) => void;
  rows?: number;
  placeholder?: string;
}

export function TextareaField({
  value,
  onChange,
  rows = 3,
  placeholder,
  ...shell
}: TextareaFieldProps) {
  return (
    <FormField {...shell}>
      <textarea
        id={shell.id}
        value={value}
        rows={rows}
        placeholder={placeholder}
        aria-invalid={shell.error !== undefined}
        aria-describedby={describedBy(shell.id, shell.error, shell.hint)}
        onChange={(event) => onChange(event.target.value)}
        className={controlClasses(shell.error !== undefined)}
      />
    </FormField>
  );
}

interface CheckboxFieldProps {
  id: string;
  label: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
  hint?: string;
}

export function CheckboxField({
  id,
  label,
  checked,
  onChange,
  hint,
}: CheckboxFieldProps) {
  return (
    <div className="flex items-start gap-3">
      <input
        id={id}
        type="checkbox"
        checked={checked}
        aria-describedby={hint !== undefined ? `${id}-hint` : undefined}
        onChange={(event) => onChange(event.target.checked)}
        className="mt-0.5 h-4 w-4 rounded border-slate-300 text-indigo-600 focus-visible:ring-indigo-500"
      />
      <div className="flex flex-col gap-0.5">
        <label htmlFor={id} className="text-sm font-medium text-slate-700">
          {label}
        </label>
        {hint !== undefined ? (
          <p id={`${id}-hint`} className="text-xs text-slate-500">
            {hint}
          </p>
        ) : null}
      </div>
    </div>
  );
}
