import type { SessionAttendance, SubjectAttendance } from "../api/types";
import { fetchMyAttendance, listMyAttendanceSessions } from "../api/resources";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { LoadingState } from "../components/LoadingState";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  ATTENDANCE_STATUS_LABELS,
  ATTENDANCE_STATUS_TONES,
  formatDate,
  formatPercent,
  formatTime,
} from "../lib/labels";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useResourceList } from "../lib/useResourceList";

interface SummaryCardProps {
  label: string;
  value: string;
  hint: string;
  tone: "neutral" | "danger";
}

function SummaryCard({ label, value, hint, tone }: SummaryCardProps) {
  return (
    <div className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
        {label}
      </p>
      <p
        className={`mt-1 text-2xl font-semibold ${
          tone === "danger" ? "text-rose-700" : "text-slate-900"
        }`}
      >
        {value}
      </p>
      <p className="mt-1 text-xs text-slate-500">{hint}</p>
    </div>
  );
}

const subjectColumns: ReadonlyArray<Column<SubjectAttendance>> = [
  {
    key: "subject",
    header: "Subject",
    render: (row) => `${row.subjectCode} - ${row.subjectName}`,
  },
  {
    key: "sessions",
    header: "Attended",
    render: (row) => `${row.attended} / ${row.total}`,
  },
  {
    key: "percentage",
    header: "Percentage",
    render: (row) => (
      <StatusBadge tone={row.belowThreshold ? "danger" : "success"}>
        {formatPercent(row.percentage)}
      </StatusBadge>
    ),
  },
  {
    key: "verdict",
    header: "Verdict",
    render: (row) =>
      row.belowThreshold ? (
        <span className="text-sm font-medium text-rose-700">
          Below threshold
        </span>
      ) : (
        <span className="text-sm text-slate-600">On track</span>
      ),
  },
];

const sessionColumns: ReadonlyArray<Column<SessionAttendance>> = [
  {
    key: "session",
    header: "Session",
    render: (row) => (
      <div>
        <p className="font-medium text-slate-900">
          {formatDate(row.sessionDate)}
        </p>
        <p className="text-xs text-slate-500">
          {formatTime(row.startTime)} - {formatTime(row.endTime)}
        </p>
      </div>
    ),
  },
  {
    key: "subject",
    header: "Subject",
    render: (row) => `${row.subjectCode} - ${row.subjectName}`,
  },
  { key: "room", header: "Room", render: (row) => row.room },
  {
    key: "status",
    header: "Status",
    render: (row) => (
      <StatusBadge tone={ATTENDANCE_STATUS_TONES[row.status]}>
        {ATTENDANCE_STATUS_LABELS[row.status]}
      </StatusBadge>
    ),
  },
];

export function MyAttendancePage() {
  const summary = useAsyncResource(fetchMyAttendance, "my-attendance");
  const sessions = useResourceList<SessionAttendance>(
    (query) => listMyAttendanceSessions(query.page, query.size),
    { size: 10 },
  );

  const data = summary.data;

  return (
    <div>
      <PageHeader
        title="My attendance"
        description="Present and late sessions both count as attended. A lecture is marked once by the assigned faculty."
      />

      {summary.loading ? (
        <LoadingState label="Loading your attendance." />
      ) : null}

      {summary.error !== null ? (
        <div className="mb-5">
          <ErrorBanner
            message={summary.error.message}
            onRetry={summary.reload}
          />
        </div>
      ) : null}

      {data !== null ? (
        <>
          {data.belowThreshold ? (
            <div
              role="alert"
              className="mb-5 rounded-md border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
            >
              Your overall attendance is below the{" "}
              {formatPercent(data.thresholdPercent)} threshold. Speak to your
              faculty before the next assessment.
            </div>
          ) : null}

          <div className="mb-5 grid gap-3 sm:grid-cols-3">
            <SummaryCard
              label="Overall attendance"
              value={formatPercent(data.percentage)}
              hint={`Threshold ${formatPercent(data.thresholdPercent)}`}
              tone={data.belowThreshold ? "danger" : "neutral"}
            />
            <SummaryCard
              label="Sessions attended"
              value={`${data.attendedSessions} / ${data.totalSessions}`}
              hint="Present plus late sessions"
              tone="neutral"
            />
            <SummaryCard
              label="Enrollment"
              value={data.enrollmentNumber}
              hint={data.fullName}
              tone="neutral"
            />
          </div>

          {data.totalSessions === 0 ? (
            <section className="mb-5 rounded-lg border border-slate-200 bg-white shadow-sm">
              <EmptyState
                title="No attendance recorded yet"
                description="Nothing is flagged until a session is marked, so an empty history never reads as absence."
              />
            </section>
          ) : null}

          {data.subjects.length > 0 ? (
            <section className="mb-5 rounded-lg border border-slate-200 bg-white shadow-sm">
              <h2 className="border-b border-slate-200 px-4 py-3 text-sm font-semibold text-slate-900">
                By subject
              </h2>
              <DataTable
                caption="Attendance by subject"
                columns={subjectColumns}
                rows={data.subjects}
                getRowKey={(row) => row.subjectId}
                sort=""
                loading={false}
              />
            </section>
          ) : null}
        </>
      ) : null}

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <h2 className="border-b border-slate-200 px-4 py-3 text-sm font-semibold text-slate-900">
          Session history
        </h2>

        {sessions.error !== null ? (
          <div className="px-4 py-3">
            <ErrorBanner
              message={sessions.error.message}
              onRetry={sessions.reload}
            />
          </div>
        ) : sessions.data !== null &&
          !sessions.loading &&
          sessions.data.content.length === 0 ? (
          <EmptyState
            title="No sessions yet"
            description="Marked lectures appear here with their status."
          />
        ) : (
          <>
            <DataTable
              caption="My session history"
              columns={sessionColumns}
              rows={sessions.data?.content ?? []}
              getRowKey={(row) => row.attendanceRecordId}
              sort=""
              loading={sessions.loading}
            />
            {sessions.data !== null ? (
              <Pagination
                page={sessions.data.page}
                totalPages={sessions.data.totalPages}
                totalElements={sessions.data.totalElements}
                first={sessions.data.first}
                last={sessions.data.last}
                disabled={sessions.loading}
                onPageChange={sessions.setPage}
              />
            ) : null}
          </>
        )}
      </section>
    </div>
  );
}
