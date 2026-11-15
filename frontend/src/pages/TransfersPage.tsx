import { useId, useState } from "react";
import type { TransferRequest, TransferStatus } from "../api/types";
import {
  approveTransfer,
  listTransfers,
  rejectTransfer,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ParentFilter, SearchInput } from "../components/Filters";
import { TextareaField } from "../components/FormField";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  TRANSFER_STATUS_LABELS,
  TRANSFER_STATUS_OPTIONS,
  TRANSFER_STATUS_TONES,
  formatDate,
  formatDateTime,
} from "../lib/labels";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";

function toStatusFilter(value: string): TransferStatus | undefined {
  const match = TRANSFER_STATUS_OPTIONS.find(
    (option) => option.value === value,
  );
  return match?.value;
}

/**
 * The administration queue. Approving is the only action that changes an
 * enrollment, and the server performs it as one transaction; the dialog says so
 * before the button is pressed.
 */
export function TransfersPage() {
  const list = useResourceList<TransferRequest>(
    (query) =>
      listTransfers({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        status: toStatusFilter(query.filters.status ?? ""),
      }),
    { sort: "createdAt:desc" },
  );

  const [selected, setSelected] = useState<TransferRequest | null>(null);
  const [detailOpen, setDetailOpen] = useState(false);
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState("");
  const [rejectError, setRejectError] = useState<string | null>(null);
  const decision = useSubmit();

  const review = (row: TransferRequest) => {
    decision.clearError();
    setSelected(row);
    setDetailOpen(true);
  };

  const closeDetail = () => {
    setDetailOpen(false);
    setSelected(null);
  };

  const startApprove = () => {
    setDetailOpen(false);
    setConfirmOpen(true);
  };

  const startReject = () => {
    setDetailOpen(false);
    setRejectReason("");
    setRejectError(null);
    setRejectOpen(true);
  };

  const confirmApprove = async () => {
    if (selected === null) {
      return;
    }
    const ok = await decision.run(async () => {
      await approveTransfer(selected.id);
    });
    if (ok) {
      setConfirmOpen(false);
      setSelected(null);
      list.reload();
    }
  };

  const confirmReject = async () => {
    if (selected === null) {
      return;
    }
    const trimmed = rejectReason.trim();
    if (trimmed === "") {
      setRejectError("A rejection reason is required");
      return;
    }
    if (trimmed.length > 400) {
      setRejectError("The reason must be at most 400 characters");
      return;
    }
    setRejectError(null);
    const ok = await decision.run(async () => {
      await rejectTransfer(selected.id, { reason: trimmed });
    });
    if (ok) {
      setRejectOpen(false);
      setSelected(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<TransferRequest>> = [
    {
      key: "student",
      header: "Student",
      render: (row) => (
        <div className="flex flex-col">
          <span className="font-medium text-slate-900">{row.studentName}</span>
          <span className="font-mono text-xs text-slate-500">
            {row.enrollmentNumber}
          </span>
        </div>
      ),
    },
    {
      key: "move",
      header: "Transfer",
      render: (row) => (
        <div className="flex flex-col">
          <span className="text-slate-700">{row.fromCourseName}</span>
          <span className="text-xs text-slate-500">
            {row.fromSectionName} → {row.toCourseName} · {row.toSectionName}
          </span>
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
            onClick={() => review(row)}
            aria-label={`Review transfer request of ${row.studentName}`}
          >
            Review
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Transfers"
        description="Course transfer requests raised by students. Approving closes the old enrollment and opens the new one in a single transaction."
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="transfer-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search student name or enrollment number"
          />
          <ParentFilter
            id="transfer-status-filter"
            label="Status"
            allLabel="All statuses"
            value={list.query.filters.status ?? ""}
            options={TRANSFER_STATUS_OPTIONS}
            onChange={(value) => list.setFilter("status", value)}
          />
        </div>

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
                title="No transfer requests match these filters"
                description="Requests appear here as soon as a student raises one."
              />
            ) : (
              <DataTable
                caption="Transfer requests"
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

      <TransferDetailModal
        request={selected}
        open={detailOpen}
        onClose={closeDetail}
        onApprove={startApprove}
        onReject={startReject}
      />

      <ConfirmDialog
        open={confirmOpen}
        title="Approve this transfer?"
        message={
          selected === null
            ? ""
            : `${selected.studentName} moves from ${selected.fromSectionName} to ${selected.toSectionName} (${selected.toCourseName}). Their current enrollment is closed, a new one is opened, and every past attendance and payment record is kept.`
        }
        confirmLabel="Approve transfer"
        pending={decision.pending}
        error={decision.error}
        destructive={false}
        onConfirm={confirmApprove}
        onCancel={() => {
          setConfirmOpen(false);
          decision.clearError();
        }}
      />

      <RejectTransferModal
        open={rejectOpen}
        reason={rejectReason}
        error={rejectError ?? decision.error}
        pending={decision.pending}
        onChangeReason={setRejectReason}
        onClose={() => {
          setRejectOpen(false);
          decision.clearError();
        }}
        onConfirm={confirmReject}
      />
    </div>
  );
}

interface TransferDetailModalProps {
  request: TransferRequest | null;
  open: boolean;
  onClose: () => void;
  onApprove: () => void;
  onReject: () => void;
}

function TransferDetailModal({
  request,
  open,
  onClose,
  onApprove,
  onReject,
}: TransferDetailModalProps) {
  if (request === null) {
    return null;
  }
  const pending = request.status === "PENDING";
  return (
    <Modal
      open={open}
      title={`Transfer request · ${request.studentName}`}
      description={request.enrollmentNumber}
      size="lg"
      onClose={onClose}
      footer={
        pending ? (
          <>
            <Button variant="secondary" onClick={onClose}>
              Close
            </Button>
            <Button variant="danger" onClick={onReject}>
              Reject
            </Button>
            <Button variant="primary" onClick={onApprove}>
              Approve
            </Button>
          </>
        ) : (
          <Button variant="secondary" onClick={onClose}>
            Close
          </Button>
        )
      }
    >
      <div className="space-y-4">
        <div className="flex items-center gap-3">
          <StatusBadge tone={TRANSFER_STATUS_TONES[request.status]}>
            {TRANSFER_STATUS_LABELS[request.status]}
          </StatusBadge>
          <span className="text-xs text-slate-500">
            Requested {formatDateTime(request.createdAt)}
          </span>
        </div>

        <dl className="grid gap-3 sm:grid-cols-2">
          <Detail label="From course" value={request.fromCourseName} />
          <Detail label="From section" value={request.fromSectionName} />
          <Detail
            label="To course"
            value={`${request.toCourseCode} · ${request.toCourseName}`}
          />
          <Detail label="To section" value={request.toSectionName} />
          <Detail label="Target batch" value={request.toBatchName} />
          <Detail label="Academic year" value={request.toAcademicYearCode} />
        </dl>

        <div>
          <p className="text-sm font-medium text-slate-700">Reason given</p>
          <p className="mt-1 whitespace-pre-line text-sm text-slate-600">
            {request.reason}
          </p>
        </div>

        {request.decidedAt !== null ? (
          <div className="rounded-md border border-slate-200 bg-slate-50 p-3">
            <p className="text-sm font-medium text-slate-700">
              Decided {formatDate(request.decidedAt)}
              {request.decidedByName === null
                ? ""
                : ` by ${request.decidedByName}`}
            </p>
            {request.decisionReason !== null ? (
              <p className="mt-1 text-sm text-slate-600">
                {request.decisionReason}
              </p>
            ) : null}
            {request.resultingEnrollmentId !== null ? (
              <p className="mt-1 text-xs text-slate-500">
                New enrollment #{request.resultingEnrollmentId} is active.
              </p>
            ) : null}
          </div>
        ) : null}
      </div>
    </Modal>
  );
}

function Detail({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">
        {label}
      </dt>
      <dd className="mt-0.5 text-sm text-slate-800">{value}</dd>
    </div>
  );
}

interface RejectTransferModalProps {
  open: boolean;
  reason: string;
  error: string | null;
  pending: boolean;
  onChangeReason: (value: string) => void;
  onClose: () => void;
  onConfirm: () => void;
}

function RejectTransferModal({
  open,
  reason,
  error,
  pending,
  onChangeReason,
  onClose,
  onConfirm,
}: RejectTransferModalProps) {
  const fieldId = useId();
  return (
    <Modal
      open={open}
      title="Reject this transfer?"
      description="The student sees the reason, so write something they can act on."
      onClose={onClose}
      footer={
        <>
          <Button variant="secondary" onClick={onClose} disabled={pending}>
            Cancel
          </Button>
          <Button variant="danger" onClick={onConfirm} disabled={pending}>
            {pending ? "Rejecting." : "Reject transfer"}
          </Button>
        </>
      }
    >
      <div className="space-y-4">
        <TextareaField
          id={`${fieldId}-rejection-reason`}
          label="Reason"
          required
          rows={4}
          value={reason}
          placeholder="Why is this request rejected?"
          error={error ?? undefined}
          onChange={onChangeReason}
        />
      </div>
    </Modal>
  );
}
