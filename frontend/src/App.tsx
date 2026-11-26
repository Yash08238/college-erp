import { Navigate, Route, Routes } from "react-router-dom";
import { ProtectedRoute } from "./auth/ProtectedRoute";
import { RequireRole } from "./auth/RequireRole";
import { Layout } from "./components/Layout";
import { LoginPage } from "./pages/LoginPage";
import { DashboardPage } from "./pages/DashboardPage";
import { UsersPage } from "./pages/UsersPage";
import { AcademicYearsPage } from "./pages/AcademicYearsPage";
import { DepartmentsPage } from "./pages/DepartmentsPage";
import { ProgramsPage } from "./pages/ProgramsPage";
import { CoursesPage } from "./pages/CoursesPage";
import { SemestersPage } from "./pages/SemestersPage";
import { BatchesPage } from "./pages/BatchesPage";
import { SectionsPage } from "./pages/SectionsPage";
import { SubjectsPage } from "./pages/SubjectsPage";
import { FacultyAssignmentsPage } from "./pages/FacultyAssignmentsPage";
import { SubjectPrerequisitesPage } from "./pages/SubjectPrerequisitesPage";
import { ApplicationsPage } from "./pages/ApplicationsPage";
import { ApplicationDetailPage } from "./pages/ApplicationDetailPage";
import { LecturesPage } from "./pages/LecturesPage";
import { LectureAttendancePage } from "./pages/LectureAttendancePage";
import { MyAttendancePage } from "./pages/MyAttendancePage";
import { MyTimetablePage } from "./pages/MyTimetablePage";
import { TimetablePage } from "./pages/TimetablePage";
import { MyTransfersPage } from "./pages/MyTransfersPage";
import { TransfersPage } from "./pages/TransfersPage";
import { NotFoundPage } from "./pages/NotFoundPage";

const ADMIN_ONLY = ["SUPER_ADMIN"] as const;
const ADMISSION_ROLES = ["SUPER_ADMIN", "ADMISSION_OFFICER"] as const;
const TEACHING_ROLES = [
  "SUPER_ADMIN",
  "TIMETABLE_COORDINATOR",
  "FACULTY",
] as const;
const TIMETABLE_ADMIN_ROLES = ["SUPER_ADMIN", "TIMETABLE_COORDINATOR"] as const;
const PERSONAL_TIMETABLE_ROLES = ["FACULTY", "STUDENT"] as const;
const STUDENT_ROLES = ["STUDENT"] as const;

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />

      <Route element={<ProtectedRoute />}>
        <Route element={<Layout />}>
          <Route index element={<Navigate to="/dashboard" replace />} />
          <Route path="dashboard" element={<DashboardPage />} />
          <Route
            path="users"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <UsersPage />
              </RequireRole>
            }
          />
          <Route
            path="academic-years"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <AcademicYearsPage />
              </RequireRole>
            }
          />
          <Route
            path="departments"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <DepartmentsPage />
              </RequireRole>
            }
          />
          <Route
            path="programs"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <ProgramsPage />
              </RequireRole>
            }
          />
          <Route
            path="courses"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <CoursesPage />
              </RequireRole>
            }
          />
          <Route
            path="semesters"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <SemestersPage />
              </RequireRole>
            }
          />
          <Route
            path="batches"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <BatchesPage />
              </RequireRole>
            }
          />
          <Route
            path="sections"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <SectionsPage />
              </RequireRole>
            }
          />
          <Route
            path="subjects"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <SubjectsPage />
              </RequireRole>
            }
          />
          <Route
            path="faculty-assignments"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <FacultyAssignmentsPage />
              </RequireRole>
            }
          />
          <Route
            path="subject-prerequisites"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <SubjectPrerequisitesPage />
              </RequireRole>
            }
          />
          <Route
            path="admissions"
            element={
              <RequireRole roles={ADMISSION_ROLES}>
                <ApplicationsPage />
              </RequireRole>
            }
          />
          <Route
            path="admissions/:id"
            element={
              <RequireRole roles={ADMISSION_ROLES}>
                <ApplicationDetailPage />
              </RequireRole>
            }
          />
          <Route
            path="lectures"
            element={
              <RequireRole roles={TEACHING_ROLES}>
                <LecturesPage />
              </RequireRole>
            }
          />
          <Route
            path="lectures/:id/attendance"
            element={
              <RequireRole roles={TEACHING_ROLES}>
                <LectureAttendancePage />
              </RequireRole>
            }
          />
          <Route
            path="timetables"
            element={
              <RequireRole roles={TIMETABLE_ADMIN_ROLES}>
                <TimetablePage />
              </RequireRole>
            }
          />
          <Route
            path="my-timetable"
            element={
              <RequireRole roles={PERSONAL_TIMETABLE_ROLES}>
                <MyTimetablePage />
              </RequireRole>
            }
          />
          <Route
            path="attendance"
            element={
              <RequireRole roles={STUDENT_ROLES}>
                <MyAttendancePage />
              </RequireRole>
            }
          />
          <Route
            path="transfers"
            element={
              <RequireRole roles={ADMIN_ONLY}>
                <TransfersPage />
              </RequireRole>
            }
          />
          <Route
            path="my-transfers"
            element={
              <RequireRole roles={STUDENT_ROLES}>
                <MyTransfersPage />
              </RequireRole>
            }
          />
          <Route path="*" element={<NotFoundPage />} />
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
