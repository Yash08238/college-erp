/**
 * Read-only weekly view for the signed-in student or faculty member. The backend
 * decides the audience: a student gets their section's published week, faculty
 * get their own classes across sections. Nothing here can widen that.
 */

import { useState } from "react";
import { fetchMyTimetable } from "../api/resources";
import { ErrorBanner } from "../components/ErrorBanner";
import { EmptyState } from "../components/EmptyState";
import { LoadingState } from "../components/LoadingState";
import { PageHeader } from "../components/PageHeader";
import { StatusBadge } from "../components/StatusBadge";
import { TimetableGrid } from "../components/TimetableGrid";
import { dayLabel } from "../lib/labels";
import { gridDays, slotTimeLabel, sortSlots } from "../lib/timetable";
import { useAsyncResource } from "../lib/useAsyncResource";

type ViewMode = "weekly" | "daily";

function todayIsoDay(): number {
  const day = new Date().getDay();
  return day === 0 ? 7 : day;
}

export function MyTimetablePage() {
  const week = useAsyncResource(fetchMyTimetable, "my-timetable");
  const [viewMode, setViewMode] = useState<ViewMode>("weekly");
  const [selectedDay, setSelectedDay] = useState<number>(todayIsoDay);

  if (week.error !== null) {
    return (
      <div>
        <PageHeader title="My timetable" />
        <ErrorBanner message={week.error.message} onRetry={week.reload} />
      </div>
    );
  }

  if (week.data === null) {
    return (
      <div>
        <PageHeader title="My timetable" />
        <LoadingState label="Loading your week." />
      </div>
    );
  }

  const data = week.data;
  const isStudent = data.audience === "STUDENT";
  const studentHeader = [
    data.sectionName,
    data.batchName,
    data.courseName,
    data.academicYearCode,
  ]
    .filter((part): part is string => part !== null)
    .join(" - ");

  const showSchedule = (!isStudent || data.published) && data.slots.length > 0;
  const availableDays = gridDays(data.slots);
  const activeDay = availableDays.includes(selectedDay)
    ? selectedDay
    : (availableDays[0] ?? 1);
  const dailySlots = sortSlots(data.slots).filter(
    (slot) => slot.dayOfWeek === activeDay,
  );

  return (
    <div>
      <PageHeader
        title="My timetable"
        description={
          isStudent
            ? studentHeader
            : "Your own classes from every published week, across all sections."
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <header className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-4 py-3">
          <div className="flex flex-wrap items-center gap-3">
            <p className="text-sm font-semibold text-slate-900">
              {isStudent ? "Your section's week" : "Your teaching week"}
            </p>
            <StatusBadge tone={data.published ? "success" : "warning"}>
              {data.published ? "Published" : "Not published yet"}
            </StatusBadge>
          </div>
          {showSchedule ? (
            <div
              role="group"
              aria-label="Timetable view"
              className="inline-flex rounded-md border border-slate-300 bg-slate-50 p-0.5 text-xs font-medium"
            >
              <button
                type="button"
                aria-pressed={viewMode === "weekly"}
                onClick={() => setViewMode("weekly")}
                className={`rounded px-2.5 py-1 transition-colors ${
                  viewMode === "weekly"
                    ? "bg-white text-slate-900 shadow-sm"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                Weekly
              </button>
              <button
                type="button"
                aria-pressed={viewMode === "daily"}
                onClick={() => setViewMode("daily")}
                className={`rounded px-2.5 py-1 transition-colors ${
                  viewMode === "daily"
                    ? "bg-white text-slate-900 shadow-sm"
                    : "text-slate-600 hover:text-slate-900"
                }`}
              >
                Daily
              </button>
            </div>
          ) : null}
        </header>

        {isStudent && !data.published ? (
          <EmptyState
            title="Your timetable has not been published yet"
            description="The timetable coordinator is still preparing your section's week. It appears here in full as soon as it is published."
          />
        ) : data.slots.length === 0 ? (
          <EmptyState
            title={
              isStudent
                ? "No classes in your published week"
                : "No published classes assigned to you"
            }
            description={
              isStudent
                ? "The section's pattern is published but holds no weekly class yet."
                : "Once the coordinator publishes a week that includes your subjects, your classes appear here."
            }
          />
        ) : viewMode === "weekly" ? (
          <TimetableGrid slots={data.slots} showSection={!isStudent} />
        ) : (
          <div className="p-4">
            <div
              role="tablist"
              aria-label="Day of week"
              className="mb-4 flex flex-wrap gap-1.5"
            >
              {availableDays.map((day) => {
                const isSelected = day === activeDay;
                return (
                  <button
                    key={day}
                    type="button"
                    role="tab"
                    aria-selected={isSelected}
                    onClick={() => setSelectedDay(day)}
                    className={`rounded-md border px-3 py-1.5 text-xs font-medium transition-colors ${
                      isSelected
                        ? "border-indigo-600 bg-indigo-50 text-indigo-700"
                        : "border-slate-200 bg-white text-slate-600 hover:bg-slate-50 hover:text-slate-900"
                    }`}
                  >
                    {dayLabel(day)}
                  </button>
                );
              })}
            </div>
            {dailySlots.length === 0 ? (
              <EmptyState
                title={`No classes on ${dayLabel(activeDay)}`}
                description="Select another day or switch to the weekly view."
              />
            ) : (
              <ul className="divide-y divide-slate-200 rounded-md border border-slate-200">
                {dailySlots.map((slot) => (
                  <li
                    key={slot.id}
                    className="flex flex-wrap items-center justify-between gap-3 px-4 py-3"
                  >
                    <div>
                      <p className="text-sm font-semibold text-slate-900">
                        {slot.subjectCode} · {slot.subjectName}
                      </p>
                      <p className="mt-0.5 text-xs text-slate-600">
                        {slot.facultyName} · Room {slot.room}
                        {!isStudent ? ` · ${slot.sectionName}` : ""}
                      </p>
                    </div>
                    <span className="rounded-md bg-slate-100 px-2.5 py-1 text-xs font-medium text-slate-700">
                      {slotTimeLabel(slot)}
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </div>
        )}
      </section>

      <p className="mt-3 text-xs text-slate-500">
        A cancelled or rescheduled single session is reflected in the lecture
        list, not in this weekly pattern.
      </p>
    </div>
  );
}
