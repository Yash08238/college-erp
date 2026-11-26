import { Link } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import { PageHeader } from "../components/PageHeader";
import { ROLE_LABELS } from "../lib/labels";

interface Shortcut {
  to: string;
  label: string;
  description: string;
}

const ADMIN_SHORTCUTS: ReadonlyArray<Shortcut> = [
  {
    to: "/admissions",
    label: "Admissions",
    description: "Applications, document checks and decisions.",
  },
  {
    to: "/users",
    label: "Users",
    description: "Accounts, roles and password resets.",
  },
  {
    to: "/academic-years",
    label: "Academic years",
    description: "Session windows and the current year.",
  },
  {
    to: "/departments",
    label: "Departments",
    description: "Owning units for programs.",
  },
  {
    to: "/programs",
    label: "Programs",
    description: "Degree programs inside a department.",
  },
  {
    to: "/courses",
    label: "Courses",
    description: "Courses offered by a program.",
  },
  {
    to: "/semesters",
    label: "Semesters",
    description: "Semester structure per course.",
  },
  {
    to: "/batches",
    label: "Batches",
    description: "Intake groups with seat limits.",
  },
  {
    to: "/sections",
    label: "Sections",
    description: "Class sections inside a batch.",
  },
  {
    to: "/subjects",
    label: "Subjects",
    description: "Subjects with credits per semester.",
  },
  {
    to: "/faculty-assignments",
    label: "Faculty assignments",
    description: "Who teaches what, where.",
  },
  {
    to: "/subject-prerequisites",
    label: "Subject prerequisites",
    description: "Subject dependency links.",
  },
  {
    to: "/timetables",
    label: "Timetables",
    description: "Weekly patterns per section; publish to create lectures.",
  },
  {
    to: "/lectures",
    label: "Lectures",
    description: "Sessions, attendance sheets, cancellations and moves.",
  },
  {
    to: "/transfers",
    label: "Transfers",
    description: "Decide course transfer requests.",
  },
];

const ADMISSION_SHORTCUTS: ReadonlyArray<Shortcut> = [
  {
    to: "/admissions",
    label: "Admissions",
    description: "Applications, document checks and decisions.",
  },
];

const TIMETABLE_SHORTCUTS: ReadonlyArray<Shortcut> = [
  {
    to: "/timetables",
    label: "Weekly timetable",
    description: "Build a section's week, resolve clashes and publish it.",
  },
  {
    to: "/lectures",
    label: "Lectures",
    description: "Cancel or move a published session, and open attendance.",
  },
];

const FACULTY_SHORTCUTS: ReadonlyArray<Shortcut> = [
  {
    to: "/my-timetable",
    label: "My timetable",
    description: "Your published weekly classes across every section.",
  },
  {
    to: "/lectures",
    label: "My lectures",
    description: "Open a session and mark the full roster once.",
  },
];

const STUDENT_SHORTCUTS: ReadonlyArray<Shortcut> = [
  {
    to: "/my-timetable",
    label: "My timetable",
    description:
      "Your section's published week, once the coordinator publishes it.",
  },
  {
    to: "/attendance",
    label: "My attendance",
    description: "Overall and subject-wise attendance, with every session.",
  },
  {
    to: "/my-transfers",
    label: "My transfers",
    description: "Request a transfer and follow its decision.",
  },
];

export function DashboardPage() {
  const { user } = useAuth();
  const isAdmin = user?.role === "SUPER_ADMIN";
  const isAdmissionOfficer = user?.role === "ADMISSION_OFFICER";
  const isTimetableCoordinator = user?.role === "TIMETABLE_COORDINATOR";
  const isFaculty = user?.role === "FACULTY";
  const isStudent = user?.role === "STUDENT";
  const shortcuts = isAdmin
    ? ADMIN_SHORTCUTS
    : isAdmissionOfficer
      ? ADMISSION_SHORTCUTS
      : isTimetableCoordinator
        ? TIMETABLE_SHORTCUTS
        : isFaculty
          ? FACULTY_SHORTCUTS
          : isStudent
            ? STUDENT_SHORTCUTS
            : null;

  const description = isAdmin
    ? "Admissions, the academic structure, attendance, weekly timetables and course transfers are live. Every change below is audit-relevant."
    : isAdmissionOfficer
      ? "Register applicants, check their documents, then approve or reject. Every decision is audited."
      : isTimetableCoordinator
        ? "Build each section's weekly pattern, publish it into lectures, then handle cancellations and moves. Clashes in teacher, room or section are refused."
        : isFaculty
          ? "Your published weekly classes and the sessions you own. Mark the roster once, then correct with a reason."
          : isStudent
            ? "Your section's timetable appears once the coordinator publishes it. Attendance is calculated from the sessions that have been marked; present and late both count."
            : "Your account is signed in. The workspace for your role is scheduled for a later phase.";

  return (
    <div>
      <PageHeader
        title={`Welcome${user === null ? "" : `, ${user.fullName}`}`}
        description={description}
      />

      {shortcuts !== null ? (
        <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
          {shortcuts.map((shortcut) => (
            <Link
              key={shortcut.to}
              to={shortcut.to}
              className="rounded-lg border border-slate-200 bg-white p-4 shadow-sm transition hover:border-indigo-300 hover:shadow"
            >
              <p className="text-sm font-semibold text-slate-900">
                {shortcut.label}
              </p>
              <p className="mt-1 text-sm text-slate-500">
                {shortcut.description}
              </p>
            </Link>
          ))}
        </div>
      ) : (
        <section className="rounded-lg border border-slate-200 bg-white p-6 shadow-sm">
          <h2 className="text-base font-semibold text-slate-900">
            {user === null
              ? "No role information available"
              : ROLE_LABELS[user.role]}{" "}
            workspace
          </h2>
          <p className="mt-2 max-w-2xl text-sm text-slate-600">
            Admissions, the academic structure and attendance are available to
            the roles that own them. Transfer, timetable planning, exams, fees
            and dashboards are delivered in later phases, so there is nothing
            for this role to action yet.
          </p>
          <p className="mt-3 text-xs text-slate-500">
            Role-based menus are a usability aid only; the API enforces access
            on every request.
          </p>
        </section>
      )}
    </div>
  );
}
