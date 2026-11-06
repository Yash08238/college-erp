import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { DegreeLevel, Program, ProgramInput } from "../api/types";
import {
  createProgram,
  deleteProgram,
  listPrograms,
  setProgramStatus,
  updateProgram,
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
import {
  DEGREE_LEVEL_LABELS,
  DEGREE_LEVEL_OPTIONS,
  activeLabel,
} from "../lib/labels";
import { loadDepartmentOptions } from "../lib/optionSources";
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
  validateDurationYears,
  validatePositiveId,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface ProgramForm {
  departmentId: string;
  code: string;
  name: string;
  degreeLevel: DegreeLevel;
  durationYears: string;
  active: boolean;
}

const EMPTY_FORM: ProgramForm = {
  departmentId: "",
  code: "",
  name: "",
  degreeLevel: "UG",
  durationYears: "3",
  active: true,
};

function degreeLevelFromValue(value: string): DegreeLevel {
  const match = DEGREE_LEVEL_OPTIONS.find((option) => option.value === value);
  return match === undefined ? "UG" : match.value;
}

export function ProgramsPage() {
  const departments = useOptions(loadDepartmentOptions);

  const list = useResourceList<Program>((query) =>
    listPrograms({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      departmentId:
        query.filters.departmentId === undefined ||
        query.filters.departmentId === ""
          ? undefined
          : Number(query.filters.departmentId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Program | null>(null);
  const [form, setForm] = useState<ProgramForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Program | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Program) => {
    setEditing(row);
    setForm({
      departmentId: String(row.departmentId),
      code: row.code,
      name: row.name,
      degreeLevel: row.degreeLevel,
      durationYears: String(row.durationYears),
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["departmentId", validatePositiveId(form.departmentId, "Department")],
      ["code", validateCode(form.code)],
      ["name", requireText(form.name, "Name", 120)],
      ["durationYears", validateDurationYears(form.durationYears)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: ProgramInput = {
      departmentId: toInteger(form.departmentId),
      code: form.code.trim(),
      name: form.name.trim(),
      degreeLevel: form.degreeLevel,
      durationYears: toInteger(form.durationYears),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createProgram(input);
        } else {
          await updateProgram(editing.id, input);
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

  const toggleStatus = async (row: Program) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setProgramStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteProgram(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Program>> = [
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
      key: "department",
      header: "Department",
      render: (row) => `${row.departmentCode} · ${row.departmentName}`,
    },
    {
      key: "degreeLevel",
      header: "Level",
      render: (row) => DEGREE_LEVEL_LABELS[row.degreeLevel],
    },
    {
      key: "duration",
      header: "Duration",
      render: (row) =>
        `${row.durationYears} yr${row.durationYears === 1 ? "" : "s"}`,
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
        title="Programs"
        description="Degree programs offered by a department. Program codes are unique inside their department."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New program
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="program-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search code or name"
          />
          <ParentFilter
            id="program-department-filter"
            label="Department"
            allLabel="All departments"
            value={list.query.filters.departmentId ?? ""}
            options={departments.options}
            onChange={(value) => list.setFilter("departmentId", value)}
          />
          <ActiveFilterSelect
            id="program-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            {
              label: "departments",
              error: departments.error,
              reload: departments.reload,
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
                title="No programs match these filters"
                description="Adjust the filters, or add a program to the selected department."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New program
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Programs"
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
        title={editing === null ? "New program" : `Edit ${editing.name}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="program-form"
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
          id="program-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="program-department"
            label="Department"
            value={form.departmentId}
            options={departments.options}
            placeholder={
              departments.loading
                ? "Loading departments…"
                : "Select a department"
            }
            disabled={departments.loading}
            onChange={(value) => setForm({ ...form, departmentId: value })}
            error={errors.departmentId}
            required
          />
          <TextField
            id="program-code"
            label="Code"
            value={form.code}
            onChange={(value) => setForm({ ...form, code: value })}
            error={errors.code}
            required
          />
          <TextField
            id="program-name"
            label="Name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <SelectField
            id="program-degree-level"
            label="Degree level"
            value={form.degreeLevel}
            options={DEGREE_LEVEL_OPTIONS}
            onChange={(value) =>
              setForm({ ...form, degreeLevel: degreeLevelFromValue(value) })
            }
            error={errors.degreeLevel}
            required
          />
          <NumberField
            id="program-duration"
            label="Duration (years)"
            value={form.durationYears}
            onChange={(value) => setForm({ ...form, durationYears: value })}
            min={1}
            max={6}
            error={errors.durationYears}
            hint="Between 1 and 6 years."
            required
          />
          <CheckboxField
            id="program-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete program"
        message={`Delete ${deleteTarget?.name ?? "this program"}? Courses referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
