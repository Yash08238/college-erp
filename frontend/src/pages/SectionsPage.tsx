import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Section, SectionInput } from "../api/types";
import {
  createSection,
  deleteSection,
  listSections,
  setSectionStatus,
  updateSection,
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
import { loadBatchOptions } from "../lib/optionSources";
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

interface SectionForm {
  batchId: string;
  name: string;
  seatLimit: string;
  active: boolean;
}

const EMPTY_FORM: SectionForm = {
  batchId: "",
  name: "",
  seatLimit: "60",
  active: true,
};

export function SectionsPage() {
  const batches = useOptions(loadBatchOptions);

  const list = useResourceList<Section>((query) =>
    listSections({
      page: query.page,
      size: query.size,
      sort: query.sort.length > 0 ? query.sort : undefined,
      search: query.search.length > 0 ? query.search : undefined,
      active: activeToParam(query.active),
      batchId:
        query.filters.batchId === undefined || query.filters.batchId === ""
          ? undefined
          : Number(query.filters.batchId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<Section | null>(null);
  const [form, setForm] = useState<SectionForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<Section | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: Section) => {
    setEditing(row);
    setForm({
      batchId: String(row.batchId),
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
      ["batchId", validatePositiveId(form.batchId, "Batch")],
      ["name", requireText(form.name, "Name", 120)],
      ["seatLimit", validateSeatLimit(form.seatLimit)],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: SectionInput = {
      batchId: toInteger(form.batchId),
      name: form.name.trim(),
      seatLimit: toInteger(form.seatLimit),
      active: form.active,
    };

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createSection(input);
        } else {
          await updateSection(editing.id, input);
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

  const toggleStatus = async (row: Section) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setSectionStatus(row.id, !row.active);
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
    const ok = await remove.run(() => deleteSection(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<Section>> = [
    {
      key: "name",
      header: "Section",
      sortField: "name",
      render: (row) => row.name,
    },
    { key: "batch", header: "Batch", render: (row) => row.batchName },
    { key: "seatLimit", header: "Seat limit", render: (row) => row.seatLimit },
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
            aria-label={`Edit section ${row.name}`}
          >
            Edit
          </Button>
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.active ? "Deactivate" : "Activate"} section ${row.name}`}
          >
            {row.active ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete section ${row.name}`}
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
        title="Sections"
        description="Class sections inside a batch, each with its own seat limit. Names are unique inside a batch."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New section
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="section-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search section name"
          />
          <ParentFilter
            id="section-batch-filter"
            label="Batch"
            allLabel="All batches"
            value={list.query.filters.batchId ?? ""}
            options={batches.options}
            onChange={(value) => list.setFilter("batchId", value)}
          />
          <ActiveFilterSelect
            id="section-status"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        <LookupError
          sources={[
            { label: "batches", error: batches.error, reload: batches.reload },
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
                title="No sections match these filters"
                description="Adjust the filters, or add sections to a batch."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New section
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Sections"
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
          editing === null ? "New section" : `Edit section ${editing.name}`
        }
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="section-form"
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
          id="section-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="section-batch"
            label="Batch"
            value={form.batchId}
            options={batches.options}
            placeholder={
              batches.loading ? "Loading batches…" : "Select a batch"
            }
            disabled={batches.loading}
            onChange={(value) => setForm({ ...form, batchId: value })}
            error={errors.batchId}
            required
          />
          <TextField
            id="section-name"
            label="Section name"
            value={form.name}
            onChange={(value) => setForm({ ...form, name: value })}
            error={errors.name}
            required
          />
          <NumberField
            id="section-seat-limit"
            label="Seat limit"
            value={form.seatLimit}
            onChange={(value) => setForm({ ...form, seatLimit: value })}
            min={1}
            error={errors.seatLimit}
            hint="Must be greater than zero."
            required
          />
          <CheckboxField
            id="section-active"
            label="Active"
            checked={form.active}
            onChange={(checked) => setForm({ ...form, active: checked })}
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete section"
        message={`Delete section ${deleteTarget?.name ?? ""}? Enrollments or assignments referencing it block the delete — deactivate instead.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
