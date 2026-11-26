/** Display labels and formatting helpers. */

import type {
  AccountStatus,
  ApplicationStatus,
  AttendanceStatus,
  DegreeLevel,
  DocumentType,
  LectureStatus,
  Role,
  TimetableStatus,
  TransferStatus,
} from "../api/types";
import type { BadgeTone } from "../components/StatusBadge";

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

export const APPLICATION_STATUS_LABELS: Record<ApplicationStatus, string> = {
  SUBMITTED: "Submitted",
  UNDER_REVIEW: "Under review",
  APPROVED: "Approved",
  REJECTED: "Rejected",
};

export const APPLICATION_STATUS_OPTIONS: ReadonlyArray<{
  value: ApplicationStatus;
  label: string;
}> = (Object.keys(APPLICATION_STATUS_LABELS) as ApplicationStatus[]).map(
  (status) => ({
    value: status,
    label: APPLICATION_STATUS_LABELS[status],
  }),
);

export const APPLICATION_STATUS_TONES: Record<ApplicationStatus, BadgeTone> = {
  SUBMITTED: "info",
  UNDER_REVIEW: "warning",
  APPROVED: "success",
  REJECTED: "danger",
};

export const DOCUMENT_TYPE_LABELS: Record<DocumentType, string> = {
  MARKSHEET: "Marksheet",
  ID_PROOF: "ID proof",
  PHOTO: "Photograph",
  MIGRATION: "Migration certificate",
  OTHER: "Other document",
};

export const DOCUMENT_TYPE_OPTIONS: ReadonlyArray<{
  value: DocumentType;
  label: string;
}> = (Object.keys(DOCUMENT_TYPE_LABELS) as DocumentType[]).map((type) => ({
  value: type,
  label: DOCUMENT_TYPE_LABELS[type],
}));

/** Checklist items that must be present and verified before an approval. */
export const MANDATORY_DOCUMENT_TYPES: ReadonlyArray<DocumentType> = [
  "MARKSHEET",
  "ID_PROOF",
  "PHOTO",
];

export const ATTENDANCE_STATUS_LABELS: Record<AttendanceStatus, string> = {
  PRESENT: "Present",
  ABSENT: "Absent",
  LATE: "Late",
};

export const ATTENDANCE_STATUS_OPTIONS: ReadonlyArray<{
  value: AttendanceStatus;
  label: string;
}> = (Object.keys(ATTENDANCE_STATUS_LABELS) as AttendanceStatus[]).map(
  (status) => ({
    value: status,
    label: ATTENDANCE_STATUS_LABELS[status],
  }),
);

export const ATTENDANCE_STATUS_TONES: Record<AttendanceStatus, BadgeTone> = {
  PRESENT: "success",
  ABSENT: "danger",
  LATE: "warning",
};

export const TRANSFER_STATUS_LABELS: Record<TransferStatus, string> = {
  PENDING: "Pending",
  APPROVED: "Approved",
  REJECTED: "Rejected",
};

export const TRANSFER_STATUS_OPTIONS: ReadonlyArray<{
  value: TransferStatus;
  label: string;
}> = (Object.keys(TRANSFER_STATUS_LABELS) as TransferStatus[]).map(
  (status) => ({
    value: status,
    label: TRANSFER_STATUS_LABELS[status],
  }),
);

export const TRANSFER_STATUS_TONES: Record<TransferStatus, BadgeTone> = {
  PENDING: "warning",
  APPROVED: "success",
  REJECTED: "danger",
};

export const LECTURE_STATUS_LABELS: Record<LectureStatus, string> = {
  SCHEDULED: "Scheduled",
  CANCELLED: "Cancelled",
};

export const LECTURE_STATUS_TONES: Record<LectureStatus, BadgeTone> = {
  SCHEDULED: "info",
  CANCELLED: "danger",
};

export const TIMETABLE_STATUS_LABELS: Record<TimetableStatus, string> = {
  DRAFT: "Draft",
  PUBLISHED: "Published",
};

export const TIMETABLE_STATUS_OPTIONS: ReadonlyArray<{
  value: TimetableStatus;
  label: string;
}> = (Object.keys(TIMETABLE_STATUS_LABELS) as TimetableStatus[]).map(
  (status) => ({
    value: status,
    label: TIMETABLE_STATUS_LABELS[status],
  }),
);

export const TIMETABLE_STATUS_TONES: Record<TimetableStatus, BadgeTone> = {
  DRAFT: "warning",
  PUBLISHED: "success",
};

/**
 * ISO-8601 weekdays in display order (Monday first). The number is what the
 * timetable endpoints accept; the label is what the grid and the editor show.
 */
export const DAY_LABELS: ReadonlyArray<{ value: number; label: string }> = [
  { value: 1, label: "Monday" },
  { value: 2, label: "Tuesday" },
  { value: 3, label: "Wednesday" },
  { value: 4, label: "Thursday" },
  { value: 5, label: "Friday" },
  { value: 6, label: "Saturday" },
  { value: 7, label: "Sunday" },
];

export function dayLabel(dayOfWeek: number): string {
  const match = DAY_LABELS.find((day) => day.value === dayOfWeek);
  return match === undefined ? `Day ${String(dayOfWeek)}` : match.label;
}

/** Day numbers as select options, matching what `TimetableSlotInput.dayOfWeek` accepts. */
export const DAY_OPTIONS: ReadonlyArray<{ value: string; label: string }> =
  DAY_LABELS.map((day) => ({ value: String(day.value), label: day.label }));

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

/** Renders a `LocalTime` such as `10:00:00` as `10:00`, without a timezone shift. */
export function formatTime(value: string | null | undefined): string {
  if (value === null || value === undefined || value === "") {
    return EMPTY;
  }
  const match = /^(\d{2}):(\d{2})/.exec(value);
  return match === null ? value : `${match[1]}:${match[2]}`;
}

/** Two-decimal percentage, matching the precision the backend returns. */
export function formatPercent(value: number | null | undefined): string {
  if (value === null || value === undefined || !Number.isFinite(value)) {
    return EMPTY;
  }
  return `${value.toFixed(2)}%`;
}
