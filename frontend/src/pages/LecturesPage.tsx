import { useId, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import type { ApiRequestError } from "../api/client";
import type { Lecture, LectureChange, LectureInput } from "../api/types";
import {
  cancelLecture,
  createLecture,
  listLectureChanges,
  listLectures,
  rescheduleLecture,
} from "../api/resources";
import { useAuth } from "../auth/useAuth";
import { Button } from "../components/Button";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { DateFilter, ParentFilter, SearchInput } from "../components/Filters";
import { SelectField, TextareaField, TextField } from "../components/FormField";
import { LookupError } from "../components/LookupError";
import { LoadingState } from "../components/LoadingState";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  LECTURE_STATUS_LABELS,
  LECTURE_STATUS_TONES,
  formatDate,
  formatDateTime,
  formatTime,
} from "../lib/labels";
import {
  loadAssignedFacultyOptions,
  loadFacultyOptions,
  loadSectionOptions,
  loadSubjectOptions,
} from "../lib/optionSources";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useOptions } from "../lib/useOptions";
import type { SelectOption } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  toInteger,
  validateIsoDate,
  validatePositiveId,
  validateTime,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface LectureForm {
  subjectId: string;
  sectionId: string;
  facultyUserId: string;
  sessionDate: string;
  startTime: string;
  endTime: string;
  room: string;
}

const EMPTY_FORM: LectureForm = {
  subjectId: "",
  sectionId: "",
  facultyUserId: "",
  sessionDate: "",
  startTime: "",
  endTime: "",
  room: "",
};

function numericFilter(value: string | undefined): number | undefined {
  return value === undefined || value === "" ? undefined : Number(value);
}

function textFilter(value: string | undefined): string | undefined {
  return value === undefined || value === "" ? undefined : value;
}

export function LecturesPage() {
  const { user } = useAuth();
  const canSchedule =
    user?.role === "SUPER_ADMIN" || user?.role === "TIMETABLE_COORDINATOR";

  const subjects = useOptions(loadSubjectOptions);
  const sections = useOptions(loadSectionOptions);
  // Scheduling roles get a faculty dropdown; read-only roles would just cause a
  // wasted request. The coordinator may not read the user table, so it derives
  // the list from active allocations instead.
  const faculty = useOptions(() => {
    if (!canSchedule) {
      return Promise.resolve<SelectOption[]>([]);
    }
    return user?.role === "SUPER_ADMIN"
      ? loadFacultyOptions()
      : loadAssignedFacultyOptions();
  });

  const list = useResourceList<Lecture>(
    (query) =>
      listLectures({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        from: textFilter(query.filters.from),
        to: textFilter(query.filters.to),
        sectionId: numericFilter(query.filters.sectionId),
        subjectId: numericFilter(query.filters.subjectId),
        facultyUserId: canSchedule
          ? numericFilter(query.filters.facultyUserId)
          : undefined,
      }),
    { sort: "sessionDate:desc" },
  );

  const save = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [form, setForm] = useState<LectureForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [cancelTarget, setCancelTarget] = useState<Lecture | null>(null);
  const [rescheduleTarget, setRescheduleTarget] = useState<Lecture | null>(
    null,
  );
  const [historyTarget, setHistoryTarget] = useState<Lecture | null>(null);

  const openCreate = () => {
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["subjectId", validatePositiveId(form.subjectId, "Subject")],
      ["sectionId", validatePositiveId(form.sectionId, "Section")],
      ["facultyUserId", validatePositiveId(form.facultyUserId, "Faculty")],
      ["sessionDate", validateIsoDate(form.sessionDate, "Session date")],
      ["startTime", validateTime(form.startTime, "Start time")],
      ["endTime", validateTime(form.endTime, "End time")],
      ["room", requireText(form.room, "Room", 60)],
    ]);
    if (nextErrors.endTime === undefined && form.endTime <= form.startTime) {
      nextErrors.endTime = "End time must be after the start time.";
    }
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: LectureInput = {
      subjectId: toInteger(form.subjectId),
      sectionId: toInteger(form.sectionId),
      facultyUserId: toInteger(form.facultyUserId),
      sessionDate: form.sessionDate,
      startTime: form.startTime,
      endTime: form.endTime,
      room: form.room.trim(),
    };

    const ok = await save.run(
      async () => {
        await createLecture(input);
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setErrors(apiError.details);
        }
      },
    );

    if (ok) {
      setFormOpen(false);
      list.reload();
    }
  };

  const canOpenRoster = (row: Lecture): boolean =>
    row.status === "SCHEDULED" &&
    (user?.role !== "FACULTY" || row.facultyUserId === user.id);

  const columns: ReadonlyArray<Column<Lecture>> = [
    {
      key: "session",
      header: "Session",
      sortField: "sessionDate",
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
    {
      key: "section",
      header: "Section",
      render: (row) => (
        <div>
          <p>{row.sectionName}</p>
          <p className="text-xs text-slate-500">{row.batchName}</p>
        </div>
      ),
    },
    { key: "faculty", header: "Faculty", render: (row) => row.facultyName },
    { key: "room", header: "Room", render: (row) => row.room },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <div>
          <StatusBadge tone={LECTURE_STATUS_TONES[row.status]}>
            {LECTURE_STATUS_LABELS[row.status]}
          </StatusBadge>
          {row.cancelledReason !== null ? (
            <p className="mt-1 max-w-[14rem] text-xs text-slate-500">
              {row.cancelledReason}
            </p>
          ) : null}
        </div>
      ),
    },
    {
      key: "attendance",
      header: "Attendance",
      render: (row) =>
        row.status === "CANCELLED" ? (
          <span className="text-xs text-slate-400">Cancelled</span>
        ) : canOpenRoster(row) ? (
          <Link
            to={`/lectures/${row.id}/attendance`}
            className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
          >
            Attendance sheet
          </Link>
        ) : (
          <span className="text-xs text-slate-400">Other faculty</span>
        ),
    },
    {
      key: "actions",
      header: "Schedule",
      className: "text-right",
      render: (row) => (
        <div className="flex flex-wrap justify-end gap-3">
          {canSchedule && row.status === "SCHEDULED" ? (
            <>
              <Button
                variant="link"
                onClick={() => setRescheduleTarget(row)}
                aria-label={`Reschedule the lecture of ${row.subjectCode} on ${formatDate(row.sessionDate)}`}
              >
                Reschedule
              </Button>
              <Button
                variant="linkDanger"
                onClick={() => setCancelTarget(row)}
                aria-label={`Cancel the lecture of ${row.subjectCode} on ${formatDate(row.sessionDate)}`}
              >
                Cancel
              </Button>
            </>
          ) : null}
          <Button
            variant="link"
            onClick={() => setHistoryTarget(row)}
            aria-label={`Change history of the lecture of ${row.subjectCode} on ${formatDate(row.sessionDate)}`}
          >
            History
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Lectures"
        description="Scheduled sessions per subject and section. Attendance is marked once per lecture, then corrected with a reason. A single session can be cancelled or moved; both require a reason and keep their history."
        actions={
          canSchedule ? (
            <Button variant="primary" onClick={openCreate}>
              New lecture
            </Button>
          ) : undefined
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="lecture-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search subject, room or faculty"
          />
          <DateFilter
            id="lecture-from"
            label="From"
            value={list.query.filters.from ?? ""}
            onChange={(value) => list.setFilter("from", value)}
          />
          <DateFilter
            id="lecture-to"
            label="To"
            value={list.query.filters.to ?? ""}
            onChange={(value) => list.setFilter("to", value)}
          />
          <ParentFilter
            id="lecture-subject-filter"
            label="Subject"
            allLabel="All subjects"
            value={list.query.filters.subjectId ?? ""}
            options={subjects.options}
            onChange={(value) => list.setFilter("subjectId", value)}
          />
          <ParentFilter
            id="lecture-section-filter"
            label="Section"
            allLabel="All sections"
            value={list.query.filters.sectionId ?? ""}
            options={sections.options}
            onChange={(value) => list.setFilter("sectionId", value)}
          />
          {canSchedule ? (
            <ParentFilter
              id="lecture-faculty-filter"
              label="Faculty"
              allLabel="All faculty"
              value={list.query.filters.facultyUserId ?? ""}
              options={faculty.options}
              onChange={(value) => list.setFilter("facultyUserId", value)}
            />
          ) : null}
        </div>

        <LookupError
          sources={[
            {
              label: "subjects",
              error: subjects.error,
              reload: subjects.reload,
            },
            {
              label: "sections",
              error: sections.error,
              reload: sections.reload,
            },
            {
              label: "faculty",
              error: faculty.error,
              reload: faculty.reload,
            },
          ]}
        />

        {list.error !== null ? (
          <div className="px-4 py-3">
            <ErrorBanner message={list.error.message} onRetry={list.reload} />
          </div>
        ) : (
          <>
            {list.data !== null &&
            !list.loading &&
            list.data.content.length === 0 ? (
              <EmptyState
                title="No lectures match these filters"
                description={
                  canSchedule
                    ? "Schedule a lecture for an existing faculty allocation, or widen the date range."
                    : "Nothing has been scheduled for you in this range yet."
                }
                action={
                  canSchedule ? (
                    <Button variant="primary" onClick={openCreate}>
                      New lecture
                    </Button>
                  ) : undefined
                }
              />
            ) : (
              <DataTable
                caption="Lecture sessions"
                columns={columns}
                rows={list.data?.content ?? []}
                getRowKey={(row) => row.id}
                sort={list.query.sort}
                onSort={list.setSort}
                loading={list.loading}
              />
            )}
            {list.data !== null ? (
              <Pagination
                page={list.data.page}
                totalPages={list.data.totalPages}
                totalElements={list.data.totalElements}
                first={list.data.first}
                last={list.data.last}
                disabled={list.loading}
                onPageChange={list.setPage}
              />
            ) : null}
          </>
        )}
      </section>

      <Modal
        open={formOpen}
        title="New lecture"
        description="The faculty member must already be allocated to this subject, section and academic year."
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="lecture-form"
              variant="primary"
              disabled={save.pending}
            >
              {save.pending ? "Scheduling." : "Schedule"}
            </Button>
          </>
        }
      >
        {save.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={save.error} />
          </div>
        ) : null}
        <form
          id="lecture-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="lecture-subject"
            label="Subject"
            value={form.subjectId}
            options={subjects.options}
            placeholder={
              subjects.loading ? "Loading subjects." : "Select a subject"
            }
            disabled={subjects.loading}
            onChange={(value) => setForm({ ...form, subjectId: value })}
            error={errors.subjectId}
            required
          />
          <SelectField
            id="lecture-section"
            label="Section"
            value={form.sectionId}
            options={sections.options}
            placeholder={
              sections.loading ? "Loading sections." : "Select a section"
            }
            disabled={sections.loading}
            onChange={(value) => setForm({ ...form, sectionId: value })}
            error={errors.sectionId}
            required
          />
          <SelectField
            id="lecture-faculty"
            label="Faculty"
            value={form.facultyUserId}
            options={faculty.options}
            placeholder={
              faculty.loading ? "Loading faculty." : "Select a faculty member"
            }
            disabled={faculty.loading}
            onChange={(value) => setForm({ ...form, facultyUserId: value })}
            error={errors.facultyUserId}
            hint="Only active faculty accounts with a matching allocation are accepted."
            required
          />
          <TextField
            id="lecture-date"
            label="Session date"
            type="date"
            value={form.sessionDate}
            onChange={(value) => setForm({ ...form, sessionDate: value })}
            error={errors.sessionDate}
            required
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField
              id="lecture-start"
              label="Start time"
              type="time"
              value={form.startTime}
              onChange={(value) => setForm({ ...form, startTime: value })}
              error={errors.startTime}
              required
            />
            <TextField
              id="lecture-end"
              label="End time"
              type="time"
              value={form.endTime}
              onChange={(value) => setForm({ ...form, endTime: value })}
              error={errors.endTime}
              required
            />
          </div>
          <TextField
            id="lecture-room"
            label="Room"
            value={form.room}
            onChange={(value) => setForm({ ...form, room: value })}
            error={errors.room}
            placeholder="Room 12"
            required
          />
        </form>
      </Modal>
      {cancelTarget !== null ? (
        <CancelLectureModal
          lecture={cancelTarget}
          onClose={() => setCancelTarget(null)}
          onDone={() => {
            setCancelTarget(null);
            list.reload();
          }}
        />
      ) : null}

      {rescheduleTarget !== null ? (
        <RescheduleLectureModal
          lecture={rescheduleTarget}
          onClose={() => setRescheduleTarget(null)}
          onDone={() => {
            setRescheduleTarget(null);
            list.reload();
          }}
        />
      ) : null}

      {historyTarget !== null ? (
        <LectureHistoryModal
          lecture={historyTarget}
          onClose={() => setHistoryTarget(null)}
        />
      ) : null}
    </div>
  );
}

interface LectureChangeModalProps {
  lecture: Lecture;
  onClose: () => void;
  onDone: () => void;
}

function LectureSummary({ lecture }: { lecture: Lecture }) {
  return (
    <dl className="grid gap-3 sm:grid-cols-2">
      <div>
        <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">
          Subject
        </dt>
        <dd className="mt-0.5 text-sm text-slate-800">
          {lecture.subjectCode} - {lecture.subjectName}
        </dd>
      </div>
      <div>
        <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">
          Section
        </dt>
        <dd className="mt-0.5 text-sm text-slate-800">
          {lecture.sectionName} ({lecture.batchName})
        </dd>
      </div>
      <div>
        <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">
          Session
        </dt>
        <dd className="mt-0.5 text-sm text-slate-800">
          {formatDate(lecture.sessionDate)}, {formatTime(lecture.startTime)} -{" "}
          {formatTime(lecture.endTime)}
        </dd>
      </div>
      <div>
        <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">
          Faculty and room
        </dt>
        <dd className="mt-0.5 text-sm text-slate-800">
          {lecture.facultyName}, room {lecture.room}
        </dd>
      </div>
    </dl>
  );
}

function CancelLectureModal({
  lecture,
  onClose,
  onDone,
}: LectureChangeModalProps) {
  const fieldId = useId();
  const [reason, setReason] = useState("");
  const [error, setError] = useState<string | null>(null);
  const submit = useSubmit();

  const confirm = async () => {
    const trimmed = reason.trim();
    if (trimmed === "") {
      setError("A cancellation reason is required");
      return;
    }
    if (trimmed.length > 400) {
      setError("The reason must be at most 400 characters");
      return;
    }
    setError(null);
    const ok = await submit.run(async () => {
      await cancelLecture(lecture.id, { reason: trimmed });
    });
    if (ok) {
      onDone();
    }
  };

  return (
    <Modal
      open
      title="Cancel this lecture?"
      description="Students and the assigned faculty are notified. Once attendance has been marked the lecture can no longer be cancelled."
      onClose={onClose}
      footer={
        <>
          <Button
            variant="secondary"
            onClick={onClose}
            disabled={submit.pending}
          >
            Keep lecture
          </Button>
          <Button
            variant="danger"
            onClick={() => void confirm()}
            disabled={submit.pending}
          >
            {submit.pending ? "Cancelling." : "Cancel lecture"}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <LectureSummary lecture={lecture} />
        {submit.error !== null ? <ErrorBanner message={submit.error} /> : null}
        <TextareaField
          id={`${fieldId}-cancel-reason`}
          label="Reason"
          required
          rows={4}
          value={reason}
          placeholder="Why is this lecture not happening?"
          error={error ?? undefined}
          onChange={setReason}
        />
      </div>
    </Modal>
  );
}

interface RescheduleForm {
  sessionDate: string;
  startTime: string;
  endTime: string;
  room: string;
  reason: string;
}

function RescheduleLectureModal({
  lecture,
  onClose,
  onDone,
}: LectureChangeModalProps) {
  const fieldId = useId();
  const [form, setForm] = useState<RescheduleForm>({
    sessionDate: lecture.sessionDate,
    startTime: formatTime(lecture.startTime),
    endTime: formatTime(lecture.endTime),
    room: lecture.room,
    reason: "",
  });
  const [errors, setErrors] = useState<FieldErrors>({});
  const submit = useSubmit();

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["sessionDate", validateIsoDate(form.sessionDate, "Session date")],
      ["startTime", validateTime(form.startTime, "Start time")],
      ["endTime", validateTime(form.endTime, "End time")],
      ["room", requireText(form.room, "Room", 60)],
      ["reason", requireText(form.reason, "Reason", 400)],
    ]);
    if (nextErrors.endTime === undefined && form.endTime <= form.startTime) {
      nextErrors.endTime = "End time must be after the start time.";
    }
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const ok = await submit.run(
      async () => {
        await rescheduleLecture(lecture.id, {
          sessionDate: form.sessionDate,
          startTime: form.startTime,
          endTime: form.endTime,
          room: form.room.trim(),
          reason: form.reason.trim(),
        });
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setErrors(apiError.details);
        }
      },
    );

    if (ok) {
      onDone();
    }
  };

  return (
    <Modal
      open
      title="Reschedule this lecture"
      description="Teacher, room and section clashes are re-checked. The previous values stay in the change history."
      size="lg"
      onClose={onClose}
      footer={
        <>
          <Button
            variant="secondary"
            onClick={onClose}
            disabled={submit.pending}
          >
            Cancel
          </Button>
          <Button
            type="submit"
            form="lecture-reschedule-form"
            variant="primary"
            disabled={submit.pending}
          >
            {submit.pending ? "Moving." : "Move lecture"}
          </Button>
        </>
      }
    >
      {submit.error !== null ? (
        <div className="mb-4">
          <ErrorBanner message={submit.error} />
        </div>
      ) : null}
      <form
        id="lecture-reschedule-form"
        className="space-y-4"
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
      >
        <LectureSummary lecture={lecture} />
        <TextField
          id={`${fieldId}-reschedule-date`}
          label="New session date"
          type="date"
          value={form.sessionDate}
          onChange={(value) => setForm({ ...form, sessionDate: value })}
          error={errors.sessionDate}
          required
        />
        <div className="grid gap-4 sm:grid-cols-2">
          <TextField
            id={`${fieldId}-reschedule-start`}
            label="Start time"
            type="time"
            value={form.startTime}
            onChange={(value) => setForm({ ...form, startTime: value })}
            error={errors.startTime}
            required
          />
          <TextField
            id={`${fieldId}-reschedule-end`}
            label="End time"
            type="time"
            value={form.endTime}
            onChange={(value) => setForm({ ...form, endTime: value })}
            error={errors.endTime}
            required
          />
        </div>
        <TextField
          id={`${fieldId}-reschedule-room`}
          label="Room"
          value={form.room}
          onChange={(value) => setForm({ ...form, room: value })}
          error={errors.room}
          required
        />
        <TextareaField
          id={`${fieldId}-reschedule-reason`}
          label="Reason"
          required
          rows={3}
          value={form.reason}
          placeholder="Why is this lecture moving?"
          error={errors.reason}
          onChange={(value) => setForm({ ...form, reason: value })}
        />
      </form>
    </Modal>
  );
}

interface LectureHistoryModalProps {
  lecture: Lecture;
  onClose: () => void;
}

function LectureHistoryModal({ lecture, onClose }: LectureHistoryModalProps) {
  const history = useAsyncResource<LectureChange[]>(
    () => listLectureChanges(lecture.id),
    String(lecture.id),
  );

  return (
    <Modal
      open
      title="Change history"
      description={`${lecture.subjectCode} - ${lecture.sectionName}, ${formatDate(
        lecture.sessionDate,
      )} at ${formatTime(lecture.startTime)}`}
      size="lg"
      onClose={onClose}
      footer={
        <Button variant="secondary" onClick={onClose}>
          Close
        </Button>
      }
    >
      {history.error !== null ? (
        <ErrorBanner message={history.error.message} onRetry={history.reload} />
      ) : history.data === null ? (
        <LoadingState label="Loading the change history." />
      ) : history.data.length === 0 ? (
        <p className="py-6 text-center text-sm text-slate-500">
          Nothing has changed since this lecture was scheduled.
        </p>
      ) : (
        <ol className="space-y-3">
          {history.data.map((change) => (
            <li
              key={change.id}
              className="rounded-md border border-slate-200 bg-slate-50 p-3"
            >
              <div className="flex flex-wrap items-center justify-between gap-2">
                <StatusBadge
                  tone={change.changeType === "CANCELLED" ? "danger" : "info"}
                >
                  {change.changeType === "CANCELLED"
                    ? "Cancelled"
                    : "Rescheduled"}
                </StatusBadge>
                <span className="text-xs text-slate-500">
                  {formatDateTime(change.changedAt)} by {change.changedByName}
                </span>
              </div>
              <p className="mt-2 text-sm text-slate-700">{change.reason}</p>
              {change.changeType === "RESCHEDULED" ? (
                <p className="mt-1 text-xs text-slate-500">
                  {formatDate(change.previousDate)}{" "}
                  {formatTime(change.previousStartTime)}-
                  {formatTime(change.previousEndTime)} in room{" "}
                  {change.previousRoom ?? "-"} became{" "}
                  {formatDate(change.newDate)} {formatTime(change.newStartTime)}
                  -{formatTime(change.newEndTime)} in room{" "}
                  {change.newRoom ?? "-"}.
                </p>
              ) : null}
            </li>
          ))}
        </ol>
      )}
    </Modal>
  );
}
