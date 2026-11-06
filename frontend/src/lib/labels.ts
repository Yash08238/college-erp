/** Display labels and formatting helpers. */

import type { AccountStatus, DegreeLevel, Role } from "../api/types";

export const ROLE_LABELS: Record<Role, string> = {
  SUPER_ADMIN: "Super admin",
  ADMISSION_OFFICER: "Admission officer",
  TIMETABLE_COORDINATOR: "Timetable coordinator",
  FACULTY: "Faculty",
  ACCOUNTS_STAFF: "Accounts staff",
  STUDENT: "Student",
};

export const ROLE_OPTIONS: ReadonlyArray<{ value: Role; label: string }> = (
  Object.keys(ROLE_LABELS) as Role[]
).map((role) => ({ value: role, label: ROLE_LABELS[role] }));

export const DEGREE_LEVEL_LABELS: Record<DegreeLevel, string> = {
  UG: "Undergraduate",
  PG: "Postgraduate",
  DIPLOMA: "Diploma",
  CERTIFICATE: "Certificate",
};

export const DEGREE_LEVEL_OPTIONS: ReadonlyArray<{
  value: DegreeLevel;
  label: string;
}> = (Object.keys(DEGREE_LEVEL_LABELS) as DegreeLevel[]).map((level) => ({
  value: level,
  label: DEGREE_LEVEL_LABELS[level],
}));

export const ACCOUNT_STATUS_LABELS: Record<AccountStatus, string> = {
  ACTIVE: "Active",
  INACTIVE: "Inactive",
};

export const ACCOUNT_STATUS_OPTIONS: ReadonlyArray<{
  value: AccountStatus;
  label: string;
}> = [
  { value: "ACTIVE", label: ACCOUNT_STATUS_LABELS.ACTIVE },
  { value: "INACTIVE", label: ACCOUNT_STATUS_LABELS.INACTIVE },
];

export function activeLabel(active: boolean): string {
  return active ? "Active" : "Inactive";
}

const EMPTY = "—";

/**
 * Formats an ISO date (or date-time) without shifting the calendar day:
 * a `LocalDate` such as `2026-07-01` is rendered as 01 Jul 2026 everywhere.
 */
export function formatDate(value: string | null | undefined): string {
  if (value === null || value === undefined || value === "") {
    return EMPTY;
  }
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
  if (match === null) {
    return value;
  }
  const year = Number(match[1]);
  const month = Number(match[2]);
  const day = Number(match[3]);
  const date = new Date(year, month - 1, day);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleDateString("en-GB", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

export function formatDateTime(value: string | null | undefined): string {
  if (value === null || value === undefined || value === "") {
    return EMPTY;
  }
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  return date.toLocaleString("en-GB", {
    day: "2-digit",
    month: "short",
    year: "numeric",
    hour: "2-digit",
    minute: "2-digit",
  });
}
