/**
 * Read-only weekly view for the signed-in student or faculty member. The backend
 * decides the audience: a student gets their section's published week, faculty
 * get their own classes across sections. Nothing here can widen that.
 */

import { fetchMyTimetable } from "../api/resources";
import { ErrorBanner } from "../components/ErrorBanner";
import { EmptyState } from "../components/EmptyState";
import { LoadingState } from "../components/LoadingState";
import { PageHeader } from "../components/PageHeader";
import { StatusBadge } from "../components/StatusBadge";
import { TimetableGrid } from "../components/TimetableGrid";
import { useAsyncResource } from "../lib/useAsyncResource";

export function MyTimetablePage() {
  const week = useAsyncResource(fetchMyTimetable, "my-timetable");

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
          <p className="text-sm font-semibold text-slate-900">
            {isStudent ? "Your section's week" : "Your teaching week"}
          </p>
          <StatusBadge tone={data.published ? "success" : "warning"}>
            {data.published ? "Published" : "Not published yet"}
          </StatusBadge>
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
        ) : (
          <TimetableGrid slots={data.slots} showSection={!isStudent} />
        )}
      </section>

      <p className="mt-3 text-xs text-slate-500">
        A cancelled or rescheduled single session is reflected in the lecture
        list, not in this weekly pattern.
      </p>
    </div>
  );
}
