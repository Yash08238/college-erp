import { useState } from "react";
import type { FormEvent, ReactNode } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import type {
  AdmissionApplication,
  AdmissionDocument,
  ApprovalResult,
  DocumentType,
} from "../api/types";
import {
  addAdmissionDocument,
  approveAdmission,
  getAdmission,
  listAdmissionDocuments,
  markAdmissionUnderReview,
  rejectAdmission,
  verifyAdmissionDocument,
} from "../api/resources";
import { ApplicationFormModal } from "../components/ApplicationFormModal";
import { Button } from "../components/Button";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import {
  CheckboxField,
  SelectField,
  TextField,
  TextareaField,
} from "../components/FormField";
import { LoadingState } from "../components/LoadingState";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { StatusBadge } from "../components/StatusBadge";
import {
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUS_TONES,
  DOCUMENT_TYPE_LABELS,
  DOCUMENT_TYPE_OPTIONS,
  MANDATORY_DOCUMENT_TYPES,
  formatDate,
  formatDateTime,
} from "../lib/labels";
import { loadAdmissionCatalogue } from "../lib/optionSources";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useSubmit } from "../lib/useSubmit";
import { collectErrors, hasErrors, requireText } from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface ApplicationDetail {
  application: AdmissionApplication;
  documents: AdmissionDocument[];
}

interface DocumentForm {
  documentType: string;
  fileReference: string;
  remarks: string;
}

const EMPTY_DOCUMENT_FORM: DocumentForm = {
  documentType: "",
  fileReference: "",
  remarks: "",
};

function toDocumentType(value: string): DocumentType | null {
  const match = DOCUMENT_TYPE_OPTIONS.find((option) => option.value === value);
  return match?.value ?? null;
}

/** Mandatory checklist items still blocking an approval, with the reason. */
function pendingChecklist(documents: AdmissionDocument[]): string[] {
  const pending: string[] = [];
  for (const type of MANDATORY_DOCUMENT_TYPES) {
    const document = documents.find((item) => item.documentType === type);
    if (document === undefined) {
      pending.push(`${DOCUMENT_TYPE_LABELS[type]} (missing)`);
    } else if (!document.verified) {
      pending.push(`${DOCUMENT_TYPE_LABELS[type]} (unverified)`);
    }
  }
  return pending;
}

function Detail({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div>
      <dt className="text-xs font-semibold uppercase tracking-wide text-slate-500">
        {label}
      </dt>
      <dd className="mt-0.5 text-sm text-slate-800">{children}</dd>
    </div>
  );
}

export function ApplicationDetailPage() {
  const params = useParams<{ id: string }>();
  const applicationId = Number(params.id);
  const isValidId = Number.isInteger(applicationId) && applicationId > 0;

  if (!isValidId) {
    return (
      <EmptyState
        title="Application not found"
        description="The identifier in the address is not a valid application id."
        action={
          <Link
            to="/admissions"
            className="text-sm font-medium text-indigo-600 hover:text-indigo-800"
          >
            Back to admissions
          </Link>
        }
      />
    );
  }

  return <ApplicationDetailView applicationId={applicationId} />;
}

function ApplicationDetailView({ applicationId }: { applicationId: number }) {
  const navigate = useNavigate();
  const resource = useAsyncResource<ApplicationDetail>(
    async () => {
      const [application, documents] = await Promise.all([
        getAdmission(applicationId),
        listAdmissionDocuments(applicationId),
      ]);
      return { application, documents };
    },
    `admission-${String(applicationId)}`,
  );

  const reviewAction = useSubmit();
  const approveAction = useSubmit();
  const rejectAction = useSubmit();
  const documentAction = useSubmit();
  const verifyAction = useSubmit();

  const [editOpen, setEditOpen] = useState(false);
  const [approveOpen, setApproveOpen] = useState(false);
  const [approval, setApproval] = useState<ApprovalResult | null>(null);
  const [rejectOpen, setRejectOpen] = useState(false);
  const [rejectReason, setRejectReason] = useState("");
  const [rejectErrors, setRejectErrors] = useState<FieldErrors>({});
  const [documentOpen, setDocumentOpen] = useState(false);
  const [documentForm, setDocumentForm] =
    useState<DocumentForm>(EMPTY_DOCUMENT_FORM);
  const [documentErrors, setDocumentErrors] = useState<FieldErrors>({});
  const [verifyTarget, setVerifyTarget] = useState<AdmissionDocument | null>(
    null,
  );
  const [verifyComment, setVerifyComment] = useState("");
  const [verifyDecision, setVerifyDecision] = useState(true);

  if (resource.error !== null) {
    return (
      <div>
        <PageHeader
          title="Application"
          actions={
            <Button onClick={() => navigate("/admissions")}>
              Back to admissions
            </Button>
          }
        />
        <ErrorBanner
          message={resource.error.message}
          onRetry={resource.reload}
        />
      </div>
    );
  }

  if (resource.data === null) {
    return <LoadingState label="Loading the application." />;
  }

  const { application, documents } = resource.data;
  const isOpen =
    application.status === "SUBMITTED" || application.status === "UNDER_REVIEW";
  const pending = pendingChecklist(documents);

  const handleMarkUnderReview = async () => {
    const ok = await reviewAction.run(async () => {
      await markAdmissionUnderReview(applicationId);
    });
    if (ok) {
      resource.reload();
    }
  };

  const handleApprove = async () => {
    const ok = await approveAction.run(async () => {
      const result = await approveAdmission(applicationId);
      setApproval(result);
    });
    if (ok) {
      setApproveOpen(false);
      resource.reload();
    }
  };

  const handleReject = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const reason = rejectReason.trim();
    const nextErrors = collectErrors([
      ["reason", requireText(reason, "Rejection reason", 400)],
    ]);
    setRejectErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }
    const ok = await rejectAction.run(async () => {
      await rejectAdmission(applicationId, reason);
    });
    if (ok) {
      setRejectOpen(false);
      setRejectReason("");
      resource.reload();
    }
  };

  const openDocumentModal = () => {
    setDocumentForm(EMPTY_DOCUMENT_FORM);
    setDocumentErrors({});
    documentAction.clearError();
    setDocumentOpen(true);
  };

  const handleAddDocument = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const documentType = toDocumentType(documentForm.documentType);
    const remarks = documentForm.remarks.trim();
    const nextErrors = collectErrors([
      [
        "documentType",
        documentType === null ? "Document type is required." : null,
      ],
      [
        "fileReference",
        requireText(documentForm.fileReference, "File reference", 200),
      ],
      [
        "remarks",
        remarks.length > 400 ? "Remarks must be at most 400 characters." : null,
      ],
    ]);
    setDocumentErrors(nextErrors);
    if (hasErrors(nextErrors) || documentType === null) {
      return;
    }
    const ok = await documentAction.run(async () => {
      await addAdmissionDocument(applicationId, {
        documentType,
        fileReference: documentForm.fileReference.trim(),
        remarks: remarks.length === 0 ? null : remarks,
      });
    });
    if (ok) {
      setDocumentOpen(false);
      resource.reload();
    }
  };

  const openVerifyModal = (document: AdmissionDocument) => {
    setVerifyTarget(document);
    setVerifyDecision(true);
    setVerifyComment(document.remarks ?? "");
    verifyAction.clearError();
  };

  const handleVerify = async () => {
    if (verifyTarget === null) {
      return;
    }
    const remarks = verifyComment.trim();
    const ok = await verifyAction.run(async () => {
      await verifyAdmissionDocument(applicationId, verifyTarget.id, {
        verified: verifyDecision,
        remarks: remarks.length === 0 ? null : remarks,
      });
    });
    if (ok) {
      setVerifyTarget(null);
      resource.reload();
    }
  };

  const documentColumns: ReadonlyArray<Column<AdmissionDocument>> = [
    {
      key: "documentType",
      header: "Document",
      render: (row) => DOCUMENT_TYPE_LABELS[row.documentType],
    },
    {
      key: "fileReference",
      header: "Reference",
      render: (row) => (
        <span className="break-all font-mono text-xs text-slate-700">
          {row.fileReference}
        </span>
      ),
    },
    {
      key: "remarks",
      header: "Remarks",
      render: (row) => row.remarks ?? "—",
    },
    {
      key: "verified",
      header: "Verification",
      render: (row) =>
        row.verified ? (
          <div className="flex flex-col gap-0.5">
            <StatusBadge tone="success">Verified</StatusBadge>
            <span className="text-xs text-slate-500">
              {row.verifiedByName ?? "Unknown"} ·{" "}
              {formatDateTime(row.verifiedAt)}
            </span>
          </div>
        ) : (
          <StatusBadge tone="warning">Pending</StatusBadge>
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
            onClick={() => openVerifyModal(row)}
            aria-label={`${row.verified ? "Update verification for" : "Verify"} ${DOCUMENT_TYPE_LABELS[row.documentType]}`}
          >
            {row.verified ? "Update" : "Verify"}
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <div className="mb-3">
        <Button variant="link" onClick={() => navigate("/admissions")}>
          Back to admissions
        </Button>
      </div>

      <PageHeader
        title={`Application ${application.applicationNumber}`}
        description={`${application.fullName} · ${application.programName} · ${application.batchName} / ${application.sectionName}`}
        actions={
          <div className="flex flex-wrap gap-2">
            {isOpen ? (
              <Button onClick={() => setEditOpen(true)}>Edit details</Button>
            ) : null}
            {application.status === "SUBMITTED" ? (
              <Button
                disabled={reviewAction.pending}
                onClick={() => void handleMarkUnderReview()}
              >
                {reviewAction.pending ? "Starting." : "Start review"}
              </Button>
            ) : null}
            {isOpen ? (
              <>
                <Button
                  variant="danger"
                  onClick={() => {
                    rejectAction.clearError();
                    setRejectOpen(true);
                  }}
                >
                  Reject
                </Button>
                <Button
                  variant="primary"
                  onClick={() => {
                    approveAction.clearError();
                    setApproveOpen(true);
                  }}
                >
                  Approve
                </Button>
              </>
            ) : null}
          </div>
        }
      />

      {reviewAction.error !== null ? (
        <div className="mb-4">
          <ErrorBanner message={reviewAction.error} />
        </div>
      ) : null}

      <div className="grid gap-4 lg:grid-cols-3">
        <section className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm lg:col-span-2">
          <h2 className="text-base font-semibold text-slate-900">Applicant</h2>
          <dl className="mt-4 grid gap-4 sm:grid-cols-2">
            <Detail label="Full name">{application.fullName}</Detail>
            <Detail label="Email">{application.email}</Detail>
            <Detail label="Phone">{application.phone}</Detail>
            <Detail label="Date of birth">
              {formatDate(application.dateOfBirth)}
            </Detail>
            <Detail label="Address">{application.address ?? "—"}</Detail>
            <Detail label="Submitted">
              {formatDateTime(application.createdAt)}
            </Detail>
            <Detail label="Academic year">
              {application.academicYearCode}
            </Detail>
            <Detail label="Program">{application.programName}</Detail>
            <Detail label="Batch">{application.batchName}</Detail>
            <Detail label="Section">{application.sectionName}</Detail>
          </dl>
        </section>

        <section className="rounded-lg border border-slate-200 bg-white p-5 shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">Decision</h2>
          <div className="mt-3">
            <StatusBadge tone={APPLICATION_STATUS_TONES[application.status]}>
              {APPLICATION_STATUS_LABELS[application.status]}
            </StatusBadge>
          </div>
          <dl className="mt-4 grid gap-4">
            <Detail label="Decided by">
              {application.decidedByName ?? "—"}
            </Detail>
            <Detail label="Decided at">
              {formatDateTime(application.decidedAt)}
            </Detail>
            <Detail label="Reason">{application.decisionReason ?? "—"}</Detail>
          </dl>
          <div className="mt-4 border-t border-slate-200 pt-3">
            <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
              Document checklist
            </p>
            {pending.length === 0 ? (
              <p className="mt-1 text-sm text-emerald-700">
                All mandatory documents are verified.
              </p>
            ) : (
              <p className="mt-1 text-sm text-amber-800">
                Blocking approval: {pending.join(", ")}.
              </p>
            )}
          </div>
        </section>
      </div>

      <section className="mt-4 rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 px-4 py-3">
          <h2 className="text-base font-semibold text-slate-900">Documents</h2>
          {isOpen ? (
            <Button variant="primary" onClick={openDocumentModal}>
              Add document
            </Button>
          ) : null}
        </div>
        {documents.length === 0 ? (
          <EmptyState
            title="No documents attached"
            description="Marksheet, ID proof and photograph must be attached and verified before the application can be approved."
            action={
              isOpen ? (
                <Button variant="primary" onClick={openDocumentModal}>
                  Add document
                </Button>
              ) : undefined
            }
          />
        ) : (
          <DataTable
            caption="Application documents"
            columns={documentColumns}
            rows={documents}
            getRowKey={(row) => row.id}
            sort=""
            loading={resource.loading}
          />
        )}
      </section>

      {editOpen ? (
        <ApplicationEditModal
          application={application}
          onClose={() => setEditOpen(false)}
          onSaved={() => {
            setEditOpen(false);
            resource.reload();
          }}
        />
      ) : null}

      <Modal
        open={approveOpen}
        title={`Approve ${application.applicationNumber}`}
        onClose={() => setApproveOpen(false)}
        footer={
          <>
            <Button
              onClick={() => setApproveOpen(false)}
              disabled={approveAction.pending}
            >
              Cancel
            </Button>
            <Button
              variant="primary"
              disabled={approveAction.pending}
              onClick={() => void handleApprove()}
            >
              {approveAction.pending
                ? "Approving."
                : "Approve and create student"}
            </Button>
          </>
        }
      >
        <div className="space-y-3 text-sm text-slate-600">
          {approveAction.error !== null ? (
            <ErrorBanner message={approveAction.error} />
          ) : null}
          <p>
            Approval creates the login account, the student record and the
            active enrollment in one transaction. If any step fails, nothing is
            saved.
          </p>
          <ul className="list-disc space-y-1 pl-5">
            <li>Username: {application.email}</li>
            <li>Temporary password: generated and shown once</li>
            <li>Seats checked against the section and batch limits</li>
          </ul>
          {pending.length > 0 ? (
            <p className="text-amber-800">
              Blocking approval: {pending.join(", ")}.
            </p>
          ) : null}
        </div>
      </Modal>

      <Modal
        open={approval !== null}
        title="Student account created"
        onClose={() => setApproval(null)}
        footer={
          <Button variant="primary" onClick={() => setApproval(null)}>
            Done
          </Button>
        }
      >
        {approval !== null ? (
          <div className="space-y-4 text-sm text-slate-600">
            <p className="rounded-md border border-amber-200 bg-amber-50 px-3 py-2 text-amber-900">
              The temporary password is shown once and is not stored in readable
              form. Copy it now and hand it to the student.
            </p>
            <dl className="grid gap-3 sm:grid-cols-2">
              <Detail label="Enrollment number">
                <span className="font-mono">{approval.enrollmentNumber}</span>
              </Detail>
              <Detail label="Username">
                <span className="font-mono">{approval.username}</span>
              </Detail>
              <Detail label="Temporary password">
                <span className="font-mono text-base text-slate-900">
                  {approval.temporaryPassword}
                </span>
              </Detail>
              <Detail label="Student id">{approval.studentId}</Detail>
            </dl>
          </div>
        ) : null}
      </Modal>

      <Modal
        open={rejectOpen}
        title={`Reject ${application.applicationNumber}`}
        onClose={() => setRejectOpen(false)}
        footer={
          <>
            <Button
              onClick={() => setRejectOpen(false)}
              disabled={rejectAction.pending}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              form="reject-form"
              variant="danger"
              disabled={rejectAction.pending}
            >
              {rejectAction.pending ? "Rejecting." : "Reject application"}
            </Button>
          </>
        }
      >
        {rejectAction.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={rejectAction.error} />
          </div>
        ) : null}
        <form
          id="reject-form"
          className="space-y-3"
          onSubmit={(event) => void handleReject(event)}
          noValidate
        >
          <p className="text-sm text-slate-600">
            A rejection is final. The reason is stored on the application and in
            the audit trail.
          </p>
          <TextareaField
            id="reject-reason"
            label="Reason"
            value={rejectReason}
            onChange={setRejectReason}
            error={rejectErrors.reason}
            rows={3}
            required
          />
        </form>
      </Modal>

      <Modal
        open={documentOpen}
        title="Add document"
        onClose={() => setDocumentOpen(false)}
        footer={
          <>
            <Button
              onClick={() => setDocumentOpen(false)}
              disabled={documentAction.pending}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              form="document-form"
              variant="primary"
              disabled={documentAction.pending}
            >
              {documentAction.pending ? "Saving." : "Save"}
            </Button>
          </>
        }
      >
        {documentAction.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={documentAction.error} />
          </div>
        ) : null}
        <form
          id="document-form"
          className="space-y-4"
          onSubmit={(event) => void handleAddDocument(event)}
          noValidate
        >
          <SelectField
            id="document-type"
            label="Document type"
            value={documentForm.documentType}
            options={DOCUMENT_TYPE_OPTIONS}
            placeholder="Select a document type"
            error={documentErrors.documentType}
            onChange={(value) =>
              setDocumentForm({ ...documentForm, documentType: value })
            }
            required
          />
          <TextField
            id="document-reference"
            label="File reference"
            value={documentForm.fileReference}
            onChange={(value) =>
              setDocumentForm({ ...documentForm, fileReference: value })
            }
            error={documentErrors.fileReference}
            hint="Where the paper or scan is filed (for example the intake folder and page). File upload arrives in a later phase."
            required
          />
          <TextareaField
            id="document-remarks"
            label="Remarks"
            value={documentForm.remarks}
            onChange={(value) =>
              setDocumentForm({ ...documentForm, remarks: value })
            }
            error={documentErrors.remarks}
            hint="Optional, up to 400 characters."
          />
        </form>
      </Modal>

      <Modal
        open={verifyTarget !== null}
        title={`Verify ${verifyTarget === null ? "document" : DOCUMENT_TYPE_LABELS[verifyTarget.documentType]}`}
        onClose={() => setVerifyTarget(null)}
        footer={
          <>
            <Button
              onClick={() => setVerifyTarget(null)}
              disabled={verifyAction.pending}
            >
              Cancel
            </Button>
            <Button
              variant="primary"
              disabled={verifyAction.pending}
              onClick={() => void handleVerify()}
            >
              {verifyAction.pending ? "Saving." : "Save verification"}
            </Button>
          </>
        }
      >
        {verifyAction.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={verifyAction.error} />
          </div>
        ) : null}
        <div className="space-y-4">
          <div className="rounded-md border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-600">
            <p className="font-mono text-xs break-all">
              {verifyTarget?.fileReference ?? ""}
            </p>
          </div>
          <CheckboxField
            id="document-verified"
            label="Document checked and accepted"
            checked={verifyDecision}
            onChange={setVerifyDecision}
            hint="An unverified mandatory document blocks approval."
          />
          <TextareaField
            id="document-verify-remarks"
            label="Remarks"
            value={verifyComment}
            onChange={setVerifyComment}
            hint="Optional, up to 400 characters."
          />
        </div>
      </Modal>
    </div>
  );
}

/** Loads the dropdown catalogue only once the edit dialog is opened. */
function ApplicationEditModal({
  application,
  onClose,
  onSaved,
}: {
  application: AdmissionApplication;
  onClose: () => void;
  onSaved: (application: AdmissionApplication) => void;
}) {
  const catalogue = useAsyncResource(
    loadAdmissionCatalogue,
    "admission-catalogue",
  );

  return (
    <ApplicationFormModal
      open
      application={application}
      catalogue={catalogue.data}
      catalogueLoading={catalogue.loading}
      catalogueError={catalogue.error?.message ?? null}
      onClose={onClose}
      onSaved={onSaved}
    />
  );
}
