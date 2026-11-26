/**
 * The weekly pattern as a table: days are columns, distinct time bands are rows.
 * There is no drag-and-drop on purpose - every move goes through the slot form,
 * which is what the backend re-validates.
 */

import type { ReactNode } from "react";
import type { TimetableSlot } from "../api/types";
import { dayLabel, formatTime } from "../lib/labels";
import {
  gridDays,
  groupSlotsByDay,
  slotsInBand,
  timeBands,
} from "../lib/timetable";

interface TimetableGridProps {
  slots: ReadonlyArray<TimetableSlot>;
  /** Extra controls under each class; omitted for the read-only views. */
  renderSlotActions?: ((slot: TimetableSlot) => ReactNode) | undefined;
  /** Names the section in each block; the faculty week spans several sections. */
  showSection?: boolean;
}

export function TimetableGrid({
  slots,
  renderSlotActions,
  showSection = false,
}: TimetableGridProps) {
  const days = gridDays(slots);
  const bands = timeBands(slots);
  const byDay = groupSlotsByDay(slots);

  return (
    <div className="overflow-x-auto">
      <table className="min-w-full table-fixed border-separate border-spacing-0 text-sm">
        <caption className="sr-only">Weekly timetable</caption>
        <thead>
          <tr>
            <th
              scope="col"
              className="w-24 border-b border-slate-200 px-3 py-2 text-left text-xs font-semibold uppercase tracking-wide text-slate-500"
            >
              Time
            </th>
            {days.map((day) => (
              <th
                key={day}
                scope="col"
                className="border-b border-slate-200 px-2 py-2 text-left text-xs font-semibold uppercase tracking-wide text-slate-500"
              >
                {dayLabel(day)}
              </th>
            ))}
          </tr>
        </thead>
        <tbody>
          {bands.length === 0 ? (
            <tr>
              <td
                colSpan={days.length + 1}
                className="px-4 py-10 text-center text-sm text-slate-500"
              >
                No classes in this weekly pattern yet.
              </td>
            </tr>
          ) : (
            bands.map((band) => (
              <tr key={`${band.startTime}-${band.endTime}`}>
                <th
                  scope="row"
                  className="whitespace-nowrap border-b border-slate-100 px-3 py-3 text-left align-top text-xs font-medium text-slate-600"
                >
                  {formatTime(band.startTime)} - {formatTime(band.endTime)}
                </th>
                {days.map((day) => (
                  <td
                    key={day}
                    className="border-b border-slate-100 px-2 py-2 align-top"
                  >
                    {slotsInBand(byDay.get(day) ?? [], band).map((slot) => (
                      <div
                        key={slot.id}
                        className="mb-2 rounded-md border border-slate-200 bg-slate-50 px-2 py-2 last:mb-0"
                      >
                        <p className="text-xs font-semibold text-slate-900">
                          {slot.subjectCode}
                        </p>
                        <p className="text-xs text-slate-600">
                          {slot.subjectName}
                        </p>
                        <p className="mt-1 text-xs text-slate-500">
                          {slot.facultyName}
                        </p>
                        <p className="text-xs text-slate-500">
                          Room {slot.room}
                        </p>
                        {showSection ? (
                          <p className="text-xs text-slate-400">
                            {slot.sectionName}
                          </p>
                        ) : null}
                        {renderSlotActions !== undefined ? (
                          <div className="mt-2 flex flex-wrap gap-2">
                            {renderSlotActions(slot)}
                          </div>
                        ) : null}
                      </div>
                    ))}
                  </td>
                ))}
              </tr>
            ))
          )}
        </tbody>
      </table>
    </div>
  );
}
