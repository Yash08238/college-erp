import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Semester, SemesterInput } from "../api/types";
import {
  createSemester,
  deleteSemester,
  listSemesters,
  setSemesterStatus,
  updateSemester,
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
import { loadCourseOptions } from "../lib/optionSources";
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
  validateSemesterNumber,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface SemesterForm {
  courseId: string;
  number: string;
  name: string;
  active: boolean;
}

const EMPTY_FORM: SemesterForm = {
  courseId: "",
  number: "1",
  name: "",
  active: true,
};

export function SemestersPage() {
  const courses = useOptions(loadCourseOptions);

  const list = useResourceList<Semester>((query) =>
    listSemesters({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      courseId:
        query.filters.courseId === undefined || query.filters.courseId === ""
          ? undefined
          : Number(query.filters.courseId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Semester | null>(null);
  const [form, setForm] = useState<SemesterForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Semester | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Semester) => {
    setEditing(row);
    setForm({
      courseId: String(row.courseId),
      number: String(row.number),
      name: row.name,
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
      ["number", validateSemesterNumber(form.number)],
      ["name", requireText(form.name, "Name", 120)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: SemesterInput = {
      courseId: toInteger(form.courseId),
      number: toInteger(form.number),
      name: form.name.trim(),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createSemester(input);
        } else {
          await updateSemester(editing.id, input);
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

  const toggleStatus = async (row: Semester) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setSemesterStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteSemester(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Semester>> = [
    {
      key: "number",
      header: "Number",
      render: (row) => (
        <span className="font-mono text-xs text-slate-700">{row.number}</span>
      ),
    },
    {
      key: "name",
      header: "Name",
      sortField: "name",
      render: (row) => row.name,
    },
    {
      key: "course",
      header: "Course",
      render: (row) => `${row.courseCode} · ${row.courseName}`,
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
            aria-label={`Edit semester ${row.number} of ${row.courseCode}`}
          >
            Edit
          </Button>
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.active ? "Deactivate" : "Activate"} semester ${row.number} of ${row.courseCode}`}
          >
            {row.active ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete semester ${row.number} of ${row.courseCode}`}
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
        title="Semesters"
        description="Semester structure of each course. Numbers are unique inside a course."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New semester
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="semester-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search name"
          />
          <ParentFilter
            id="semester-course-filter"
            label="Course"
            allLabel="All courses"
            value={list.query.filters.courseId ?? ""}
            options={courses.options}
            onChange={(value) => list.setFilter("courseId", value)}
          />
          <ActiveFilterSelect
            id="semester-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            { label: "courses", error: courses.error, reload: courses.reload },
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
                title="No semesters match these filters"
                description="Adjust the filters, or add the semester structure for a course."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New semester
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Semesters"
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
        title={
          editing === null ? "New semester" : `Edit semester ${editing.number}`
        }
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="semester-form"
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
          id="semester-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="semester-course"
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
          <NumberField
            id="semester-number"
            label="Semester number"
            value={form.number}
            onChange={(value) => setForm({ ...form, number: value })}
            min={1}
            max={16}
            error={errors.number}
            required
          />
          <TextField
            id="semester-name"
            label="Name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <CheckboxField
            id="semester-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete semester"
        message={`Delete semester ${deleteTarget?.number ?? ""} of ${deleteTarget?.courseCode ?? ""}? Subjects referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
