/**
 * Client-side checks mirroring the backend Bean Validation rules.
 * Each validator returns an error message or null so pages can collect them.
 */

export type FieldErrors = Record<string, string>;

const CODE_PATTERN = /^[A-Za-z0-9_-]+$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const USERNAME_PATTERN = /^[A-Za-z0-9._-]+$/;

function blank(value: string): boolean {
  return value.trim().length === 0;
}

function tooLong(value: string, max: number, label: string): string | null {
  return value.trim().length > max
    ? `${label} must be at most ${max} characters.`
    : null;
}

export function requireText(
  value: string,
  label: string,
  max: number,
): string | null {
  if (blank(value)) {
    return `${label} is required.`;
  }
  return tooLong(value, max, label);
}

export function validateCode(value: string): string | null {
  if (blank(value)) {
    return "Code is required.";
  }
  if (value.trim().length > 16) {
    return "Code must be at most 16 characters.";
  }
  if (!CODE_PATTERN.test(value.trim())) {
    return "Code may contain letters, digits, underscore or dash only.";
  }
  return null;
}

export function validateUsername(value: string): string | null {
  if (blank(value)) {
    return "Username is required.";
  }
  if (value.trim().length < 3 || value.trim().length > 64) {
    return "Username must be 3-64 characters.";
  }
  if (!USERNAME_PATTERN.test(value.trim())) {
    return "Username may contain letters, digits, dot, underscore or dash only.";
  }
  return null;
}

export function validateEmail(value: string): string | null {
  if (blank(value)) {
    return "Email is required.";
  }
  if (!EMAIL_PATTERN.test(value.trim())) {
    return "Email must be a valid address.";
  }
  if (value.trim().length > 255) {
    return "Email must be at most 255 characters.";
  }
  return null;
}

export function validatePassword(value: string): string | null {
  if (blank(value)) {
    return "Password is required.";
  }
  if (value.length < 8 || value.length > 72) {
    return "Password must be 8-72 characters.";
  }
  return null;
}

function parseNumber(value: string): number | null {
  if (blank(value)) {
    return null;
  }
  const parsed = Number(value);
  return Number.isFinite(parsed) ? parsed : null;
}

/** Converts a validated numeric input to a number; invalid input becomes 0 and fails server validation. */
export function toInteger(value: string): number {
  const parsed = parseNumber(value);
  return parsed === null ? 0 : Math.trunc(parsed);
}

function validateIntegerInRange(
  value: string,
  label: string,
  min: number,
  max: number,
): string | null {
  const parsed = parseNumber(value);
  if (parsed === null) {
    return `${label} is required.`;
  }
  if (!Number.isInteger(parsed)) {
    return `${label} must be a whole number.`;
  }
  if (parsed < min || parsed > max) {
    return `${label} must be between ${min} and ${max}.`;
  }
  return null;
}

export function validateSeatLimit(value: string): string | null {
  return validateIntegerInRange(value, "Seat limit", 1, 100000);
}

export function validateCredits(value: string): string | null {
  return validateIntegerInRange(value, "Credits", 1, 20);
}

export function validateDurationYears(value: string): string | null {
  return validateIntegerInRange(value, "Duration", 1, 6);
}

export function validateSemesterCount(value: string): string | null {
  return validateIntegerInRange(value, "Semester count", 1, 16);
}

export function validateSemesterNumber(value: string): string | null {
  return validateIntegerInRange(value, "Semester number", 1, 16);
}

export function validatePositiveId(
  value: string,
  label: string,
): string | null {
  const parsed = parseNumber(value);
  if (parsed === null || !Number.isInteger(parsed) || parsed <= 0) {
    return `${label} is required.`;
  }
  return null;
}

export function validateIsoDate(value: string, label: string): string | null {
  if (blank(value)) {
    return `${label} is required.`;
  }
  return Number.isNaN(new Date(value).getTime())
    ? `${label} must be a valid date.`
    : null;
}

const TIME_PATTERN = /^([01]\d|2[0-3]):[0-5]\d$/;

/** 24-hour `HH:MM`, the format the `time` input and the backend expect. */
export function validateTime(value: string, label: string): string | null {
  if (blank(value)) {
    return `${label} is required.`;
  }
  return TIME_PATTERN.test(value.trim())
    ? null
    : `${label} must be a 24-hour time such as 09:30.`;
}

export function validateDateRange(
  startDate: string,
  endDate: string,
): string | null {
  const start = validateIsoDate(startDate, "Start date");
  if (start !== null) {
    return start;
  }
  const end = validateIsoDate(endDate, "End date");
  if (end !== null) {
    return end;
  }
  return new Date(endDate).getTime() <= new Date(startDate).getTime()
    ? "End date must be after the start date."
    : null;
}

/** Drops the successful (null) validations so the result is directly usable. */
export function collectErrors(
  entries: ReadonlyArray<readonly [string, string | null]>,
): FieldErrors {
  const errors: FieldErrors = {};
  for (const [field, message] of entries) {
    if (message !== null) {
      errors[field] = message;
    }
  }
  return errors;
}

export function hasErrors(errors: FieldErrors): boolean {
  return Object.keys(errors).length > 0;
}
