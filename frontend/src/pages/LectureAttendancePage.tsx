import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import type { ApiRequestError } from "../api/client";
import type {
  AttendanceMarkItem,
  AttendanceStatus,
  RosterEntry,
} from "../api/types";
import {
  correctAttendance,
  getLectureAttendance,
  markLectureAttendance,
} from "../api/resources";
import { useAuth } from "../auth/useAuth";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { SelectField, TextareaField } from "../components/FormField";
import { LoadingState } from "../components/LoadingState";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { StatusBadge } from "../components/StatusBadge";
import {
  ATTENDANCE_STATUS_LABELS,
  ATTENDANCE_STATUS_OPTIONS,
  ATTENDANCE_STATUS_TONES,
  formatDate,
  formatTime,
} from "../lib/labels";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useSubmit } from "../lib/useSubmit";
import { collectErrors, hasErrors, requireText } from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

const selectClasses =
  "rounded-md border border-slate-300 bg-white px-2 py-1 text-sm text-slate-900 shadow-sm focus:outline-none focus-visible:ring-2 focus-visible:ring-indigo-500";

/** Narrow a select value to the enum without an unchecked cast. */
function toStatus(value: string): AttendanceStatus | undefined {
  if (value === "PRESENT" || value === "ABSENT" || value === "LATE") {
    return value;
  }
  return undefined;
}

function InvalidLecture() {
  return (
    <div>
      <PageHeader title="Attendance sheet" />
      <section className="rounded-lg border border-amber-200 bg-amber-50 p-6">
        <p className="text-sm text-amber-900">
          This lecture id is not valid. Return to the lecture list and open the
          sheet from there.
        </p>
        <Link
          to="/lectures"
          className="mt-3 inline-block text-sm font-medium text-amber-900 underline hover:no-underline"
        >
          Back to lectures
        </Link>
      </section>
    </div>
  );
}

export function LectureAttendancePage() {
  const { id } = useParams<{ id: string }>();
  const lectureId = id === undefined ? Number.NaN : Number(id);

  if (!Number.isInteger(lectureId) || lectureId <= 0) {
    return <InvalidLecture />;
  }

  // Keyed by id so navigating between two lectures never shows stale rows.
  return <LectureAttendanceView key={lectureId} lectureId={lectureId} />;
}

interface LectureAttendanceViewProps {
  lectureId: number;
}

function LectureAttendanceView({ lectureId }: LectureAttendanceViewProps) {
  const { user } = useAuth();
  const attendance = useAsyncResource(
    () => getLectureAttendance(lectureId),
    `lecture-${String(lectureId)}`,
  );

  const mark = useSubmit();
  const correct = useSubmit();

  const [draft, setDraft] = useState<Record<number, AttendanceStatus>>({});
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [markingError, setMarkingError] = useState<string | null>(null);
  const [target, setTarget] = useState<RosterEntry | null>(null);
  const [correctionStatus, setCorrectionStatus] = useState("");
  const [correctionReason, setCorrectionReason] = useState("");
  const [correctionErrors, setCorrectionErrors] = useState<FieldErrors>({});

  const data = attendance.data;
  const canMark =
    data !== null &&
    user?.role === "FACULTY" &&
    data.lecture.facultyUserId === user.id;

  const statusFor = (entry: RosterEntry): AttendanceStatus | undefined =>
    draft[entry.studentId];

  const unmarkedCount =
    data === null
      ? 0
      : data.entries.filter((entry) => statusFor(entry) === undefined).length;

  const setAll = (status: AttendanceStatus) => {
    if (data === null) {
      return;
    }
    const next: Record<number, AttendanceStatus> = {};
    for (const entry of data.entries) {
      next[entry.studentId] = status;
    }
    setDraft(next);
    setMarkingError(null);
  };

  const buildRecords = (): AttendanceMarkItem[] | null => {
    if (data === null) {
      return null;
    }
    // No default status: a row the faculty never touched must block the save
    // instead of being recorded as present or absent by accident.
    const records: AttendanceMarkItem[] = [];
    for (const entry of data.entries) {
      const status = statusFor(entry);
      if (status === undefined) {
        setMarkingError("Select a status for every student before saving.");
        return null;
      }
      records.push({ studentId: entry.studentId, status });
    }
    return records;
  };

  const requestMarking = () => {
    if (buildRecords() === null) {
      return;
    }
    setMarkingError(null);
    setConfirmOpen(true);
  };

  const confirmMarking = async () => {
    const records = buildRecords();
    if (records === null) {
      setConfirmOpen(false);
      return;
    }
    const ok = await mark.run(async () => {
      await markLectureAttendance(lectureId, { records });
    });
    // On failure close the dialog so the banner below the header stays visible
    // instead of the message being buried inside a modal the user must dismiss.
    setConfirmOpen(false);
    if (ok) {
      setDraft({});
      attendance.reload();
    }
  };

  const markingTally = (): {
    present: number;
    late: number;
    absent: number;
  } => {
    const tally = { present: 0, late: 0, absent: 0 };
    for (const entry of data?.entries ?? []) {
      const status = draft[entry.studentId];
      if (status === "PRESENT") {
        tally.present += 1;
      } else if (status === "LATE") {
        tally.late += 1;
      } else if (status === "ABSENT") {
        tally.absent += 1;
      }
    }
    return tally;
  };

  const openCorrection = (entry: RosterEntry) => {
    setTarget(entry);
    setCorrectionStatus("");
    setCorrectionReason("");
    setCorrectionErrors({});
    correct.clearError();
  };

  const closeCorrection = () => {
    if (!correct.pending) {
      setTarget(null);
    }
  };

  const saveCorrection = async () => {
    if (target === null) {
      return;
    }
    const nextErrors = collectErrors([
      [
        "status",
        correctionStatus === ""
          ? "Select the corrected status."
          : target.status === correctionStatus
            ? "The corrected status must differ from the current one."
            : null,
      ],
      ["reason", requireText(correctionReason, "Reason", 400)],
    ]);
    setCorrectionErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }
    const corrected = toStatus(correctionStatus);
    const recordId = target.recordId;
    if (corrected === undefined || recordId === null) {
      return;
    }

    const ok = await correct.run(
      async () => {
        await correctAttendance(recordId, {
          status: corrected,
          reason: correctionReason.trim(),
        });
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setCorrectionErrors(apiError.details);
        }
      },
    );
    if (ok) {
      setTarget(null);
      attendance.reload();
    }
  };

  const columns: ReadonlyArray<Column<RosterEntry>> = [
    {
      key: "student",
      header: "Student",
      render: (entry) => (
        <div>
          <p className="font-medium text-slate-900">{entry.fullName}</p>
          <p className="font-mono text-xs text-slate-500">
            {entry.enrollmentNumber}
          </p>
        </div>
      ),
    },
    {
      key: "status",
      header: "Status",
      render: (entry) => {
        if (data !== null && data.marked) {
          if (entry.status === null) {
            return <span className="text-xs text-slate-400">Not recorded</span>;
          }
          return (
            <StatusBadge tone={ATTENDANCE_STATUS_TONES[entry.status]}>
              {ATTENDANCE_STATUS_LABELS[entry.status]}
            </StatusBadge>
          );
        }
        if (!canMark) {
          return <span className="text-xs text-slate-400">Not marked</span>;
        }
        return (
          <select
            value={statusFor(entry) ?? ""}
            aria-label={`Attendance for ${entry.fullName}`}
            onChange={(event) => {
              const status = toStatus(event.target.value);
              setDraft((current) => {
                const next = { ...current };
                if (status === undefined) {
                  delete next[entry.studentId];
                } else {
                  next[entry.studentId] = status;
                }
                return next;
              });
            }}
            className={selectClasses}
          >
            <option value="">Select</option>
            {ATTENDANCE_STATUS_OPTIONS.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </select>
        );
      },
    },
    {
      key: "actions",
      header: "Correction",
      className: "text-right",
      render: (entry) =>
        data !== null && data.marked && canMark && entry.recordId !== null ? (
          <Button
            variant="link"
            onClick={() => openCorrection(entry)}
            aria-label={`Correct attendance for ${entry.fullName}`}
          >
            Correct
          </Button>
        ) : null,
    },
  ];

  if (attendance.loading) {
    return (
      <div>
        <PageHeader title="Attendance sheet" />
        <LoadingState label="Loading the roster." />
      </div>
    );
  }

  if (attendance.error !== null) {
    return (
      <div>
        <PageHeader title="Attendance sheet" />
        <ErrorBanner
          message={attendance.error.message}
          onRetry={attendance.reload}
        />
        <Link
          to="/lectures"
          className="mt-4 inline-block text-sm font-medium text-indigo-600 hover:text-indigo-800"
        >
          Back to lectures
        </Link>
      </div>
    );
  }

  if (data === null) {
    return (
      <div>
        <PageHeader title="Attendance sheet" />
        <EmptyState
          title="This lecture could not be loaded"
          description="Retry from the lecture list."
        />
      </div>
    );
  }

  const lecture = data.lecture;

  return (
    <div>
      <Link
        to="/lectures"
        className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
      >
        Back to lectures
      </Link>

      <div className="mt-2">
        <PageHeader
          title={`${lecture.subjectCode} - ${lecture.subjectName}`}
          description={[
            formatDate(lecture.sessionDate),
            `${formatTime(lecture.startTime)} - ${formatTime(lecture.endTime)}`,
            `${lecture.sectionName} (${lecture.batchName})`,
            lecture.room,
            lecture.facultyName,
          ].join(" | ")}
        />
      </div>

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-4 py-3">
          <div className="text-sm text-slate-600">
            <p className="font-medium text-slate-900">
              {data.entries.length} active student
              {data.entries.length === 1 ? "" : "s"}
            </p>
            <p className="text-xs text-slate-500">
              {data.marked
                ? "This lecture is marked. Later changes are corrections and keep a history row."
                : canMark
                  ? unmarkedCount === 0
                    ? "Every student has a status. Saving locks the sheet."
                    : `${unmarkedCount} of ${data.entries.length} students still need a status.`
                  : "Not marked yet. Only the assigned faculty can mark this sheet."}
            </p>
          </div>
          {canMark && !data.marked && data.entries.length > 0 ? (
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => setAll("PRESENT")} disabled={mark.pending}>
                All present
              </Button>
              <Button onClick={() => setAll("ABSENT")} disabled={mark.pending}>
                All absent
              </Button>
              <Button
                variant="primary"
                onClick={() => requestMarking()}
                disabled={mark.pending}
              >
                {mark.pending ? "Saving." : "Save attendance"}
              </Button>
            </div>
          ) : null}
        </div>

        {mark.error !== null ? (
          <div className="px-4 pt-3">
            <ErrorBanner message={mark.error} />
          </div>
        ) : null}

        {markingError !== null ? (
          <div className="px-4 pt-3">
            <ErrorBanner message={markingError} />
          </div>
        ) : null}

        {data.entries.length === 0 ? (
          <EmptyState
            title="No active students in this section"
            description="Enrol students in the section before attendance can be marked."
          />
        ) : (
          <DataTable
            caption="Lecture roster"
            columns={columns}
            rows={data.entries}
            getRowKey={(entry) => entry.studentId}
            sort=""
            loading={false}
          />
        )}
      </section>

      <Modal
        open={target !== null}
        title="Correct attendance"
        description={
          target === null
            ? undefined
            : `${target.fullName} is currently ${
                target.status === null
                  ? "not recorded"
                  : ATTENDANCE_STATUS_LABELS[target.status]
              }. The correction is recorded with your reason.`
        }
        onClose={closeCorrection}
        footer={
          <>
            <Button onClick={closeCorrection} disabled={correct.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="correction-form"
              variant="primary"
              disabled={correct.pending}
            >
              {correct.pending ? "Saving." : "Save correction"}
            </Button>
          </>
        }
      >
        {correct.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={correct.error} />
          </div>
        ) : null}
        <form
          id="correction-form"
          className="space-y-4"
          onSubmit={(event) => {
            event.preventDefault();
            void saveCorrection();
          }}
          noValidate
        >
          <SelectField
            id="correction-status"
            label="Corrected status"
            value={correctionStatus}
            options={ATTENDANCE_STATUS_OPTIONS}
            placeholder="Select the corrected status"
            onChange={setCorrectionStatus}
            error={correctionErrors.status}
            required
          />
          <TextareaField
            id="correction-reason"
            label="Reason"
            value={correctionReason}
            onChange={setCorrectionReason}
            error={correctionErrors.reason}
            hint="Stored with the previous status, your name and the timestamp."
            placeholder="Why is this record being changed?"
            rows={3}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={confirmOpen}
        title="Save this attendance sheet?"
        message={(() => {
          const tally = markingTally();
          const total = (data?.entries.length ?? 0).toString();
          return `${total} student${total === "1" ? "" : "s"}: ${tally.present} present, ${tally.late} late, ${tally.absent} absent. The sheet can be written once — later changes need a correction with a reason.`;
        })()}
        confirmLabel="Save and lock"
        destructive={false}
        pending={mark.pending}
        onConfirm={() => void confirmMarking()}
        onCancel={() => {
          if (!mark.pending) {
            setConfirmOpen(false);
          }
        }}
      />
    </div>
  );
}
