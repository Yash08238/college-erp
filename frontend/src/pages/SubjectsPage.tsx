import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Subject, SubjectInput } from "../api/types";
import {
  createSubject,
  deleteSubject,
  listSubjects,
  setSubjectStatus,
  updateSubject,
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
  validateCode,
  validateCredits,
  validatePositiveId,
  validateSemesterNumber,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface SubjectForm {
  courseId: string;
  code: string;
  name: string;
  credits: string;
  semesterNumber: string;
  active: boolean;
}

const EMPTY_FORM: SubjectForm = {
  courseId: "",
  code: "",
  name: "",
  credits: "4",
  semesterNumber: "1",
  active: true,
};

const SEMESTER_FILTER_OPTIONS = Array.from({ length: 16 }, (_, index) => ({
  value: String(index + 1),
  label: `Semester ${String(index + 1)}`,
}));

export function SubjectsPage() {
  const courses = useOptions(loadCourseOptions);

  const list = useResourceList<Subject>((query) =>
    listSubjects({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      courseId:
        query.filters.courseId === undefined || query.filters.courseId === ""
          ? undefined
          : Number(query.filters.courseId),
      semesterNumber:
        query.filters.semesterNumber === undefined ||
        query.filters.semesterNumber === ""
          ? undefined
          : Number(query.filters.semesterNumber),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Subject | null>(null);
  const [form, setForm] = useState<SubjectForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Subject | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Subject) => {
    setEditing(row);
    setForm({
      courseId: String(row.courseId),
      code: row.code,
      name: row.name,
      credits: String(row.credits),
      semesterNumber: String(row.semesterNumber),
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
      ["code", validateCode(form.code)],
      ["name", requireText(form.name, "Name", 120)],
      ["credits", validateCredits(form.credits)],
      ["semesterNumber", validateSemesterNumber(form.semesterNumber)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: SubjectInput = {
      courseId: toInteger(form.courseId),
      code: form.code.trim(),
      name: form.name.trim(),
      credits: toInteger(form.credits),
      semesterNumber: toInteger(form.semesterNumber),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createSubject(input);
        } else {
          await updateSubject(editing.id, input);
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

  const toggleStatus = async (row: Subject) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setSubjectStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteSubject(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Subject>> = [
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
      key: "course",
      header: "Course",
      render: (row) => `${row.courseCode} · ${row.courseName}`,
    },
    {
      key: "semester",
      header: "Semester",
      render: (row) => row.semesterNumber,
    },
    {
      key: "credits",
      header: "Credits",
      render: (row) => row.credits,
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
        title="Subjects"
        description="Subjects per course, with credits and the semester they belong to. Codes are unique inside a course."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New subject
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="subject-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search code or name"
          />
          <ParentFilter
            id="subject-course-filter"
            label="Course"
            allLabel="All courses"
            value={list.query.filters.courseId ?? ""}
            options={courses.options}
            onChange={(value) => list.setFilter("courseId", value)}
          />
          <ParentFilter
            id="subject-semester-filter"
            label="Semester"
            allLabel="All semesters"
            value={list.query.filters.semesterNumber ?? ""}
            options={SEMESTER_FILTER_OPTIONS}
            onChange={(value) => list.setFilter("semesterNumber", value)}
          />
          <ActiveFilterSelect
            id="subject-status"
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
                title="No subjects match these filters"
                description="Adjust the filters, or add the first subject for a course."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New subject
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Subjects"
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
        title={editing === null ? "New subject" : `Edit ${editing.name}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="subject-form"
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
          id="subject-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="subject-course"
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
          <TextField
            id="subject-code"
            label="Code"
            value={form.code}
            onChange={(value) => setForm({ ...form, code: value })}
            error={errors.code}
            required
          />
          <TextField
            id="subject-name"
            label="Name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <NumberField
            id="subject-credits"
            label="Credits"
            value={form.credits}
            onChange={(value) => setForm({ ...form, credits: value })}
            min={1}
            max={20}
            error={errors.credits}
            hint="Between 1 and 20."
            required
          />
          <NumberField
            id="subject-semester"
            label="Semester number"
            value={form.semesterNumber}
            onChange={(value) => setForm({ ...form, semesterNumber: value })}
            min={1}
            max={16}
            error={errors.semesterNumber}
            required
          />
          <CheckboxField
            id="subject-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete subject"
        message={`Delete ${deleteTarget?.name ?? "this subject"}? Assignments, prerequisites or marks referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
