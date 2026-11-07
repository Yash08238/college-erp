import { useState } from "react";
import { useNavigate } from "react-router-dom";
import type { AdmissionApplication, ApplicationStatus } from "../api/types";
import { listAdmissions } from "../api/resources";
import { ApplicationFormModal } from "../components/ApplicationFormModal";
import { Button } from "../components/Button";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import { ParentFilter, SearchInput } from "../components/Filters";
import { LookupError } from "../components/LookupError";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUS_OPTIONS,
  APPLICATION_STATUS_TONES,
  formatDateTime,
} from "../lib/labels";
import { loadAdmissionCatalogue } from "../lib/optionSources";
import { useAsyncResource } from "../lib/useAsyncResource";
import { useResourceList } from "../lib/useResourceList";

function toStatusFilter(value: string): ApplicationStatus | undefined {
  const match = APPLICATION_STATUS_OPTIONS.find(
    (option) => option.value === value,
  );
  return match?.value;
}

function toIdFilter(value: string): number | undefined {
  if (value === "") {
    return undefined;
  }
  const parsed = Number(value);
  return Number.isInteger(parsed) && parsed > 0 ? parsed : undefined;
}

export function ApplicationsPage() {
  const navigate = useNavigate();
  const catalogue = useAsyncResource(
    loadAdmissionCatalogue,
    "admission-catalogue",
  );

  const list = useResourceList<AdmissionApplication>(
    (query) =>
      listAdmissions({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        status: toStatusFilter(query.filters.status ?? ""),
        programId: toIdFilter(query.filters.programId ?? ""),
        academicYearId: toIdFilter(query.filters.academicYearId ?? ""),
      }),
    { sort: "createdAt:desc" },
  );

  const [formOpen, setFormOpen] = useState(false);

  const openCreate = () => {
    setFormOpen(true);
  };

  const columns: ReadonlyArray<Column<AdmissionApplication>> = [
    {
      key: "applicationNumber",
      header: "Application",
      sortField: "applicationNumber",
      render: (row) => (
        <span className="font-mono text-xs text-slate-700">
          {row.applicationNumber}
        </span>
      ),
    },
    {
      key: "applicant",
      header: "Applicant",
      sortField: "fullName",
      render: (row) => (
        <div className="flex flex-col">
          <span className="font-medium text-slate-900">{row.fullName}</span>
          <span className="text-xs text-slate-500">{row.email}</span>
        </div>
      ),
    },
    { key: "program", header: "Program", render: (row) => row.programName },
    { key: "batch", header: "Batch", render: (row) => row.batchName },
    { key: "section", header: "Section", render: (row) => row.sectionName },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusBadge tone={APPLICATION_STATUS_TONES[row.status]}>
          {APPLICATION_STATUS_LABELS[row.status]}
        </StatusBadge>
      ),
    },
    {
      key: "createdAt",
      header: "Submitted",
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
            onClick={() => navigate(`/admissions/${row.id}`)}
            aria-label={`Open application ${row.applicationNumber}`}
          >
            Open
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Admissions"
        description="Intake pipeline: submit an application, verify its document checklist, then approve or reject it."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New application
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="application-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search number, name or email"
          />
          <ParentFilter
            id="application-status-filter"
            label="Status"
            allLabel="All statuses"
            value={list.query.filters.status ?? ""}
            options={APPLICATION_STATUS_OPTIONS}
            onChange={(value) => list.setFilter("status", value)}
          />
          <ParentFilter
            id="application-program-filter"
            label="Program"
            allLabel="All programs"
            value={list.query.filters.programId ?? ""}
            options={catalogue.data?.programs ?? []}
            onChange={(value) => list.setFilter("programId", value)}
            disabled={catalogue.loading}
          />
          <ParentFilter
            id="application-year-filter"
            label="Academic year"
            allLabel="All academic years"
            value={list.query.filters.academicYearId ?? ""}
            options={catalogue.data?.academicYears ?? []}
            onChange={(value) => list.setFilter("academicYearId", value)}
            disabled={catalogue.loading}
          />
        </div>

        <LookupError
          sources={[
            {
              label: "admission filters",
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
                title="No applications match these filters"
                description="Adjust the filters, or register the first applicant."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New application
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="Admission applications"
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

      <ApplicationFormModal
        open={formOpen}
        application={null}
        catalogue={catalogue.data}
        catalogueLoading={catalogue.loading}
        catalogueError={catalogue.error?.message ?? null}
        onClose={() => setFormOpen(false)}
        onSaved={(saved) => {
          setFormOpen(false);
          navigate(`/admissions/${saved.id}`);
        }}
      />
    </div>
  );
}
