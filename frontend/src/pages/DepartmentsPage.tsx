import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Department, DepartmentInput } from "../api/types";
import {
  createDepartment,
  deleteDepartment,
  listDepartments,
  setDepartmentStatus,
  updateDepartment,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ActiveFilterSelect, SearchInput } from "../components/Filters";
import {
  CheckboxField,
  TextField,
  TextareaField,
} from "../components/FormField";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import { activeLabel, formatDateTime } from "../lib/labels";
import { activeToParam } from "../lib/query";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  validateCode,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface DepartmentForm {
  code: string;
  name: string;
  description: string;
  active: boolean;
}

const EMPTY_FORM: DepartmentForm = {
  code: "",
  name: "",
  description: "",
  active: true,
};

export function DepartmentsPage() {
  const list = useResourceList<Department>(
    (query) =>
      listDepartments({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        active: activeToParam(query.active),
      }),
    { sort: "name:asc" },
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Department | null>(null);
  const [form, setForm] = useState<DepartmentForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Department | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Department) => {
    setEditing(row);
    setForm({
      code: row.code,
      name: row.name,
      description: row.description ?? "",
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const description = form.description.trim();
    const nextErrors = collectErrors([
      ["code", validateCode(form.code)],
      ["name", requireText(form.name, "Name", 120)],
      [
        "description",
        description.length > 500
          ? "Description must be at most 500 characters."
          : null,
      ],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: DepartmentInput = {
      code: form.code.trim(),
      name: form.name.trim(),
      description: description.length === 0 ? null : description,
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createDepartment(input);
        } else {
          await updateDepartment(editing.id, input);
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

  const toggleStatus = async (row: Department) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setDepartmentStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteDepartment(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Department>> = [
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
      key: "description",
      header: "Description",
      render: (row) => row.description ?? "—",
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
      key: "createdAt",
      header: "Created",
      sortField: "createdAt",
      render: (row) => formatDateTime(row.createdAt),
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
        title="Departments"
        description="Owning units for programs. Departments with programs cannot be deleted — deactivate them instead."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New department
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="department-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search code or name"
          />
          <ActiveFilterSelect
            id="department-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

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
                title="No departments yet"
                description="Create the first department so programs have an owner."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New department
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Departments"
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
        title={editing === null ? "New department" : `Edit ${editing.name}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="department-form"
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
          id="department-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <TextField
            id="department-code"
            label="Code"
            value={form.code}
            onChange={(value) => setForm({ ...form, code: value })}
            error={errors.code}
            hint="Letters, digits, underscore or dash; up to 16 characters."
            required
          />
          <TextField
            id="department-name"
            label="Name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <TextareaField
            id="department-description"
            label="Description"
            value={form.description}
            onChange={(value) => setForm({ ...form, description: value })}
            error={errors.description}
            hint="Optional, up to 500 characters."
          />
          <CheckboxField
            id="department-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
            hint="Inactive departments stay visible for history but are not offered for new records."
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete department"
        message={`Delete ${deleteTarget?.name ?? "this department"}? This cannot be undone. Departments with programs are rejected by the API — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
