/**
 * Dropdown sources. Each requests the first 100 active records: enough for the
 * Phase 1 catalogue, but a real typeahead is needed once a table passes 100 rows.
 */

import {
  listAcademicYears,
  listBatches,
  listCourses,
  listDepartments,
  listPrograms,
  listSections,
  listSubjects,
  listUsers,
} from "../api/resources";
import type { SelectOption } from "./useOptions";

const OPTION_PAGE_SIZE = 100;

function subjectLabel(code: string, name: string): string {
  return `${code} · ${name}`;
}

export async function loadDepartmentOptions(): Promise<SelectOption[]> {
  const page = await listDepartments({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: subjectLabel(item.code, item.name),
  }));
}

export async function loadProgramOptions(): Promise<SelectOption[]> {
  const page = await listPrograms({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: subjectLabel(item.code, item.name),
  }));
}

export async function loadCourseOptions(): Promise<SelectOption[]> {
  const page = await listCourses({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: subjectLabel(item.code, item.name),
  }));
}

export async function loadAcademicYearOptions(): Promise<SelectOption[]> {
  const page = await listAcademicYears({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "code:desc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: item.code,
  }));
}

export async function loadBatchOptions(): Promise<SelectOption[]> {
  const page = await listBatches({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: `${subjectLabel(item.courseCode, item.name)} (${item.academicYearCode})`,
  }));
}

export async function loadSectionOptions(): Promise<SelectOption[]> {
  const page = await listSections({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: `${item.batchName} · ${item.name}`,
  }));
}

export async function loadSubjectOptions(): Promise<SelectOption[]> {
  const page = await listSubjects({
    page: 0,
    size: OPTION_PAGE_SIZE,
    active: true,
    sort: "name:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: subjectLabel(item.code, item.name),
  }));
}

export async function loadFacultyOptions(): Promise<SelectOption[]> {
  const page = await listUsers({
    page: 0,
    size: OPTION_PAGE_SIZE,
    role: "FACULTY",
    status: "ACTIVE",
    sort: "fullName:asc",
  });
  return page.content.map((item) => ({
    value: String(item.id),
    label: `${item.fullName} (${item.username})`,
  }));
}

/* ------------------------------------------------------- admission catalogue */

/** A batch choice plus the parent IDs the admission form has to cascade on. */
export interface BatchChoice {
  option: SelectOption;
  programId: number;
  academicYearId: number;
}

export interface SectionChoice {
  option: SelectOption;
  batchId: number;
}

export interface AdmissionCatalogue {
  academicYears: SelectOption[];
  programs: SelectOption[];
  batches: ReadonlyArray<BatchChoice>;
  sections: ReadonlyArray<SectionChoice>;
}

/**
 * One snapshot of the active records an admission form needs. Five requests of
 * at most 100 rows each, filtered client-side so the batch and section lists
 * stay consistent with the chosen program and academic year.
 */
export async function loadAdmissionCatalogue(): Promise<AdmissionCatalogue> {
  const [years, programs, courses, batches, sections] = await Promise.all([
    listAcademicYears({
      page: 0,
      size: OPTION_PAGE_SIZE,
      active: true,
      sort: "code:desc",
    }),
    listPrograms({
      page: 0,
      size: OPTION_PAGE_SIZE,
      active: true,
      sort: "name:asc",
    }),
    listCourses({
      page: 0,
      size: OPTION_PAGE_SIZE,
      active: true,
      sort: "name:asc",
    }),
    listBatches({
      page: 0,
      size: OPTION_PAGE_SIZE,
      active: true,
      sort: "name:asc",
    }),
    listSections({
      page: 0,
      size: OPTION_PAGE_SIZE,
      active: true,
      sort: "name:asc",
    }),
  ]);

  const programIdByCourseId = new Map(
    courses.content.map((course) => [course.id, course.programId]),
  );

  return {
    academicYears: years.content.map((year) => ({
      value: String(year.id),
      label: year.code,
    })),
    programs: programs.content.map((program) => ({
      value: String(program.id),
      label: subjectLabel(program.code, program.name),
    })),
    batches: batches.content.flatMap((batch) => {
      const programId = programIdByCourseId.get(batch.courseId);
      if (programId === undefined) {
        return [];
      }
      return [
        {
          option: {
            value: String(batch.id),
            label: `${subjectLabel(batch.courseCode, batch.name)} (${batch.academicYearCode})`,
          },
          programId,
          academicYearId: batch.academicYearId,
        },
      ];
    }),
    sections: sections.content.map((section) => ({
      option: {
        value: String(section.id),
        label: `${section.batchName} - ${section.name}`,
      },
      batchId: section.batchId,
    })),
  };
}

/** Batches that belong to the chosen program **and** academic year. */
export function batchChoicesFor(
  catalogue: AdmissionCatalogue | null,
  programId: string,
  academicYearId: string,
): SelectOption[] {
  if (catalogue === null || programId === "" || academicYearId === "") {
    return [];
  }
  const program = Number(programId);
  const year = Number(academicYearId);
  return catalogue.batches
    .filter(
      (choice) =>
        choice.programId === program && choice.academicYearId === year,
    )
    .map((choice) => choice.option);
}

/** Sections that sit inside the chosen batch. */
export function sectionChoicesFor(
  catalogue: AdmissionCatalogue | null,
  batchId: string,
): SelectOption[] {
  if (catalogue === null || batchId === "") {
    return [];
  }
  const batch = Number(batchId);
  return catalogue.sections
    .filter((choice) => choice.batchId === batch)
    .map((choice) => choice.option);
}
