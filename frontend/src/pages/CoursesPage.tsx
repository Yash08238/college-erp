import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Course, CourseInput } from "../api/types";
import {
  createCourse,
  deleteCourse,
  listCourses,
  setCourseStatus,
  updateCourse,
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
import { loadProgramOptions } from "../lib/optionSources";
import { activeToParam } from "../lib/query";
import { useOptions } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  toInteger,
  validateCode,
  validatePositiveId,
  validateSemesterCount,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface CourseForm {
  programId: string;
  code: string;
  name: string;
  semesterCount: string;
  active: boolean;
}

const EMPTY_FORM: CourseForm = {
  programId: "",
  code: "",
  name: "",
  semesterCount: "6",
  active: true,
};

export function CoursesPage() {
  const programs = useOptions(loadProgramOptions);

  const list = useResourceList<Course>((query) =>
    listCourses({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      programId:
        query.filters.programId === undefined || query.filters.programId === ""
          ? undefined
          : Number(query.filters.programId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Course | null>(null);
  const [form, setForm] = useState<CourseForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Course | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Course) => {
    setEditing(row);
    setForm({
      programId: String(row.programId),
      code: row.code,
      name: row.name,
      semesterCount: String(row.semesterCount),
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["programId", validatePositiveId(form.programId, "Program")],
      ["code", validateCode(form.code)],
      ["name", requireText(form.name, "Name", 120)],
      ["semesterCount", validateSemesterCount(form.semesterCount)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: CourseInput = {
      programId: toInteger(form.programId),
      code: form.code.trim(),
      name: form.name.trim(),
      semesterCount: toInteger(form.semesterCount),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createCourse(input);
        } else {
          await updateCourse(editing.id, input);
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

  const toggleStatus = async (row: Course) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setCourseStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteCourse(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Course>> = [
    {
      key: "code",
      header: "Code",
      sortField: "code",
      render: (row) => (
        <span className="font-mono text-xs text-slate-700">{row.code}</span>
      ),
    },
    {
      key: "name",
      header: "Name",
      sortField: "name",
      render: (row) => row.name,
    },
    {
      key: "program",
      header: "Program",
      render: (row) => `${row.programCode} · ${row.programName}`,
    },
    {
      key: "semesterCount",
      header: "Semesters",
      render: (row) => row.semesterCount,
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
        title="Courses"
        description="Courses offered by a program, with their semester count. Codes are unique inside the program."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New course
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="course-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search code or name"
          />
          <ParentFilter
            id="course-program-filter"
            label="Program"
            allLabel="All programs"
            value={list.query.filters.programId ?? ""}
            options={programs.options}
            onChange={(value) => list.setFilter("programId", value)}
          />
          <ActiveFilterSelect
            id="course-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            {
              label: "programs",
              error: programs.error,
              reload: programs.reload,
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
                title="No courses match these filters"
                description="Adjust the filters, or add a course to the selected program."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New course
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Courses"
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
        title={editing === null ? "New course" : `Edit ${editing.name}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="course-form"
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
          id="course-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="course-program"
            label="Program"
            value={form.programId}
            options={programs.options}
            placeholder={
              programs.loading ? "Loading programs…" : "Select a program"
            }
            disabled={programs.loading}
            onChange={(value) => setForm({ ...form, programId: value })}
            error={errors.programId}
            required
          />
          <TextField
            id="course-code"
            label="Code"
            value={form.code}
            onChange={(value) => setForm({ ...form, code: value })}
            error={errors.code}
            required
          />
          <TextField
            id="course-name"
            label="Name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <NumberField
            id="course-semester-count"
            label="Semester count"
            value={form.semesterCount}
            onChange={(value) => setForm({ ...form, semesterCount: value })}
            min={1}
            max={16}
            error={errors.semesterCount}
            hint="Between 1 and 16."
            required
          />
          <CheckboxField
            id="course-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete course"
        message={`Delete ${deleteTarget?.name ?? "this course"}? Semesters, batches and subjects referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
