/**
 * The coordinator's weekly-pattern editor: one timetable per section, built as a
 * draft, then published. Publishing is the only way to create lectures, and a
 * published week is frozen - corrections happen on the lecture list.
 */

import { useId, useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import type {
  PublishResult,
  Timetable,
  TimetableDetail,
  TimetableSlot,
  TimetableSlotInput,
  TimetableStatus,
} from "../api/types";
import {
  addTimetableSlot,
  createTimetable,
  getTimetable,
  listTimetables,
  publishTimetable,
  removeTimetableSlot,
  updateTimetableSlot,
} from "../api/resources";
import { useAuth } from "../auth/useAuth";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ParentFilter, SearchInput } from "../components/Filters";
import { SelectField, TextField } from "../components/FormField";
import { LoadingState } from "../components/LoadingState";
import { LookupError } from "../components/LookupError";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import { TimetableGrid } from "../components/TimetableGrid";
import {
  DAY_OPTIONS,
  TIMETABLE_STATUS_LABELS,
  TIMETABLE_STATUS_OPTIONS,
  TIMETABLE_STATUS_TONES,
  dayLabel,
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
import { slotTimeLabel } from "../lib/timetable";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useOptions } from "../lib/useOptions";
import type { OptionsState } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  toInteger,
  validatePositiveId,
  validateTime,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface SlotForm {
  subjectId: string;
  facultyUserId: string;
  dayOfWeek: string;
  startTime: string;
  endTime: string;
  room: string;
}

const EMPTY_SLOT_FORM: SlotForm = {
  subjectId: "",
  facultyUserId: "",
  dayOfWeek: "1",
  startTime: "",
  endTime: "",
  room: "",
};

function slotToForm(slot: TimetableSlot): SlotForm {
  return {
    subjectId: String(slot.subjectId),
    facultyUserId: String(slot.facultyUserId),
    dayOfWeek: String(slot.dayOfWeek),
    startTime: formatTime(slot.startTime),
    endTime: formatTime(slot.endTime),
    room: slot.room,
  };
}

function toStatusFilter(value: string): TimetableStatus | undefined {
  const match = TIMETABLE_STATUS_OPTIONS.find(
    (option) => option.value === value,
  );
  return match?.value;
}

/** An empty filter means "do not send the parameter at all". */
function numericFilter(value: string | undefined): number | undefined {
  return value === undefined || value === "" ? undefined : Number(value);
}

export function TimetablePage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "SUPER_ADMIN";

  const sections = useOptions(loadSectionOptions);
  const subjects = useOptions(loadSubjectOptions);
  // The coordinator may not read the user table, so it derives the faculty list
  // from active allocations - exactly the condition a slot has to satisfy.
  const faculty = useOptions(
    isAdmin ? loadFacultyOptions : loadAssignedFacultyOptions,
  );

  const list = useResourceList<Timetable>(
    (query) =>
      listTimetables({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        status: toStatusFilter(query.filters.status ?? ""),
        sectionId: numericFilter(query.filters.sectionId),
      }),
    { sort: "section.name:asc" },
  );

  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [createSectionId, setCreateSectionId] = useState("");
  const [createErrors, setCreateErrors] = useState<FieldErrors>({});
  const create = useSubmit();

  const openCreate = () => {
    setCreateSectionId("");
    setCreateErrors({});
    create.clearError();
    setCreateOpen(true);
  };

  const handleCreate = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["sectionId", validatePositiveId(createSectionId, "Section")],
    ]);
    setCreateErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const created: { value: Timetable | null } = { value: null };
    const ok = await create.run(
      async () => {
        created.value = await createTimetable({
          sectionId: toInteger(createSectionId),
        });
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setCreateErrors(apiError.details);
        }
      },
    );

    if (ok && created.value !== null) {
      const timetable = created.value;
      setCreateOpen(false);
      list.reload();
      setSelectedId(timetable.id);
    }
  };

  const columns: ReadonlyArray<Column<Timetable>> = [
    {
      key: "section",
      header: "Section",
      sortField: "section.name",
      render: (row) => (
        <div>
          <p className="font-medium text-slate-900">{row.sectionName}</p>
          <p className="text-xs text-slate-500">{row.batchName}</p>
        </div>
      ),
    },
    {
      key: "course",
      header: "Course",
      render: (row) => (
        <div>
          <p>{row.courseName}</p>
          <p className="text-xs text-slate-500">{row.courseCode}</p>
        </div>
      ),
    },
    {
      key: "year",
      header: "Academic year",
      render: (row) => row.academicYearCode,
    },
    {
      key: "status",
      header: "Status",
      sortField: "status",
      render: (row) => (
        <StatusBadge tone={TIMETABLE_STATUS_TONES[row.status]}>
          {TIMETABLE_STATUS_LABELS[row.status]}
        </StatusBadge>
      ),
    },
    {
      key: "slots",
      header: "Classes",
      render: (row) => (
        <div>
          <p>
            {row.slotCount} {row.slotCount === 1 ? "class" : "classes"}
          </p>
          <p className="text-xs text-slate-500">
            {row.publishedAt === null
              ? "Not published"
              : `Published ${formatDate(row.publishedAt)}`}
          </p>
        </div>
      ),
    },
    {
      key: "actions",
      header: "Week",
      className: "text-right",
      render: (row) => (
        <Button
          variant="link"
          onClick={() => setSelectedId(row.id)}
          aria-label={`Open the timetable of ${row.sectionName}`}
        >
          {selectedId === row.id ? "Editing" : "Open"}
        </Button>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Timetable"
        description="One weekly pattern per section. A draft can be edited freely; publishing generates the lectures for the configured horizon and freezes the pattern."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New timetable
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="timetable-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search section, batch, course"
          />
          <ParentFilter
            id="timetable-status-filter"
            label="Status"
            allLabel="All statuses"
            value={list.query.filters.status ?? ""}
            options={TIMETABLE_STATUS_OPTIONS}
            onChange={(value) => list.setFilter("status", value)}
          />
          <ParentFilter
            id="timetable-section-filter"
            label="Section"
            allLabel="All sections"
            value={list.query.filters.sectionId ?? ""}
            options={sections.options}
            onChange={(value) => list.setFilter("sectionId", value)}
          />
        </div>

        <LookupError
          sources={[
            {
              label: "sections",
              error: sections.error,
              reload: sections.reload,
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
                title="No timetables match these filters"
                description="Create a draft for a section, add its weekly classes, then publish it."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New timetable
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Section timetables"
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

      {selectedId === null ? (
        <p className="mt-4 text-sm text-slate-500">
          Open a timetable to edit its weekly classes, or create a new draft.
        </p>
      ) : (
        <TimetableEditor
          timetableId={selectedId}
          subjects={subjects}
          faculty={faculty}
          onClose={() => setSelectedId(null)}
          onChanged={list.reload}
        />
      )}

      <Modal
        open={createOpen}
        title="New timetable"
        description="A section has at most one weekly pattern. It starts as a draft and holds no lectures until you publish it."
        onClose={() => setCreateOpen(false)}
        footer={
          <>
            <Button
              onClick={() => setCreateOpen(false)}
              disabled={create.pending}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              form="timetable-create-form"
              variant="primary"
              disabled={create.pending}
            >
              {create.pending ? "Creating." : "Create draft"}
            </Button>
          </>
        }
      >
        {create.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={create.error} />
          </div>
        ) : null}
        <form
          id="timetable-create-form"
          className="space-y-4"
          onSubmit={(event) => void handleCreate(event)}
          noValidate
        >
          <SelectField
            id="timetable-create-section"
            label="Section"
            value={createSectionId}
            options={sections.options}
            placeholder={
              sections.loading ? "Loading sections." : "Select a section"
            }
            disabled={sections.loading}
            onChange={setCreateSectionId}
            error={createErrors.sectionId}
            hint="Sections that already have a timetable are refused by the server."
            required
          />
        </form>
      </Modal>
    </div>
  );
}

interface TimetableEditorProps {
  timetableId: number;
  subjects: OptionsState;
  faculty: OptionsState;
  onClose: () => void;
  onChanged: () => void;
}

function TimetableEditor({
  timetableId,
  subjects,
  faculty,
  onClose,
  onChanged,
}: TimetableEditorProps) {
  const fieldPrefix = useId();
  const detail = useAsyncResource<TimetableDetail>(
    () => getTimetable(timetableId),
    String(timetableId),
  );

  const [slotOpen, setSlotOpen] = useState(false);
  const [editingSlotId, setEditingSlotId] = useState<number | null>(null);
  const [slotForm, setSlotForm] = useState<SlotForm>(EMPTY_SLOT_FORM);
  const [slotErrors, setSlotErrors] = useState<FieldErrors>({});
  const [removeTarget, setRemoveTarget] = useState<TimetableSlot | null>(null);
  const [publishOpen, setPublishOpen] = useState(false);
  const [publishResult, setPublishResult] = useState<PublishResult | null>(
    null,
  );

  const save = useSubmit();
  const remove = useSubmit();
  const publish = useSubmit();

  const openAddSlot = () => {
    setEditingSlotId(null);
    setSlotForm(EMPTY_SLOT_FORM);
    setSlotErrors({});
    save.clearError();
    setSlotOpen(true);
  };

  const openEditSlot = (slot: TimetableSlot) => {
    setEditingSlotId(slot.id);
    setSlotForm(slotToForm(slot));
    setSlotErrors({});
    save.clearError();
    setSlotOpen(true);
  };

  const handleSlotSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["subjectId", validatePositiveId(slotForm.subjectId, "Subject")],
      ["facultyUserId", validatePositiveId(slotForm.facultyUserId, "Faculty")],
      ["startTime", validateTime(slotForm.startTime, "Start time")],
      ["endTime", validateTime(slotForm.endTime, "End time")],
      ["room", requireText(slotForm.room, "Room", 60)],
    ]);
    if (
      nextErrors.endTime === undefined &&
      slotForm.endTime <= slotForm.startTime
    ) {
      nextErrors.endTime = "End time must be after the start time.";
    }
    setSlotErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: TimetableSlotInput = {
      subjectId: toInteger(slotForm.subjectId),
      facultyUserId: toInteger(slotForm.facultyUserId),
      dayOfWeek: toInteger(slotForm.dayOfWeek),
      startTime: slotForm.startTime,
      endTime: slotForm.endTime,
      room: slotForm.room.trim(),
    };

    const ok = await save.run(
      async () => {
        if (editingSlotId === null) {
          await addTimetableSlot(timetableId, input);
        } else {
          await updateTimetableSlot(timetableId, editingSlotId, input);
        }
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setSlotErrors(apiError.details);
        }
      },
    );

    if (ok) {
      setSlotOpen(false);
      detail.reload();
      onChanged();
    }
  };

  const confirmRemove = async () => {
    if (removeTarget === null) {
      return;
    }
    const ok = await remove.run(async () => {
      await removeTimetableSlot(timetableId, removeTarget.id);
    });
    if (ok) {
      setRemoveTarget(null);
      detail.reload();
      onChanged();
    }
  };

  const confirmPublish = async () => {
    const ok = await publish.run(async () => {
      const result = await publishTimetable(timetableId);
      setPublishResult(result);
    });
    if (ok) {
      setPublishOpen(false);
      detail.reload();
      onChanged();
    }
  };

  if (detail.data === null) {
    return (
      <section className="mt-6 rounded-lg border border-slate-200 bg-white shadow-sm">
        <header className="flex items-start justify-between gap-3 border-b border-slate-200 px-4 py-3">
          <h2 className="text-base font-semibold text-slate-900">
            Weekly timetable
          </h2>
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </header>
        {detail.error !== null ? (
          <div className="px-4 py-3">
            <ErrorBanner
              message={detail.error.message}
              onRetry={detail.reload}
            />
          </div>
        ) : (
          <LoadingState label="Loading the week." />
        )}
      </section>
    );
  }

  const timetable = detail.data.timetable;
  const slots = detail.data.slots;
  const isDraft = timetable.status === "DRAFT";

  return (
    <section className="mt-6 rounded-lg border border-slate-200 bg-white shadow-sm">
      <header className="flex flex-wrap items-start justify-between gap-3 border-b border-slate-200 px-4 py-3">
        <div>
          <div className="flex flex-wrap items-center gap-2">
            <h2 className="text-base font-semibold text-slate-900">
              {timetable.sectionName}
            </h2>
            <StatusBadge tone={TIMETABLE_STATUS_TONES[timetable.status]}>
              {TIMETABLE_STATUS_LABELS[timetable.status]}
            </StatusBadge>
          </div>
          <p className="mt-1 text-xs text-slate-500">
            {timetable.batchName} · {timetable.courseCode} ·{" "}
            {timetable.academicYearCode}
          </p>
          {timetable.publishedAt !== null ? (
            <p className="mt-1 text-xs text-slate-500">
              Published {formatDateTime(timetable.publishedAt)}
              {timetable.publishedByName === null
                ? ""
                : ` by ${timetable.publishedByName}`}
            </p>
          ) : null}
        </div>
        <div className="flex flex-wrap gap-2">
          {isDraft ? (
            <>
              <Button variant="primary" onClick={openAddSlot}>
                Add class
              </Button>
              <Button
                onClick={() => {
                  publish.clearError();
                  setPublishOpen(true);
                }}
                disabled={slots.length === 0}
              >
                Publish week
              </Button>
            </>
          ) : null}
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </div>
      </header>

      {publishResult !== null ? (
        <div
          role="status"
          className="border-b border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800"
        >
          <p className="font-medium">
            Published: {publishResult.generatedSessions} session
            {publishResult.generatedSessions === 1 ? "" : "s"} created,{" "}
            {publishResult.skippedSessions} skipped.
          </p>
          <p className="mt-1 text-xs">
            Window {formatDate(publishResult.windowStart)} -{" "}
            {formatDate(publishResult.windowEnd)} from {publishResult.slotCount}{" "}
            weekly class
            {publishResult.slotCount === 1 ? "" : "es"}. Dates that already held
            a lecture for the section, teacher or room were skipped.
          </p>
        </div>
      ) : null}

      {isDraft ? (
        <p className="border-b border-slate-100 bg-slate-50 px-4 py-2 text-xs text-slate-600">
          Draft: classes can be added, moved and removed. Publishing creates the
          lectures and freezes this pattern.
        </p>
      ) : (
        <p className="border-b border-slate-100 bg-slate-50 px-4 py-2 text-xs text-slate-600">
          Published: the pattern is frozen. Change a single session with Cancel
          or Reschedule on the lecture list.
        </p>
      )}

      <TimetableGrid
        slots={slots}
        renderSlotActions={
          isDraft
            ? (slot) => (
                <>
                  <Button
                    variant="link"
                    onClick={() => openEditSlot(slot)}
                    aria-label={`Edit ${slot.subjectCode} on ${slot.dayName}`}
                  >
                    Edit
                  </Button>
                  <Button
                    variant="linkDanger"
                    onClick={() => {
                      remove.clearError();
                      setRemoveTarget(slot);
                    }}
                    aria-label={`Remove ${slot.subjectCode} on ${slot.dayName}`}
                  >
                    Remove
                  </Button>
                </>
              )
            : undefined
        }
      />

      <Modal
        open={slotOpen}
        title={editingSlotId === null ? "Add a weekly class" : "Edit class"}
        description="The teacher must already be allocated to this subject and section for the academic year."
        size="lg"
        onClose={() => setSlotOpen(false)}
        footer={
          <>
            <Button onClick={() => setSlotOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="timetable-slot-form"
              variant="primary"
              disabled={save.pending}
            >
              {save.pending
                ? "Saving."
                : editingSlotId === null
                  ? "Add class"
                  : "Save class"}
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
          id="timetable-slot-form"
          className="space-y-4"
          onSubmit={(event) => void handleSlotSubmit(event)}
          noValidate
        >
          <SelectField
            id={`${fieldPrefix}-slot-subject`}
            label="Subject"
            value={slotForm.subjectId}
            options={subjects.options}
            placeholder={
              subjects.loading ? "Loading subjects." : "Select a subject"
            }
            disabled={subjects.loading}
            onChange={(value) => setSlotForm({ ...slotForm, subjectId: value })}
            error={slotErrors.subjectId}
            required
          />
          <SelectField
            id={`${fieldPrefix}-slot-faculty`}
            label="Faculty"
            value={slotForm.facultyUserId}
            options={faculty.options}
            placeholder={
              faculty.loading ? "Loading faculty." : "Select a faculty member"
            }
            disabled={faculty.loading}
            onChange={(value) =>
              setSlotForm({ ...slotForm, facultyUserId: value })
            }
            error={slotErrors.facultyUserId}
            required
          />
          <SelectField
            id={`${fieldPrefix}-slot-day`}
            label="Day"
            value={slotForm.dayOfWeek}
            options={DAY_OPTIONS}
            onChange={(value) => setSlotForm({ ...slotForm, dayOfWeek: value })}
            hint={`Monday to Saturday are grid columns; ${dayLabel(7)} appears only when used.`}
            required
          />
          <div className="grid gap-4 sm:grid-cols-2">
            <TextField
              id={`${fieldPrefix}-slot-start`}
              label="Start time"
              type="time"
              value={slotForm.startTime}
              onChange={(value) =>
                setSlotForm({ ...slotForm, startTime: value })
              }
              error={slotErrors.startTime}
              required
            />
            <TextField
              id={`${fieldPrefix}-slot-end`}
              label="End time"
              type="time"
              value={slotForm.endTime}
              onChange={(value) => setSlotForm({ ...slotForm, endTime: value })}
              error={slotErrors.endTime}
              required
            />
          </div>
          <TextField
            id={`${fieldPrefix}-slot-room`}
            label="Room"
            value={slotForm.room}
            onChange={(value) => setSlotForm({ ...slotForm, room: value })}
            error={slotErrors.room}
            hint="Faculty, room and section clashes are refused; back-to-back classes are allowed."
            placeholder="Room 12"
            required
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={removeTarget !== null}
        title="Remove this class?"
        message={
          removeTarget === null
            ? ""
            : `${removeTarget.subjectCode} on ${removeTarget.dayName} at ${slotTimeLabel(
                removeTarget,
              )} in room ${removeTarget.room} leaves the weekly pattern. Drafts hold no lectures, so nothing else changes.`
        }
        confirmLabel="Remove class"
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmRemove()}
        onCancel={() => {
          setRemoveTarget(null);
          remove.clearError();
        }}
      />

      <ConfirmDialog
        open={publishOpen}
        title="Publish this week?"
        message={`${slots.length} weekly class${
          slots.length === 1 ? "" : "es"
        } for ${timetable.sectionName} will be materialised into lectures for the configured horizon, clipped to academic year ${timetable.academicYearCode}. Publishing is one-way in this phase: the pattern freezes and single sessions are corrected with cancel or reschedule.`}
        confirmLabel="Publish week"
        pending={publish.pending}
        error={publish.error}
        destructive={false}
        onConfirm={() => void confirmPublish()}
        onCancel={() => {
          setPublishOpen(false);
          publish.clearError();
        }}
      />
    </section>
  );
}
