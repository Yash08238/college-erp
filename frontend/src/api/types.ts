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

/** Screening state of an admission application; decisions are terminal. */
export type ApplicationStatus =
  "SUBMITTED" | "UNDER_REVIEW" | "APPROVED" | "REJECTED";

export type DocumentType =
  "MARKSHEET" | "ID_PROOF" | "PHOTO" | "MIGRATION" | "OTHER";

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

export interface AdmissionApplication {
  id: number;
  applicationNumber: string;
  fullName: string;
  email: string;
  phone: string;
  dateOfBirth: string;
  address: string | null;
  academicYearId: number;
  academicYearCode: string;
  programId: number;
  programName: string;
  batchId: number;
  batchName: string;
  sectionId: number;
  sectionName: string;
  status: ApplicationStatus;
  decisionReason: string | null;
  decidedAt: string | null;
  decidedById: number | null;
  decidedByName: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface AdmissionDocument {
  id: number;
  applicationId: number;
  documentType: DocumentType;
  fileReference: string;
  remarks: string | null;
  verified: boolean;
  verifiedById: number | null;
  verifiedByName: string | null;
  verifiedAt: string | null;
  createdAt: string;
}

/** Result of an approval. `temporaryPassword` is returned exactly once. */
export interface ApprovalResult {
  applicationId: number;
  applicationNumber: string;
  studentId: number;
  userId: number;
  enrollmentNumber: string;
  username: string;
  temporaryPassword: string;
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

export interface ApplicationInput {
  fullName: string;
  email: string;
  phone: string;
  dateOfBirth: string;
  address: string | null;
  academicYearId: number;
  programId: number;
  batchId: number;
  sectionId: number;
}

export interface DocumentInput {
  documentType: DocumentType;
  fileReference: string;
  remarks: string | null;
}

export interface DocumentVerifyInput {
  verified: boolean;
  remarks: string | null;
}

/* ------------------------------------------------- lectures and attendance */

/** Outcome of one student in one lecture; corrections never delete a row. */
export type AttendanceStatus = "PRESENT" | "ABSENT" | "LATE";

/** A scheduled lecture with the labels the backend resolves for the UI. */
export interface Lecture {
  id: number;
  subjectId: number;
  subjectCode: string;
  subjectName: string;
  sectionId: number;
  sectionName: string;
  batchName: string;
  facultyUserId: number;
  facultyName: string;
  sessionDate: string;
  startTime: string;
  endTime: string;
  room: string;
  createdAt: string;
}

export interface LectureInput {
  subjectId: number;
  sectionId: number;
  facultyUserId: number;
  sessionDate: string;
  startTime: string;
  endTime: string;
  room: string;
}

/** `status` and `recordId` are null until the lecture has been marked. */
export interface RosterEntry {
  studentId: number;
  enrollmentNumber: string;
  fullName: string;
  status: AttendanceStatus | null;
  recordId: number | null;
}

export interface LectureAttendance {
  lecture: Lecture;
  marked: boolean;
  entries: RosterEntry[];
}

export interface AttendanceMarkItem {
  studentId: number;
  status: AttendanceStatus;
}

export interface AttendanceMarkInput {
  records: AttendanceMarkItem[];
}

export interface AttendanceCorrectionInput {
  status: AttendanceStatus;
  reason: string;
}

export interface AttendanceRecord {
  id: number;
  lectureSessionId: number;
  studentId: number;
  enrollmentNumber: string;
  studentName: string;
  status: AttendanceStatus;
  markedByUserId: number;
  markedByName: string;
  markedAt: string;
}

export interface SubjectAttendance {
  subjectId: number;
  subjectCode: string;
  subjectName: string;
  total: number;
  attended: number;
  percentage: number;
  belowThreshold: boolean;
}

export interface AttendanceSummary {
  studentId: number;
  enrollmentNumber: string;
  fullName: string;
  thresholdPercent: number;
  totalSessions: number;
  attendedSessions: number;
  percentage: number;
  belowThreshold: boolean;
  subjects: SubjectAttendance[];
}

export interface SessionAttendance {
  attendanceRecordId: number;
  lectureSessionId: number;
  sessionDate: string;
  startTime: string;
  endTime: string;
  subjectCode: string;
  subjectName: string;
  room: string;
  status: AttendanceStatus;
}

/* ---------------------------------------------------------------- transfers */

/** Lifecycle of a transfer request; a decision is terminal. */
export type TransferStatus = "PENDING" | "APPROVED" | "REJECTED";

/** A transfer request with both sides resolved to labels by the backend. */
export interface TransferRequest {
  id: number;
  studentId: number;
  studentName: string;
  enrollmentNumber: string;
  fromEnrollmentId: number;
  fromProgramId: number;
  fromProgramName: string;
  fromCourseId: number;
  fromCourseName: string;
  fromBatchId: number;
  fromBatchName: string;
  fromSectionId: number;
  fromSectionName: string;
  toBatchId: number;
  toBatchName: string;
  toCourseId: number;
  toCourseCode: string;
  toCourseName: string;
  toSectionId: number;
  toSectionName: string;
  toAcademicYearCode: string;
  reason: string;
  status: TransferStatus;
  decisionReason: string | null;
  decidedAt: string | null;
  decidedById: number | null;
  decidedByName: string | null;
  resultingEnrollmentId: number | null;
  invoiceStubRef: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface TransferInput {
  toBatchId: number;
  toSectionId: number;
  reason: string;
}

export interface TransferRejectInput {
  reason: string;
}
