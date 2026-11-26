/**
 * One function group per backend resource. Paths and payloads mirror
 * `/api/v1` exactly; no field is invented client-side.
 */

import { api, request } from "./client";
import { buildQuery } from "../lib/query";
import type {
  AcademicYear,
  AcademicYearInput,
  AdmissionApplication,
  AdmissionDocument,
  ApplicationInput,
  ApplicationStatus,
  ApprovalResult,
  AttendanceCorrectionInput,
  AttendanceMarkInput,
  AttendanceRecord,
  AttendanceSummary,
  Batch,
  BatchInput,
  Course,
  CourseInput,
  Department,
  DepartmentInput,
  DocumentInput,
  DocumentVerifyInput,
  FacultyAssignment,
  FacultyAssignmentInput,
  Lecture,
  LectureAttendance,
  LectureCancelInput,
  LectureChange,
  LectureInput,
  LectureRescheduleInput,
  LoginRequest,
  LoginResult,
  MyTimetable,
  PagePayload,
  Program,
  ProgramInput,
  PublishResult,
  Section,
  SectionInput,
  Semester,
  SemesterInput,
  SessionAttendance,
  Subject,
  SubjectInput,
  SubjectPrerequisite,
  SubjectPrerequisiteInput,
  Timetable,
  TimetableDetail,
  TimetableInput,
  TimetableSlot,
  TimetableSlotInput,
  TimetableStatus,
  TransferInput,
  TransferRejectInput,
  TransferRequest,
  TransferStatus,
  User,
  UserCreateInput,
  UserUpdateInput,
} from "./types";

export interface ListParams {
  page: number;
  size: number;
  sort?: string | undefined;
  search?: string | undefined;
  active?: boolean | undefined;
}

/* ------------------------------------------------------------------- auth */

export function login(input: LoginRequest): Promise<LoginResult> {
  return request<LoginResult>("/auth/login", {
    method: "POST",
    body: input,
    authenticated: false,
    // A rejected login is a credential error, not an expired session.
    broadcastUnauthorized: false,
  });
}

export function fetchCurrentUser(): Promise<User> {
  return api.get<User>("/auth/me");
}

/* ------------------------------------------------------------------ users */

export interface UserListParams extends ListParams {
  role?: string | undefined;
  status?: string | undefined;
}

export function listUsers(params: UserListParams): Promise<PagePayload<User>> {
  return api.get<PagePayload<User>>(
    `/users${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      role: params.role,
      status: params.status,
    })}`,
  );
}

export function createUser(input: UserCreateInput): Promise<User> {
  return api.post<User>("/users", input);
}

export function updateUser(id: number, input: UserUpdateInput): Promise<User> {
  return api.put<User>(`/users/${id}`, input);
}

/**
 * The user endpoint reads the flag from the JSON body, while every academic
 * resource reads it from the query string. Both are sent so this call keeps
 * working if either side of that contract is normalised.
 */
export function setUserStatus(id: number, active: boolean): Promise<User> {
  return api.patch<User>(`/users/${id}/status?active=${String(active)}`, {
    active,
  });
}

export function resetUserPassword(
  id: number,
  newPassword: string,
): Promise<void> {
  return api.patch<void>(`/users/${id}/password`, { newPassword });
}

export function deleteUser(id: number): Promise<void> {
  return api.delete<void>(`/users/${id}`);
}

/* --------------------------------------------------------- academic years */

export function listAcademicYears(
  params: ListParams,
): Promise<PagePayload<AcademicYear>> {
  return api.get<PagePayload<AcademicYear>>(
    `/academic-years${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
    })}`,
  );
}

export function createAcademicYear(
  input: AcademicYearInput,
): Promise<AcademicYear> {
  return api.post<AcademicYear>("/academic-years", input);
}

export function updateAcademicYear(
  id: number,
  input: AcademicYearInput,
): Promise<AcademicYear> {
  return api.put<AcademicYear>(`/academic-years/${id}`, input);
}

export function setAcademicYearStatus(
  id: number,
  active: boolean,
): Promise<AcademicYear> {
  return api.patch<AcademicYear>(
    `/academic-years/${id}/status?active=${String(active)}`,
  );
}

export function setCurrentAcademicYear(
  id: number,
  current: boolean,
): Promise<void> {
  return api.patch<void>(
    `/academic-years/${id}/current?current=${String(current)}`,
  );
}

export function deleteAcademicYear(id: number): Promise<void> {
  return api.delete<void>(`/academic-years/${id}`);
}

/* ------------------------------------------------------------ departments */

export function listDepartments(
  params: ListParams,
): Promise<PagePayload<Department>> {
  return api.get<PagePayload<Department>>(
    `/departments${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
    })}`,
  );
}

export function createDepartment(input: DepartmentInput): Promise<Department> {
  return api.post<Department>("/departments", input);
}

export function updateDepartment(
  id: number,
  input: DepartmentInput,
): Promise<Department> {
  return api.put<Department>(`/departments/${id}`, input);
}

export function setDepartmentStatus(
  id: number,
  active: boolean,
): Promise<Department> {
  return api.patch<Department>(
    `/departments/${id}/status?active=${String(active)}`,
  );
}

export function deleteDepartment(id: number): Promise<void> {
  return api.delete<void>(`/departments/${id}`);
}

/* ---------------------------------------------------------------- programs */

export interface ProgramListParams extends ListParams {
  departmentId?: number | undefined;
}

export function listPrograms(
  params: ProgramListParams,
): Promise<PagePayload<Program>> {
  return api.get<PagePayload<Program>>(
    `/programs${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      departmentId: params.departmentId,
    })}`,
  );
}

export function createProgram(input: ProgramInput): Promise<Program> {
  return api.post<Program>("/programs", input);
}

export function updateProgram(
  id: number,
  input: ProgramInput,
): Promise<Program> {
  return api.put<Program>(`/programs/${id}`, input);
}

export function setProgramStatus(
  id: number,
  active: boolean,
): Promise<Program> {
  return api.patch<Program>(`/programs/${id}/status?active=${String(active)}`);
}

export function deleteProgram(id: number): Promise<void> {
  return api.delete<void>(`/programs/${id}`);
}

/* ----------------------------------------------------------------- courses */

export interface CourseListParams extends ListParams {
  programId?: number | undefined;
}

export function listCourses(
  params: CourseListParams,
): Promise<PagePayload<Course>> {
  return api.get<PagePayload<Course>>(
    `/courses${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      programId: params.programId,
    })}`,
  );
}

export function createCourse(input: CourseInput): Promise<Course> {
  return api.post<Course>("/courses", input);
}

export function updateCourse(id: number, input: CourseInput): Promise<Course> {
  return api.put<Course>(`/courses/${id}`, input);
}

export function setCourseStatus(id: number, active: boolean): Promise<Course> {
  return api.patch<Course>(`/courses/${id}/status?active=${String(active)}`);
}

export function deleteCourse(id: number): Promise<void> {
  return api.delete<void>(`/courses/${id}`);
}

/* --------------------------------------------------------------- semesters */

export interface SemesterListParams extends ListParams {
  courseId?: number | undefined;
}

export function listSemesters(
  params: SemesterListParams,
): Promise<PagePayload<Semester>> {
  return api.get<PagePayload<Semester>>(
    `/semesters${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      courseId: params.courseId,
    })}`,
  );
}

export function createSemester(input: SemesterInput): Promise<Semester> {
  return api.post<Semester>("/semesters", input);
}

export function updateSemester(
  id: number,
  input: SemesterInput,
): Promise<Semester> {
  return api.put<Semester>(`/semesters/${id}`, input);
}

export function setSemesterStatus(
  id: number,
  active: boolean,
): Promise<Semester> {
  return api.patch<Semester>(
    `/semesters/${id}/status?active=${String(active)}`,
  );
}

export function deleteSemester(id: number): Promise<void> {
  return api.delete<void>(`/semesters/${id}`);
}

/* ----------------------------------------------------------------- batches */

export interface BatchListParams extends ListParams {
  courseId?: number | undefined;
  academicYearId?: number | undefined;
}

export function listBatches(
  params: BatchListParams,
): Promise<PagePayload<Batch>> {
  return api.get<PagePayload<Batch>>(
    `/batches${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      courseId: params.courseId,
      academicYearId: params.academicYearId,
    })}`,
  );
}

export function createBatch(input: BatchInput): Promise<Batch> {
  return api.post<Batch>("/batches", input);
}

export function updateBatch(id: number, input: BatchInput): Promise<Batch> {
  return api.put<Batch>(`/batches/${id}`, input);
}

export function setBatchStatus(id: number, active: boolean): Promise<Batch> {
  return api.patch<Batch>(`/batches/${id}/status?active=${String(active)}`);
}

export function deleteBatch(id: number): Promise<void> {
  return api.delete<void>(`/batches/${id}`);
}

/* ---------------------------------------------------------------- sections */

export interface SectionListParams extends ListParams {
  batchId?: number | undefined;
}

export function listSections(
  params: SectionListParams,
): Promise<PagePayload<Section>> {
  return api.get<PagePayload<Section>>(
    `/sections${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      batchId: params.batchId,
    })}`,
  );
}

export function createSection(input: SectionInput): Promise<Section> {
  return api.post<Section>("/sections", input);
}

export function updateSection(
  id: number,
  input: SectionInput,
): Promise<Section> {
  return api.put<Section>(`/sections/${id}`, input);
}

export function setSectionStatus(
  id: number,
  active: boolean,
): Promise<Section> {
  return api.patch<Section>(`/sections/${id}/status?active=${String(active)}`);
}

export function deleteSection(id: number): Promise<void> {
  return api.delete<void>(`/sections/${id}`);
}

/* ---------------------------------------------------------------- subjects */

export interface SubjectListParams extends ListParams {
  courseId?: number | undefined;
  semesterNumber?: number | undefined;
}

export function listSubjects(
  params: SubjectListParams,
): Promise<PagePayload<Subject>> {
  return api.get<PagePayload<Subject>>(
    `/subjects${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      courseId: params.courseId,
      semesterNumber: params.semesterNumber,
    })}`,
  );
}

export function createSubject(input: SubjectInput): Promise<Subject> {
  return api.post<Subject>("/subjects", input);
}

export function updateSubject(
  id: number,
  input: SubjectInput,
): Promise<Subject> {
  return api.put<Subject>(`/subjects/${id}`, input);
}

export function setSubjectStatus(
  id: number,
  active: boolean,
): Promise<Subject> {
  return api.patch<Subject>(`/subjects/${id}/status?active=${String(active)}`);
}

export function deleteSubject(id: number): Promise<void> {
  return api.delete<void>(`/subjects/${id}`);
}

/* ---------------------------------------------------- faculty assignments */

export interface FacultyAssignmentListParams extends ListParams {
  facultyUserId?: number | undefined;
  subjectId?: number | undefined;
  academicYearId?: number | undefined;
  sectionId?: number | undefined;
}

export function listFacultyAssignments(
  params: FacultyAssignmentListParams,
): Promise<PagePayload<FacultyAssignment>> {
  return api.get<PagePayload<FacultyAssignment>>(
    `/faculty-assignments${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      active: params.active,
      facultyUserId: params.facultyUserId,
      subjectId: params.subjectId,
      academicYearId: params.academicYearId,
      sectionId: params.sectionId,
    })}`,
  );
}

export function createFacultyAssignment(
  input: FacultyAssignmentInput,
): Promise<FacultyAssignment> {
  return api.post<FacultyAssignment>("/faculty-assignments", input);
}

export function updateFacultyAssignment(
  id: number,
  input: FacultyAssignmentInput,
): Promise<FacultyAssignment> {
  return api.put<FacultyAssignment>(`/faculty-assignments/${id}`, input);
}

export function setFacultyAssignmentStatus(
  id: number,
  active: boolean,
): Promise<FacultyAssignment> {
  return api.patch<FacultyAssignment>(
    `/faculty-assignments/${id}/status?active=${String(active)}`,
  );
}

export function deleteFacultyAssignment(id: number): Promise<void> {
  return api.delete<void>(`/faculty-assignments/${id}`);
}

/* -------------------------------------------------- subject prerequisites */

export interface SubjectPrerequisiteListParams {
  page: number;
  size: number;
  subjectId?: number | undefined;
  prerequisiteSubjectId?: number | undefined;
}

export function listSubjectPrerequisites(
  params: SubjectPrerequisiteListParams,
): Promise<PagePayload<SubjectPrerequisite>> {
  return api.get<PagePayload<SubjectPrerequisite>>(
    `/subject-prerequisites${buildQuery({
      page: params.page,
      size: params.size,
      subjectId: params.subjectId,
      prerequisiteSubjectId: params.prerequisiteSubjectId,
    })}`,
  );
}

export function createSubjectPrerequisite(
  input: SubjectPrerequisiteInput,
): Promise<SubjectPrerequisite> {
  return api.post<SubjectPrerequisite>("/subject-prerequisites", input);
}

export function deleteSubjectPrerequisite(id: number): Promise<void> {
  return api.delete<void>(`/subject-prerequisites/${id}`);
}

/* -------------------------------------------------------------- admissions */

export interface AdmissionListParams {
  page: number;
  size: number;
  sort?: string | undefined;
  search?: string | undefined;
  status?: ApplicationStatus | undefined;
  programId?: number | undefined;
  academicYearId?: number | undefined;
}

export function listAdmissions(
  params: AdmissionListParams,
): Promise<PagePayload<AdmissionApplication>> {
  return api.get<PagePayload<AdmissionApplication>>(
    `/admissions${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      status: params.status,
      programId: params.programId,
      academicYearId: params.academicYearId,
    })}`,
  );
}

export function getAdmission(id: number): Promise<AdmissionApplication> {
  return api.get<AdmissionApplication>(`/admissions/${id}`);
}

export function createAdmission(
  input: ApplicationInput,
): Promise<AdmissionApplication> {
  return api.post<AdmissionApplication>("/admissions", input);
}

export function updateAdmission(
  id: number,
  input: ApplicationInput,
): Promise<AdmissionApplication> {
  return api.put<AdmissionApplication>(`/admissions/${id}`, input);
}

export function markAdmissionUnderReview(
  id: number,
): Promise<AdmissionApplication> {
  return api.patch<AdmissionApplication>(`/admissions/${id}/status`);
}

export function approveAdmission(id: number): Promise<ApprovalResult> {
  return request<ApprovalResult>(`/admissions/${id}/approve`, {
    method: "POST",
  });
}

export function rejectAdmission(id: number, reason: string): Promise<void> {
  return api.post<void>(`/admissions/${id}/reject`, { reason });
}

export function listAdmissionDocuments(
  applicationId: number,
): Promise<AdmissionDocument[]> {
  return api.get<AdmissionDocument[]>(`/admissions/${applicationId}/documents`);
}

export function addAdmissionDocument(
  applicationId: number,
  input: DocumentInput,
): Promise<AdmissionDocument> {
  return api.post<AdmissionDocument>(
    `/admissions/${applicationId}/documents`,
    input,
  );
}

export function verifyAdmissionDocument(
  applicationId: number,
  documentId: number,
  input: DocumentVerifyInput,
): Promise<AdmissionDocument> {
  return api.patch<AdmissionDocument>(
    `/admissions/${applicationId}/documents/${documentId}`,
    input,
  );
}

/* ------------------------------------------------- lectures and attendance */

export interface LectureListParams extends ListParams {
  from?: string | undefined;
  to?: string | undefined;
  sectionId?: number | undefined;
  subjectId?: number | undefined;
  facultyUserId?: number | undefined;
}

export function listLectures(
  params: LectureListParams,
): Promise<PagePayload<Lecture>> {
  return api.get<PagePayload<Lecture>>(
    `/lectures${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      from: params.from,
      to: params.to,
      sectionId: params.sectionId,
      subjectId: params.subjectId,
      facultyUserId: params.facultyUserId,
    })}`,
  );
}

export function createLecture(input: LectureInput): Promise<Lecture> {
  return api.post<Lecture>("/lectures", input);
}

/** The roster is readable by staff and the assigned faculty; marking is not. */
export function getLectureAttendance(id: number): Promise<LectureAttendance> {
  return api.get<LectureAttendance>(`/lectures/${id}/attendance`);
}

export function markLectureAttendance(
  id: number,
  input: AttendanceMarkInput,
): Promise<LectureAttendance> {
  return api.put<LectureAttendance>(`/lectures/${id}/attendance`, input);
}

export function correctAttendance(
  recordId: number,
  input: AttendanceCorrectionInput,
): Promise<AttendanceRecord> {
  return api.patch<AttendanceRecord>(`/attendance/${recordId}`, input);
}

export function fetchMyAttendance(): Promise<AttendanceSummary> {
  return api.get<AttendanceSummary>("/attendance/me");
}

export function listMyAttendanceSessions(
  page: number,
  size: number,
): Promise<PagePayload<SessionAttendance>> {
  return api.get<PagePayload<SessionAttendance>>(
    `/attendance/me/sessions${buildQuery({ page, size })}`,
  );
}

/* ---------------------------------------------------------------- transfers */

export interface TransferListParams {
  page: number;
  size: number;
  sort?: string | undefined;
  search?: string | undefined;
  status?: TransferStatus | undefined;
}

/** A student's own requests; the backend scopes this to the signed-in account. */
export function listMyTransfers(
  page: number,
  size: number,
): Promise<PagePayload<TransferRequest>> {
  return api.get<PagePayload<TransferRequest>>(
    `/transfers/me${buildQuery({ page, size })}`,
  );
}

export function listTransfers(
  params: TransferListParams,
): Promise<PagePayload<TransferRequest>> {
  return api.get<PagePayload<TransferRequest>>(
    `/transfers${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      status: params.status,
    })}`,
  );
}

export function submitTransfer(input: TransferInput): Promise<TransferRequest> {
  return api.post<TransferRequest>("/transfers", input);
}

export function approveTransfer(id: number): Promise<TransferRequest> {
  return request<TransferRequest>(`/transfers/${id}/approve`, {
    method: "POST",
  });
}

export function rejectTransfer(
  id: number,
  input: TransferRejectInput,
): Promise<TransferRequest> {
  return api.post<TransferRequest>(`/transfers/${id}/reject`, input);
}

/* ---------------------------------------------------------------- timetable */

export interface TimetableListParams extends ListParams {
  status?: TimetableStatus | undefined;
  sectionId?: number | undefined;
}

export function listTimetables(
  params: TimetableListParams,
): Promise<PagePayload<Timetable>> {
  return api.get<PagePayload<Timetable>>(
    `/timetables${buildQuery({
      page: params.page,
      size: params.size,
      sort: params.sort,
      search: params.search,
      status: params.status,
      sectionId: params.sectionId,
    })}`,
  );
}

export function getTimetable(id: number): Promise<TimetableDetail> {
  return api.get<TimetableDetail>(`/timetables/${id}`);
}

/** The signed-in student's section week, or the signed-in faculty member's own classes. */
export function fetchMyTimetable(): Promise<MyTimetable> {
  return api.get<MyTimetable>("/timetables/mine");
}

export function createTimetable(input: TimetableInput): Promise<Timetable> {
  return api.post<Timetable>("/timetables", input);
}

export function addTimetableSlot(
  timetableId: number,
  input: TimetableSlotInput,
): Promise<TimetableSlot> {
  return api.post<TimetableSlot>(`/timetables/${timetableId}/slots`, input);
}

export function updateTimetableSlot(
  timetableId: number,
  slotId: number,
  input: TimetableSlotInput,
): Promise<TimetableSlot> {
  return api.put<TimetableSlot>(
    `/timetables/${timetableId}/slots/${slotId}`,
    input,
  );
}

export function removeTimetableSlot(
  timetableId: number,
  slotId: number,
): Promise<void> {
  return api.delete<void>(`/timetables/${timetableId}/slots/${slotId}`);
}

/** Publishes the week and materialises its lectures; refused once already published. */
export function publishTimetable(id: number): Promise<PublishResult> {
  return request<PublishResult>(`/timetables/${id}/publish`, {
    method: "POST",
  });
}

/** Cancels one lecture. A reason is mandatory and lands in the change history. */
export function cancelLecture(
  id: number,
  input: LectureCancelInput,
): Promise<Lecture> {
  return api.post<Lecture>(`/lectures/${id}/cancel`, input);
}

/** Moves one lecture; the backend re-checks teacher, room and section conflicts. */
export function rescheduleLecture(
  id: number,
  input: LectureRescheduleInput,
): Promise<Lecture> {
  return api.post<Lecture>(`/lectures/${id}/reschedule`, input);
}

export function listLectureChanges(id: number): Promise<LectureChange[]> {
  return api.get<LectureChange[]>(`/lectures/${id}/changes`);
}
