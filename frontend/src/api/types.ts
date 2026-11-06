/** API contract types. Mirrors the backend DTOs in `com.college.erp.*.dto`. */

export type Role =
  | "SUPER_ADMIN"
  | "ADMISSION_OFFICER"
  | "TIMETABLE_COORDINATOR"
  | "FACULTY"
  | "ACCOUNTS_STAFF"
  | "STUDENT";

export type AccountStatus = "ACTIVE" | "INACTIVE";

export type DegreeLevel = "UG" | "PG" | "DIPLOMA" | "CERTIFICATE";

/** `error` branch of the response envelope. */
export interface ApiErrorPayload {
  code: string;
  message: string;
  details: Record<string, string>;
}

export interface ApiEnvelope<T> {
  success: boolean;
  data: T | null;
  error: ApiErrorPayload | null;
  timestamp: string;
}

export interface PagePayload<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface User {
  id: number;
  username: string;
  email: string;
  fullName: string;
  role: Role;
  status: AccountStatus;
  createdAt: string;
  updatedAt: string;
}

export interface LoginResult {
  accessToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: User;
}

export interface AcademicYear {
  id: number;
  code: string;
  startDate: string;
  endDate: string;
  current: boolean;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Department {
  id: number;
  code: string;
  name: string;
  description: string | null;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Program {
  id: number;
  departmentId: number;
  departmentCode: string;
  departmentName: string;
  code: string;
  name: string;
  degreeLevel: DegreeLevel;
  durationYears: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Course {
  id: number;
  programId: number;
  programCode: string;
  programName: string;
  code: string;
  name: string;
  semesterCount: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Semester {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  number: number;
  name: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Batch {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  academicYearId: number;
  academicYearCode: string;
  name: string;
  seatLimit: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Section {
  id: number;
  batchId: number;
  batchName: string;
  name: string;
  seatLimit: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface Subject {
  id: number;
  courseId: number;
  courseCode: string;
  courseName: string;
  code: string;
  name: string;
  credits: number;
  semesterNumber: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface FacultyAssignment {
  id: number;
  facultyUserId: number;
  facultyName: string;
  subjectId: number;
  subjectCode: string;
  subjectName: string;
  academicYearId: number;
  academicYearCode: string;
  sectionId: number;
  sectionName: string;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface SubjectPrerequisite {
  id: number;
  subjectId: number;
  subjectCode: string;
  subjectName: string;
  prerequisiteSubjectId: number;
  prerequisiteSubjectCode: string;
  prerequisiteSubjectName: string;
  createdAt: string;
  updatedAt: string;
}

/* ---------------------------------------------------------------- requests */

export interface LoginRequest {
  username: string;
  password: string;
}

export interface UserCreateInput {
  username: string;
  email: string;
  password: string;
  fullName: string;
  role: Role;
}

export interface UserUpdateInput {
  email: string;
  fullName: string;
  role: Role;
}

export interface AcademicYearInput {
  code: string;
  startDate: string;
  endDate: string;
  active: boolean;
}

export interface DepartmentInput {
  code: string;
  name: string;
  description: string | null;
  active: boolean;
}

export interface ProgramInput {
  departmentId: number;
  code: string;
  name: string;
  degreeLevel: DegreeLevel;
  durationYears: number;
  active: boolean;
}

export interface CourseInput {
  programId: number;
  code: string;
  name: string;
  semesterCount: number;
  active: boolean;
}

export interface SemesterInput {
  courseId: number;
  number: number;
  name: string;
  active: boolean;
}

export interface BatchInput {
  courseId: number;
  academicYearId: number;
  name: string;
  seatLimit: number;
  active: boolean;
}

export interface SectionInput {
  batchId: number;
  name: string;
  seatLimit: number;
  active: boolean;
}

export interface SubjectInput {
  courseId: number;
  code: string;
  name: string;
  credits: number;
  semesterNumber: number;
  active: boolean;
}

export interface FacultyAssignmentInput {
  facultyUserId: number;
  subjectId: number;
  academicYearId: number;
  sectionId: number;
  active: boolean;
}

export interface SubjectPrerequisiteInput {
  subjectId: number;
  prerequisiteSubjectId: number;
}
