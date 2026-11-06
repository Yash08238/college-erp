import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import type {
  SubjectPrerequisite,
  SubjectPrerequisiteInput,
} from "../api/types";
import {
  createSubjectPrerequisite,
  deleteSubjectPrerequisite,
  listSubjectPrerequisites,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ParentFilter } from "../components/Filters";
import { SelectField } from "../components/FormField";
import { LookupError } from "../components/LookupError";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { formatDateTime } from "../lib/labels";
import { loadSubjectOptions } from "../lib/optionSources";
import { useOptions } from "../lib/useOptions";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  validatePositiveId,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface PrerequisiteForm {
  subjectId: string;
  prerequisiteSubjectId: string;
}

const EMPTY_FORM: PrerequisiteForm = {
  subjectId: "",
  prerequisiteSubjectId: "",
};

function numericFilter(value: string | undefined): number | undefined {
  return value === undefined || value === "" ? undefined : Number(value);
}

export function SubjectPrerequisitesPage() {
  const subjects = useOptions(loadSubjectOptions);

  // This endpoint has no search, status or sort parameters — only page, size and
  // the two subject filters — so those controls are intentionally absent here.
  const list = useResourceList<SubjectPrerequisite>((query) =>
    listSubjectPrerequisites({
      page: query.page,
      size: query.size,
      subjectId: numericFilter(query.filters.subjectId),
      prerequisiteSubjectId: numericFilter(query.filters.prerequisiteSubjectId),
    }),
  );

  const save = useSubmit();
  const remove = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [form, setForm] = useState<PrerequisiteForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<SubjectPrerequisite | null>(
    null,
  );

  const openCreate = () => {
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const subjectId = validatePositiveId(form.subjectId, "Subject");
    const prerequisiteId = validatePositiveId(
      form.prerequisiteSubjectId,
      "Prerequisite subject",
    );
    const samePair =
      subjectId === null &&
      prerequisiteId === null &&
      form.subjectId === form.prerequisiteSubjectId
        ? "A subject cannot be its own prerequisite."
        : null;

    const nextErrors = collectErrors([
      ["subjectId", subjectId],
      ["prerequisiteSubjectId", samePair ?? prerequisiteId],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: SubjectPrerequisiteInput = {
      subjectId: Number(form.subjectId),
      prerequisiteSubjectId: Number(form.prerequisiteSubjectId),
    };

    const ok = await save.run(
      () => createSubjectPrerequisite(input).then(() => undefined),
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

  const confirmDelete = async () => {
    if (deleteTarget === null) {
      return;
    }
    const ok = await remove.run(() =>
      deleteSubjectPrerequisite(deleteTarget.id),
    );
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<SubjectPrerequisite>> = [
    {
      key: "subject",
      header: "Subject",
      render: (row) => `${row.subjectCode} · ${row.subjectName}`,
    },
    {
      key: "prerequisite",
      header: "Requires first",
      render: (row) =>
        `${row.prerequisiteSubjectCode} · ${row.prerequisiteSubjectName}`,
    },
    {
      key: "createdAt",
      header: "Linked",
      render: (row) => formatDateTime(row.createdAt),
    },
    {
      key: "actions",
      header: "Actions",
      className: "text-right",
      render: (row) => (
        <Button
          variant="linkDanger"
          onClick={() => {
            remove.clearError();
            setDeleteTarget(row);
          }}
          aria-label={`Remove prerequisite ${row.prerequisiteSubjectCode} from ${row.subjectCode}`}
        >
          Remove
        </Button>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Subject prerequisites"
        description="Dependency links between subjects. Phase 1 stores the links; cycle checks run where prerequisites are applied during admission."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New link
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <ParentFilter
            id="prerequisite-subject-filter"
            label="Subject"
            allLabel="All subjects"
            value={list.query.filters.subjectId ?? ""}
            options={subjects.options}
            onChange={(value) => list.setFilter("subjectId", value)}
          />
          <ParentFilter
            id="prerequisite-target-filter"
            label="Requires first"
            allLabel="Any prerequisite"
            value={list.query.filters.prerequisiteSubjectId ?? ""}
            options={subjects.options}
            onChange={(value) => list.setFilter("prerequisiteSubjectId", value)}
          />
        </div>

        <LookupError
          sources={[
            {
              label: "subjects",
              error: subjects.error,
              reload: subjects.reload,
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
                title="No prerequisite links"
                description="Add a link when one subject must be passed before another can be taken."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New link
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Subject prerequisites"
                columns={columns}
                rows={list.data?.content ?? []}
                getRowKey={(row) => row.id}
                sort=""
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
        title="New prerequisite link"
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="prerequisite-form"
              variant="primary"
              disabled={save.pending}
            >
              {save.pending ? "Saving…" : "Create link"}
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
          id="prerequisite-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <SelectField
            id="prerequisite-subject"
            label="Subject"
            value={form.subjectId}
            options={subjects.options}
            placeholder={
              subjects.loading ? "Loading subjects…" : "Select the subject"
            }
            disabled={subjects.loading}
            onChange={(value) => setForm({ ...form, subjectId: value })}
            error={errors.subjectId}
            required
          />
          <SelectField
            id="prerequisite-required"
            label="Prerequisite subject"
            value={form.prerequisiteSubjectId}
            options={subjects.options}
            placeholder={
              subjects.loading
                ? "Loading subjects…"
                : "Select the subject that must come first"
            }
            disabled={subjects.loading}
            onChange={(value) =>
              setForm({ ...form, prerequisiteSubjectId: value })
            }
            error={errors.prerequisiteSubjectId}
            hint="The pair must be unique; the API rejects duplicates and self-references."
            required
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Remove prerequisite link"
        message={`Remove ${deleteTarget?.prerequisiteSubjectCode ?? "this prerequisite"} as a prerequisite of ${deleteTarget?.subjectCode ?? "this subject"}?`}
        confirmLabel="Remove"
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
