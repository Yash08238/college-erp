import { useId, useState } from "react";
import type { TransferRequest } from "../api/types";
import { listMyTransfers, submitTransfer } from "../api/resources";
import { Button } from "../components/Button";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { SelectField, TextareaField } from "../components/FormField";
import { LookupError } from "../components/LookupError";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  TRANSFER_STATUS_LABELS,
  TRANSFER_STATUS_TONES,
  formatDate,
  formatDateTime,
} from "../lib/labels";
import {
  loadTransferCatalogue,
  transferBatchChoicesFor,
  transferSectionChoicesFor,
} from "../lib/optionSources";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";

/**
 * A student's own transfer requests: raise one, then follow its decision. The
 * backend scopes the list to the signed-in account and refuses a second pending
 * request, so the UI never needs to hide anything for security.
 */
export function MyTransfersPage() {
  const catalogue = useAsyncResource(
    loadTransferCatalogue,
    "transfer-catalogue",
  );
  const list = useResourceList<TransferRequest>(
    (query) => listMyTransfers(query.page, query.size),
    { sort: "createdAt:desc" },
  );
  const [formOpen, setFormOpen] = useState(false);

  const columns: ReadonlyArray<Column<TransferRequest>> = [
    {
      key: "destination",
      header: "Requested transfer",
      render: (row) => (
        <div className="flex flex-col">
          <span className="font-medium text-slate-900">{row.toCourseName}</span>
          <span className="text-xs text-slate-500">
            {row.toSectionName} · {row.toAcademicYearCode}
          </span>
        </div>
      ),
    },
    {
      key: "origin",
      header: "From",
      render: (row) => (
        <div className="flex flex-col">
          <span className="text-slate-700">{row.fromCourseName}</span>
          <span className="text-xs text-slate-500">{row.fromSectionName}</span>
        </div>
      ),
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusBadge tone={TRANSFER_STATUS_TONES[row.status]}>
          {TRANSFER_STATUS_LABELS[row.status]}
        </StatusBadge>
      ),
    },
    {
      key: "createdAt",
      header: "Requested",
      render: (row) => formatDateTime(row.createdAt),
    },
    {
      key: "decision",
      header: "Decision",
      render: (row) =>
        row.decidedAt === null ? (
          <span className="text-xs text-slate-500">Awaiting decision</span>
        ) : (
          <div className="flex flex-col">
            <span className="text-xs text-slate-500">
              {formatDate(row.decidedAt)}
              {row.decidedByName === null ? "" : ` · ${row.decidedByName}`}
            </span>
            {row.decisionReason !== null ? (
              <span className="text-xs text-slate-600">
                {row.decisionReason}
              </span>
            ) : null}
          </div>
        ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="My transfers"
        description="Ask to move to another section. A request is decided by the administration, and your enrollment only changes once it is approved."
        actions={
          <Button variant="primary" onClick={() => setFormOpen(true)}>
            New request
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <LookupError
          sources={[
            {
              label: "the transfer form",
              error: catalogue.error,
              reload: catalogue.reload,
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
                title="No transfer requests yet"
                description="Your requests and their decisions will appear here."
                action={
                  <Button variant="primary" onClick={() => setFormOpen(true)}>
                    New request
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="My transfer requests"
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

      <NewTransferModal
        open={formOpen}
        catalogue={catalogue.data}
        catalogueLoading={catalogue.loading}
        catalogueError={catalogue.error?.message ?? null}
        onClose={() => setFormOpen(false)}
        onCreated={() => {
          setFormOpen(false);
          list.reload();
        }}
      />
    </div>
  );
}

interface NewTransferModalProps {
  open: boolean;
  catalogue: Awaited<ReturnType<typeof loadTransferCatalogue>> | null;
  catalogueLoading: boolean;
  catalogueError: string | null;
  onClose: () => void;
  onCreated: () => void;
}

function NewTransferModal({
  open,
  catalogue,
  catalogueLoading,
  catalogueError,
  onClose,
  onCreated,
}: NewTransferModalProps) {
  const fieldId = useId();
  const [courseId, setCourseId] = useState("");
  const [batchId, setBatchId] = useState("");
  const [sectionId, setSectionId] = useState("");
  const [reason, setReason] = useState("");
  const [touched, setTouched] = useState(false);
  const submit = useSubmit();

  const batchOptions = transferBatchChoicesFor(catalogue, courseId);
  const sectionOptions = transferSectionChoicesFor(catalogue, batchId);

  const errors = {
    course: courseId === "" ? "Choose the course you want to join" : null,
    batch: batchId === "" ? "Choose a batch of that course" : null,
    section: sectionId === "" ? "Choose a section of that batch" : null,
    reason:
      reason.trim() === ""
        ? "A reason is required"
        : reason.trim().length > 400
          ? "The reason must be at most 400 characters"
          : null,
  };
  const valid =
    errors.course === null &&
    errors.batch === null &&
    errors.section === null &&
    errors.reason === null;

  const reset = () => {
    setCourseId("");
    setBatchId("");
    setSectionId("");
    setReason("");
    setTouched(false);
    submit.clearError();
  };

  const close = () => {
    reset();
    onClose();
  };

  const handleSubmit = async () => {
    setTouched(true);
    if (!valid) {
      return;
    }
    const ok = await submit.run(async () => {
      await submitTransfer({
        toBatchId: Number(batchId),
        toSectionId: Number(sectionId),
        reason: reason.trim(),
      });
    });
    if (ok) {
      reset();
      onCreated();
    }
  };

  return (
    <Modal
      open={open}
      title="New transfer request"
      description="Pick the section you want to move to and explain why. The administration decides every request."
      onClose={close}
      footer={
        <>
          <Button variant="secondary" onClick={close} disabled={submit.pending}>
            Cancel
          </Button>
          <Button
            variant="primary"
            onClick={handleSubmit}
            disabled={submit.pending || catalogueLoading}
          >
            {submit.pending ? "Submitting." : "Submit request"}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        {catalogueError !== null ? (
          <ErrorBanner message={catalogueError} />
        ) : null}

        <SelectField
          id={`${fieldId}-course`}
          label="Course"
          required
          value={courseId}
          options={catalogue?.courses ?? []}
          placeholder="Select a course"
          disabled={catalogueLoading}
          error={touched ? (errors.course ?? undefined) : undefined}
          onChange={(value) => {
            setCourseId(value);
            setBatchId("");
            setSectionId("");
          }}
        />

        <SelectField
          id={`${fieldId}-batch`}
          label="Batch"
          required
          value={batchId}
          options={batchOptions}
          placeholder={
            courseId === "" ? "Select a course first" : "Select a batch"
          }
          disabled={catalogueLoading || courseId === ""}
          error={touched ? (errors.batch ?? undefined) : undefined}
          onChange={(value) => {
            setBatchId(value);
            setSectionId("");
          }}
        />

        <SelectField
          id={`${fieldId}-section`}
          label="Section"
          required
          value={sectionId}
          options={sectionOptions}
          placeholder={
            batchId === "" ? "Select a batch first" : "Select a section"
          }
          disabled={catalogueLoading || batchId === ""}
          error={touched ? (errors.section ?? undefined) : undefined}
          onChange={setSectionId}
        />

        <TextareaField
          id={`${fieldId}-reason`}
          label="Reason"
          required
          rows={4}
          value={reason}
          placeholder="Why do you want to transfer?"
          hint="At most 400 characters. Visible to the administrator who decides."
          error={touched ? (errors.reason ?? undefined) : undefined}
          onChange={setReason}
        />

        {submit.error !== null ? <ErrorBanner message={submit.error} /> : null}
      </div>
    </Modal>
  );
}
