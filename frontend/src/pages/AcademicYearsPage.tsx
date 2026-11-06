import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { AcademicYear, AcademicYearInput } from "../api/types";
import {
  createAcademicYear,
  deleteAcademicYear,
  listAcademicYears,
  setAcademicYearStatus,
  setCurrentAcademicYear,
  updateAcademicYear,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ActiveFilterSelect, SearchInput } from "../components/Filters";
import { CheckboxField, TextField } from "../components/FormField";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import { activeLabel, formatDate } from "../lib/labels";
import { activeToParam } from "../lib/query";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  validateCode,
  validateDateRange,
  validateIsoDate,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface AcademicYearForm {
  code: string;
  startDate: string;
  endDate: string;
  active: boolean;
}

const EMPTY_FORM: AcademicYearForm = {
  code: "",
  startDate: "",
  endDate: "",
  active: true,
};

export function AcademicYearsPage() {
  const list = useResourceList<AcademicYear>(
    (query) =>
      listAcademicYears({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        active: activeToParam(query.active),
      }),
    { sort: "code:asc" },
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<AcademicYear | null>(null);
  const [form, setForm] = useState<AcademicYearForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<AcademicYear | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);
  const [currentPendingId, setCurrentPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: AcademicYear) => {
    setEditing(row);
    setForm({
      code: row.code,
      startDate: row.startDate,
      endDate: row.endDate,
      active: row.active,
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const startError = validateIsoDate(form.startDate, "Start date");
    const endFormatError = validateIsoDate(form.endDate, "End date");
    const endError =
      endFormatError !== null
        ? endFormatError
        : startError === null
          ? validateDateRange(form.startDate, form.endDate)
          : null;

    const nextErrors = collectErrors([
      ["code", validateCode(form.code)],
      ["startDate", startError],
      ["endDate", endError],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: AcademicYearInput = {
      code: form.code.trim(),
      startDate: form.startDate,
      endDate: form.endDate,
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createAcademicYear(input);
        } else {
          await updateAcademicYear(editing.id, input);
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

  const toggleStatus = async (row: AcademicYear) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setAcademicYearStatus(row.id, !row.active);
      list.reload();
    } catch (cause) {
      setActionError(toApiRequestError(cause).message);
    } finally {
      setStatusPendingId(null);
    }
  };

  const makeCurrent = async (row: AcademicYear) => {
    setActionError(null);
    setCurrentPendingId(row.id);
    try {
      await setCurrentAcademicYear(row.id, true);
      list.reload();
    } catch (cause) {
      setActionError(toApiRequestError(cause).message);
    } finally {
      setCurrentPendingId(null);
    }
  };

  const confirmDelete = async () => {
    if (deleteTarget === null) {
      return;
    }
    const ok = await remove.run(() => deleteAcademicYear(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<AcademicYear>> = [
    {
      key: "code",
      header: "Code",
      sortField: "code",
      render: (row) => (
        <span className="font-mono text-xs text-slate-700">{row.code}</span>
      ),
    },
    {
      key: "startDate",
      header: "Starts",
      render: (row) => formatDate(row.startDate),
    },
    {
      key: "endDate",
      header: "Ends",
      render: (row) => formatDate(row.endDate),
    },
    {
      key: "current",
      header: "Current",
      render: (row) =>
        row.current ? (
          <StatusBadge tone="info">Current</StatusBadge>
        ) : (
          <span className="text-slate-400">—</span>
        ),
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
            aria-label={`Edit ${row.code}`}
          >
            Edit
          </Button>
          {row.current ? null : (
            <Button
              variant="link"
              disabled={currentPendingId === row.id}
              onClick={() => void makeCurrent(row)}
              aria-label={`Make ${row.code} the current academic year`}
            >
              Set current
            </Button>
          )}
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.active ? "Deactivate" : "Activate"} ${row.code}`}
          >
            {row.active ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete ${row.code}`}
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
        title="Academic years"
        description="Session windows for the college. Exactly one year is current at a time, and the API enforces that flag."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New academic year
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="academic-year-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search code"
          />
          <ActiveFilterSelect
            id="academic-year-status"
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
                title="No academic years"
                description="Create the session window that batches will be attached to."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New academic year
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Academic years"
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
        title={editing === null ? "New academic year" : `Edit ${editing.code}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="academic-year-form"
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
          id="academic-year-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <TextField
            id="academic-year-code"
            label="Code"
            value={form.code}
            onChange={(value) => setForm({ ...form, code: value })}
            error={errors.code}
            hint="For example 2026-27."
            required
          />
          <TextField
            id="academic-year-start"
            label="Start date"
            type="date"
            value={form.startDate}
            onChange={(value) => setForm({ ...form, startDate: value })}
            error={errors.startDate}
            required
          />
          <TextField
            id="academic-year-end"
            label="End date"
            type="date"
            value={form.endDate}
            onChange={(value) => setForm({ ...form, endDate: value })}
            error={errors.endDate}
            hint="Must be after the start date."
            required
          />
          <CheckboxField
            id="academic-year-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete academic year"
        message={`Delete ${deleteTarget?.code ?? "this academic year"}? Batches or other records referencing it will block the delete.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
