/**
 * Create/edit form for an admission application. Kept out of the list page so
 * the detail screen can reuse it for corrections before a decision is made.
 */

import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { toApiRequestError } from "../api/client";
import type { AdmissionApplication, ApplicationInput } from "../api/types";
import { createAdmission, updateAdmission } from "../api/resources";
import type { AdmissionCatalogue } from "../lib/optionSources";
import { batchChoicesFor, sectionChoicesFor } from "../lib/optionSources";
import {
  collectErrors,
  hasErrors,
  requireText,
  toInteger,
  validateEmail,
  validateIsoDate,
  validatePositiveId,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";
import { Button } from "./Button";
import { ErrorBanner } from "./ErrorBanner";
import { SelectField, TextField, TextareaField } from "./FormField";
import { Modal } from "./Modal";

interface ApplicationForm {
  fullName: string;
  email: string;
  phone: string;
  dateOfBirth: string;
  address: string;
  academicYearId: string;
  programId: string;
  batchId: string;
  sectionId: string;
}

const EMPTY_FORM: ApplicationForm = {
  fullName: "",
  email: "",
  phone: "",
  dateOfBirth: "",
  address: "",
  academicYearId: "",
  programId: "",
  batchId: "",
  sectionId: "",
};

const PHONE_PATTERN = /^[0-9+-]{6,20}$/;

function validatePhone(value: string): string | null {
  if (value.trim().length === 0) {
    return "Phone is required.";
  }
  return PHONE_PATTERN.test(value.trim())
    ? null
    : "Phone must be 6-20 characters using digits, + or -.";
}

function toForm(application: AdmissionApplication | null): ApplicationForm {
  if (application === null) {
    return EMPTY_FORM;
  }
  return {
    fullName: application.fullName,
    email: application.email,
    phone: application.phone,
    dateOfBirth: application.dateOfBirth,
    address: application.address ?? "",
    academicYearId: String(application.academicYearId),
    programId: String(application.programId),
    batchId: String(application.batchId),
    sectionId: String(application.sectionId),
  };
}

export interface ApplicationFormModalProps {
  open: boolean;
  /** `null` creates a new application, otherwise the record is edited. */
  application: AdmissionApplication | null;
  catalogue: AdmissionCatalogue | null;
  catalogueLoading: boolean;
  catalogueError: string | null;
  onClose: () => void;
  onSaved: (application: AdmissionApplication) => void;
}

export function ApplicationFormModal({
  open,
  application,
  catalogue,
  catalogueLoading,
  catalogueError,
  onClose,
  onSaved,
}: ApplicationFormModalProps) {
  const [form, setForm] = useState<ApplicationForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [pending, setPending] = useState(false);
  const [submitError, setSubmitError] = useState<string | null>(null);

  useEffect(() => {
    if (!open) {
      return;
    }
    setForm(toForm(application));
    setErrors({});
    setSubmitError(null);
  }, [open, application]);

  const batchOptions = batchChoicesFor(
    catalogue,
    form.programId,
    form.academicYearId,
  );
  const sectionOptions = sectionChoicesFor(catalogue, form.batchId);

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const dateOfBirth = form.dateOfBirth.trim();
    const address = form.address.trim();
    const birthError =
      validateIsoDate(dateOfBirth, "Date of birth") ??
      (dateOfBirth.length > 0 && new Date(dateOfBirth).getTime() > Date.now()
        ? "Date of birth must be in the past."
        : null);
    const nextErrors = collectErrors([
      ["fullName", requireText(form.fullName, "Full name", 120)],
      ["email", validateEmail(form.email)],
      ["phone", validatePhone(form.phone)],
      ["dateOfBirth", birthError],
      [
        "address",
        address.length > 400 ? "Address must be at most 400 characters." : null,
      ],
      [
        "academicYearId",
        validatePositiveId(form.academicYearId, "Academic year"),
      ],
      ["programId", validatePositiveId(form.programId, "Program")],
      ["batchId", validatePositiveId(form.batchId, "Batch")],
      ["sectionId", validatePositiveId(form.sectionId, "Section")],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const input: ApplicationInput = {
      fullName: form.fullName.trim(),
      email: form.email.trim(),
      phone: form.phone.trim(),
      dateOfBirth,
      address: address.length === 0 ? null : address,
      academicYearId: toInteger(form.academicYearId),
      programId: toInteger(form.programId),
      batchId: toInteger(form.batchId),
      sectionId: toInteger(form.sectionId),
    };

    setPending(true);
    setSubmitError(null);
    try {
      const saved =
        application === null
          ? await createAdmission(input)
          : await updateAdmission(application.id, input);
      onSaved(saved);
    } catch (cause) {
      const apiError = toApiRequestError(cause);
      setSubmitError(apiError.message);
      if (Object.keys(apiError.details).length > 0) {
        setErrors(apiError.details);
      }
    } finally {
      setPending(false);
    }
  };

  return (
    <Modal
      open={open}
      size="lg"
      title={
        application === null
          ? "New admission application"
          : `Edit ${application.applicationNumber}`
      }
      description="The batch and section lists follow the chosen academic year and program."
      onClose={onClose}
      footer={
        <>
          <Button onClick={onClose} disabled={pending}>
            Cancel
          </Button>
          <Button
            type="submit"
            form="application-form"
            variant="primary"
            disabled={pending}
          >
            {pending ? "Saving." : "Save"}
          </Button>
        </>
      }
    >
      {submitError !== null ? (
        <div className="mb-4">
          <ErrorBanner message={submitError} />
        </div>
      ) : null}
      {catalogueError !== null ? (
        <div className="mb-4">
          <ErrorBanner message={catalogueError} />
        </div>
      ) : null}
      <form
        id="application-form"
        className="space-y-4"
        onSubmit={(event) => void handleSubmit(event)}
        noValidate
      >
        <div className="grid gap-4 sm:grid-cols-2">
          <TextField
            id="application-full-name"
            label="Full name"
            value={form.fullName}
            onChange={(value) => setForm({ ...form, fullName: value })}
            error={errors.fullName}
            autoComplete="name"
            required
          />
          <TextField
            id="application-email"
            label="Email"
            type="email"
            value={form.email}
            onChange={(value) => setForm({ ...form, email: value })}
            error={errors.email}
            hint="Becomes the student login username on approval."
            autoComplete="email"
            required
          />
          <TextField
            id="application-phone"
            label="Phone"
            value={form.phone}
            onChange={(value) => setForm({ ...form, phone: value })}
            error={errors.phone}
            autoComplete="tel"
            required
          />
          <TextField
            id="application-date-of-birth"
            label="Date of birth"
            type="date"
            value={form.dateOfBirth}
            onChange={(value) => setForm({ ...form, dateOfBirth: value })}
            error={errors.dateOfBirth}
            required
          />
        </div>

        <TextareaField
          id="application-address"
          label="Address"
          value={form.address}
          onChange={(value) => setForm({ ...form, address: value })}
          error={errors.address}
          hint="Optional, up to 400 characters."
        />

        <div className="grid gap-4 sm:grid-cols-2">
          <SelectField
            id="application-academic-year"
            label="Academic year"
            value={form.academicYearId}
            options={catalogue?.academicYears ?? []}
            placeholder={
              catalogueLoading ? "Loading academic years." : "Select a year"
            }
            disabled={catalogueLoading}
            error={errors.academicYearId}
            onChange={(value) =>
              setForm({
                ...form,
                academicYearId: value,
                batchId: "",
                sectionId: "",
              })
            }
            required
          />
          <SelectField
            id="application-program"
            label="Program"
            value={form.programId}
            options={catalogue?.programs ?? []}
            placeholder={
              catalogueLoading ? "Loading programs." : "Select a program"
            }
            disabled={catalogueLoading}
            error={errors.programId}
            onChange={(value) =>
              setForm({ ...form, programId: value, batchId: "", sectionId: "" })
            }
            required
          />
          <SelectField
            id="application-batch"
            label="Batch"
            value={form.batchId}
            options={batchOptions}
            placeholder={
              batchOptions.length === 0
                ? "No active batch for this program and year"
                : "Select a batch"
            }
            disabled={batchOptions.length === 0}
            error={errors.batchId}
            onChange={(value) =>
              setForm({ ...form, batchId: value, sectionId: "" })
            }
            required
          />
          <SelectField
            id="application-section"
            label="Section"
            value={form.sectionId}
            options={sectionOptions}
            placeholder={
              sectionOptions.length === 0
                ? "No active section for this batch"
                : "Select a section"
            }
            disabled={sectionOptions.length === 0}
            error={errors.sectionId}
            onChange={(value) => setForm({ ...form, sectionId: value })}
            required
          />
        </div>
      </form>
    </Modal>
  );
}
