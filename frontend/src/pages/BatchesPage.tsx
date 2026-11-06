import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Batch, BatchInput } from "../api/types";
import {
  createBatch,
  deleteBatch,
  listBatches,
  setBatchStatus,
  updateBatch,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import {
  ActiveFilterSelect,
  ParentFilter,
  SearchInput,
} from "../components/Filters";
import {
  CheckboxField,
  NumberField,
  SelectField,
  TextField,
} from "../components/FormField";
import { LookupError } from "../components/LookupError";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import { activeLabel } from "../lib/labels";
import {
  loadAcademicYearOptions,
  loadCourseOptions,
} from "../lib/optionSources";
import { activeToParam } from "../lib/query";
import { useOptions } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  toInteger,
  validatePositiveId,
  validateSeatLimit,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface BatchForm {
  courseId: string;
  academicYearId: string;
  name: string;
  seatLimit: string;
  active: boolean;
}

const EMPTY_FORM: BatchForm = {
  courseId: "",
  academicYearId: "",
  name: "",
  seatLimit: "60",
  active: true,
};

export function BatchesPage() {
  const courses = useOptions(loadCourseOptions);
  const academicYears = useOptions(loadAcademicYearOptions);

  const list = useResourceList<Batch>((query) =>
    listBatches({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      courseId:
        query.filters.courseId === undefined || query.filters.courseId === ""
          ? undefined
          : Number(query.filters.courseId),
      academicYearId:
        query.filters.academicYearId === undefined ||
        query.filters.academicYearId === ""
          ? undefined
          : Number(query.filters.academicYearId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Batch | null>(null);
  const [form, setForm] = useState<BatchForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Batch | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Batch) => {
    setEditing(row);
    setForm({
      courseId: String(row.courseId),
      academicYearId: String(row.academicYearId),
      name: row.name,
      seatLimit: String(row.seatLimit),
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["courseId", validatePositiveId(form.courseId, "Course")],
      [
        "academicYearId",
        validatePositiveId(form.academicYearId, "Academic year"),
      ],
      ["name", requireText(form.name, "Name", 120)],
      ["seatLimit", validateSeatLimit(form.seatLimit)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: BatchInput = {
      courseId: toInteger(form.courseId),
      academicYearId: toInteger(form.academicYearId),
      name: form.name.trim(),
      seatLimit: toInteger(form.seatLimit),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createBatch(input);
        } else {
          await updateBatch(editing.id, input);
        }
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

  const toggleStatus = async (row: Batch) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setBatchStatus(row.id, !row.active);
      list.reload();
    } catch (cause) {
      setActionError(toApiRequestError(cause).message);
    } finally {
      setStatusPendingId(null);
    }
  };

  const confirmDelete = async () => {
    if (deleteTarget === null) {
      return;
    }
    const ok = await remove.run(() => deleteBatch(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Batch>> = [
    {
      key: "name",
      header: "Batch",
      sortField: "name",
      render: (row) => row.name,
    },
    {
      key: "course",
      header: "Course",
      render: (row) => `${row.courseCode} · ${row.courseName}`,
    },
    {
      key: "academicYear",
      header: "Academic year",
      render: (row) => (
        <span className="font-mono text-xs">{row.academicYearCode}</span>
      ),
    },
    {
      key: "seatLimit",
      header: "Seat limit",
      render: (row) => row.seatLimit,
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusBadge tone={row.active ? "success" : "neutral"}>
          {activeLabel(row.active)}
        </StatusBadge>
      ),
    },
    {
      key: "actions",
      header: "Actions",
      className: "text-right",
      render: (row) => (
        <div className="flex justify-end gap-3">
          <Button
            variant="link"
            onClick={() => openEdit(row)}
            aria-label={`Edit ${row.name}`}
          >
            Edit
          </Button>
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.active ? "Deactivate" : "Activate"} ${row.name}`}
          >
            {row.active ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete ${row.name}`}
          >
            Delete
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Batches"
        description="Intake groups for a course in a specific academic year, each with a seat limit enforced by the API."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New batch
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="batch-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search batch name"
          />
          <ParentFilter
            id="batch-course-filter"
            label="Course"
            allLabel="All courses"
            value={list.query.filters.courseId ?? ""}
            options={courses.options}
            onChange={(value) => list.setFilter("courseId", value)}
          />
          <ParentFilter
            id="batch-academic-year-filter"
            label="Academic year"
            allLabel="All years"
            value={list.query.filters.academicYearId ?? ""}
            options={academicYears.options}
            onChange={(value) => list.setFilter("academicYearId", value)}
          />
          <ActiveFilterSelect
            id="batch-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            { label: "courses", error: courses.error, reload: courses.reload },
            {
              label: "academic years",
              error: academicYears.error,
              reload: academicYears.reload,
            },
          ]}
        />

        {actionError !== null ? (
          <div className="px-4 pt-3">
            <ErrorBanner message={actionError} />
          </div>
        ) : null}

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
                title="No batches match these filters"
                description="Adjust the filters, or create a batch for a course and academic year."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New batch
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Batches"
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
        title={editing === null ? "New batch" : `Edit ${editing.name}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="batch-form"
              variant="primary"
              disabled={save.pending}
            >
              {save.pending ? "Saving…" : "Save"}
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
          id="batch-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="batch-course"
            label="Course"
            value={form.courseId}
            options={courses.options}
            placeholder={
              courses.loading ? "Loading courses…" : "Select a course"
            }
            disabled={courses.loading}
            onChange={(value) => setForm({ ...form, courseId: value })}
            error={errors.courseId}
            required
          />
          <SelectField
            id="batch-academic-year"
            label="Academic year"
            value={form.academicYearId}
            options={academicYears.options}
            placeholder={
              academicYears.loading
                ? "Loading years…"
                : "Select an academic year"
            }
            disabled={academicYears.loading}
            onChange={(value) => setForm({ ...form, academicYearId: value })}
            error={errors.academicYearId}
            required
          />
          <TextField
            id="batch-name"
            label="Batch name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            hint="Unique inside the course and academic year."
            required
          />
          <NumberField
            id="batch-seat-limit"
            label="Seat limit"
            value={form.seatLimit}
            onChange={(value) => setForm({ ...form, seatLimit: value })}
            min={1}
            error={errors.seatLimit}
            hint="Must be greater than zero."
            required
          />
          <CheckboxField
            id="batch-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete batch"
        message={`Delete ${deleteTarget?.name ?? "this batch"}? Sections or enrollments referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
