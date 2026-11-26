/**
 * Pure weekly-pattern helpers. The grid is drawn from these without any network
 * call, so the coordinator editor, the student view and the faculty view all
 * order the same slots the same way. Times arrive as zero-padded
 * `HH:mm:ss`, which is why they can be compared as strings.
 */

import type { TimetableSlot } from "../api/types";
import { formatTime } from "./labels";

/** Monday-first week; Sunday only joins a grid when a class actually uses it. */
export const WEEK_DAYS: ReadonlyArray<number> = [1, 2, 3, 4, 5, 6, 7];

/** One row of the grid: a distinct start/end pair used by at least one slot. */
export interface SlotTimeBand {
  startTime: string;
  endTime: string;
}

function compareTimes(left: string, right: string): number {
  if (left === right) {
    return 0;
  }
  return left < right ? -1 : 1;
}

function compareSlots(left: TimetableSlot, right: TimetableSlot): number {
  if (left.dayOfWeek !== right.dayOfWeek) {
    return left.dayOfWeek - right.dayOfWeek;
  }
  const byStart = compareTimes(left.startTime, right.startTime);
  if (byStart !== 0) {
    return byStart;
  }
  const byEnd = compareTimes(left.endTime, right.endTime);
  if (byEnd !== 0) {
    return byEnd;
  }
  const bySubject = left.subjectCode.localeCompare(right.subjectCode);
  return bySubject !== 0 ? bySubject : left.id - right.id;
}

/** Chronological, day first; the input array is never mutated. */
export function sortSlots(
  slots: ReadonlyArray<TimetableSlot>,
): TimetableSlot[] {
  return [...slots].sort(compareSlots);
}

/** Slots keyed by ISO weekday, each group already sorted by time. */
export function groupSlotsByDay(
  slots: ReadonlyArray<TimetableSlot>,
): Map<number, TimetableSlot[]> {
  const grouped = new Map<number, TimetableSlot[]>();
  for (const slot of sortSlots(slots)) {
    const existing = grouped.get(slot.dayOfWeek);
    if (existing === undefined) {
      grouped.set(slot.dayOfWeek, [slot]);
    } else {
      existing.push(slot);
    }
  }
  return grouped;
}

/** Every distinct time band a class uses, in chronological order. */
export function timeBands(slots: ReadonlyArray<TimetableSlot>): SlotTimeBand[] {
  const bands = new Map<string, SlotTimeBand>();
  for (const slot of slots) {
    const key = `${slot.startTime}-${slot.endTime}`;
    if (!bands.has(key)) {
      bands.set(key, { startTime: slot.startTime, endTime: slot.endTime });
    }
  }
  return [...bands.values()].sort((left, right) => {
    const byStart = compareTimes(left.startTime, right.startTime);
    return byStart !== 0 ? byStart : compareTimes(left.endTime, right.endTime);
  });
}

/**
 * Monday to Saturday, plus Sunday when it holds a class. A five-day college week
 * therefore renders without two empty columns, and a weekend class is never
 * silently dropped.
 */
export function gridDays(
  slots: ReadonlyArray<TimetableSlot>,
): ReadonlyArray<number> {
  const used = new Set(slots.map((slot) => slot.dayOfWeek));
  return WEEK_DAYS.filter((day) => day <= 6 || used.has(day));
}

/** The slots of one grid cell: one day at one time band. */
export function slotsInBand(
  slotsInDay: ReadonlyArray<TimetableSlot>,
  band: SlotTimeBand,
): TimetableSlot[] {
  return slotsInDay.filter(
    (slot) =>
      slot.startTime === band.startTime && slot.endTime === band.endTime,
  );
}

/** `09:00 - 10:00`, without a timezone shift. */
export function slotTimeLabel(slot: TimetableSlot): string {
  return `${formatTime(slot.startTime)} - ${formatTime(slot.endTime)}`;
}
