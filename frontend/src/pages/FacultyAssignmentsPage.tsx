import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { FacultyAssignment, FacultyAssignmentInput } from "../api/types";
import {
  createFacultyAssignment,
  deleteFacultyAssignment,
  listFacultyAssignments,
  setFacultyAssignmentStatus,
  updateFacultyAssignment,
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
import { CheckboxField, SelectField } from "../components/FormField";
import { LookupError } from "../components/LookupError";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import { activeLabel } from "../lib/labels";
import {
  loadAcademicYearOptions,
  loadFacultyOptions,
  loadSectionOptions,
  loadSubjectOptions,
} from "../lib/optionSources";
import { activeToParam } from "../lib/query";
import { useOptions } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  toInteger,
  validatePositiveId,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface AssignmentForm {
  facultyUserId: string;
  subjectId: string;
  academicYearId: string;
  sectionId: string;
  active: boolean;
}

const EMPTY_FORM: AssignmentForm = {
  facultyUserId: "",
  subjectId: "",
  academicYearId: "",
  sectionId: "",
  active: true,
};

function numericFilter(value: string | undefined): number | undefined {
  return value === undefined || value === "" ? undefined : Number(value);
}

export function FacultyAssignmentsPage() {
  const faculty = useOptions(loadFacultyOptions);
  const subjects = useOptions(loadSubjectOptions);
  const academicYears = useOptions(loadAcademicYearOptions);
  const sections = useOptions(loadSectionOptions);

  const list = useResourceList<FacultyAssignment>((query) =>
    listFacultyAssignments({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      facultyUserId: numericFilter(query.filters.facultyUserId),
      subjectId: numericFilter(query.filters.subjectId),
      academicYearId: numericFilter(query.filters.academicYearId),
      sectionId: numericFilter(query.filters.sectionId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<FacultyAssignment | null>(null);
  const [form, setForm] = useState<AssignmentForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<FacultyAssignment | null>(
    null,
  );
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: FacultyAssignment) => {
    setEditing(row);
    setForm({
      facultyUserId: String(row.facultyUserId),
      subjectId: String(row.subjectId),
      academicYearId: String(row.academicYearId),
      sectionId: String(row.sectionId),
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["facultyUserId", validatePositiveId(form.facultyUserId, "Faculty")],
      ["subjectId", validatePositiveId(form.subjectId, "Subject")],
      [
        "academicYearId",
        validatePositiveId(form.academicYearId, "Academic year"),
      ],
      ["sectionId", validatePositiveId(form.sectionId, "Section")],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: FacultyAssignmentInput = {
      facultyUserId: toInteger(form.facultyUserId),
      subjectId: toInteger(form.subjectId),
      academicYearId: toInteger(form.academicYearId),
      sectionId: toInteger(form.sectionId),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createFacultyAssignment(input);
        } else {
          await updateFacultyAssignment(editing.id, input);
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

  const toggleStatus = async (row: FacultyAssignment) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setFacultyAssignmentStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteFacultyAssignment(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<FacultyAssignment>> = [
    {
      key: "faculty",
      header: "Faculty",
      render: (row) => row.facultyName,
    },
    {
      key: "subject",
      header: "Subject",
      render: (row) => `${row.subjectCode} · ${row.subjectName}`,
    },
    {
      key: "academicYear",
      header: "Academic year",
      render: (row) => (
        <span className="font-mono text-xs">{row.academicYearCode}</span>
      ),
    },
    { key: "section", header: "Section", render: (row) => row.sectionName },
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
            aria-label={`Edit assignment of ${row.facultyName} to ${row.subjectCode}`}
          >
            Edit
          </Button>
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.active ? "Deactivate" : "Activate"} assignment of ${row.facultyName} to ${row.subjectCode}`}
          >
            {row.active ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete assignment of ${row.facultyName} to ${row.subjectCode}`}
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
        title="Faculty assignments"
        description="Who teaches a subject, in which academic year and section. The same quadruple can exist only once."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New assignment
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="assignment-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search faculty or subject"
          />
          <ParentFilter
            id="assignment-faculty-filter"
            label="Faculty"
            allLabel="All faculty"
            value={list.query.filters.facultyUserId ?? ""}
            options={faculty.options}
            onChange={(value) => list.setFilter("facultyUserId", value)}
          />
          <ParentFilter
            id="assignment-subject-filter"
            label="Subject"
            allLabel="All subjects"
            value={list.query.filters.subjectId ?? ""}
            options={subjects.options}
            onChange={(value) => list.setFilter("subjectId", value)}
          />
          <ParentFilter
            id="assignment-year-filter"
            label="Academic year"
            allLabel="All years"
            value={list.query.filters.academicYearId ?? ""}
            options={academicYears.options}
            onChange={(value) => list.setFilter("academicYearId", value)}
          />
          <ParentFilter
            id="assignment-section-filter"
            label="Section"
            allLabel="All sections"
            value={list.query.filters.sectionId ?? ""}
            options={sections.options}
            onChange={(value) => list.setFilter("sectionId", value)}
          />
          <ActiveFilterSelect
            id="assignment-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            { label: "faculty", error: faculty.error, reload: faculty.reload },
            {
              label: "subjects",
              error: subjects.error,
              reload: subjects.reload,
            },
            {
              label: "academic years",
              error: academicYears.error,
              reload: academicYears.reload,
            },
            {
              label: "sections",
              error: sections.error,
              reload: sections.reload,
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
                title="No assignments match these filters"
                description="Adjust the filters, or assign a faculty member to a subject and section."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New assignment
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Faculty assignments"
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
          editing === null
            ? "New faculty assignment"
            : "Edit faculty assignment"
        }
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="assignment-form"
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
          id="assignment-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="assignment-faculty"
            label="Faculty"
            value={form.facultyUserId}
            options={faculty.options}
            placeholder={
              faculty.loading ? "Loading faculty…" : "Select a faculty member"
            }
            disabled={faculty.loading}
            onChange={(value) => setForm({ ...form, facultyUserId: value })}
            error={errors.facultyUserId}
            hint="Only active accounts with the FACULTY role are listed."
            required
          />
          <SelectField
            id="assignment-subject"
            label="Subject"
            value={form.subjectId}
            options={subjects.options}
            placeholder={
              subjects.loading ? "Loading subjects…" : "Select a subject"
            }
            disabled={subjects.loading}
            onChange={(value) => setForm({ ...form, subjectId: value })}
            error={errors.subjectId}
            required
          />
          <SelectField
            id="assignment-year"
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
          <SelectField
            id="assignment-section"
            label="Section"
            value={form.sectionId}
            options={sections.options}
            placeholder={
              sections.loading ? "Loading sections…" : "Select a section"
            }
            disabled={sections.loading}
            onChange={(value) => setForm({ ...form, sectionId: value })}
            error={errors.sectionId}
            required
          />
          <CheckboxField
            id="assignment-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete faculty assignment"
        message={`Delete the assignment of ${deleteTarget?.facultyName ?? "this faculty member"} to ${deleteTarget?.subjectCode ?? "this subject"}? Lectures referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
