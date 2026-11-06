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
