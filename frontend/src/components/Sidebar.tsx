import { NavLink } from "react-router-dom";
import type { Role } from "../api/types";
import { ROLE_LABELS } from "../lib/labels";

export interface NavItem {
  to: string;
  label: string;
}

const DASHBOARD_NAV: NavItem = { to: "/dashboard", label: "Dashboard" };

const ADMIN_NAV: ReadonlyArray<NavItem> = [
  DASHBOARD_NAV,
  { to: "/users", label: "Users" },
  { to: "/admissions", label: "Admissions" },
  { to: "/academic-years", label: "Academic years" },
  { to: "/departments", label: "Departments" },
  { to: "/programs", label: "Programs" },
  { to: "/courses", label: "Courses" },
  { to: "/semesters", label: "Semesters" },
  { to: "/batches", label: "Batches" },
  { to: "/sections", label: "Sections" },
  { to: "/subjects", label: "Subjects" },
  { to: "/faculty-assignments", label: "Faculty assignments" },
  { to: "/subject-prerequisites", label: "Subject prerequisites" },
  { to: "/lectures", label: "Lectures" },
  { to: "/timetables", label: "Timetables" },
  { to: "/transfers", label: "Transfers" },
];

const ADMISSION_NAV: ReadonlyArray<NavItem> = [
  DASHBOARD_NAV,
  { to: "/admissions", label: "Admissions" },
];

const TIMETABLE_NAV: ReadonlyArray<NavItem> = [
  DASHBOARD_NAV,
  { to: "/timetables", label: "Weekly timetable" },
  { to: "/lectures", label: "Lectures" },
];

const FACULTY_NAV: ReadonlyArray<NavItem> = [
  DASHBOARD_NAV,
  { to: "/my-timetable", label: "My timetable" },
  { to: "/lectures", label: "My lectures" },
];

const STUDENT_NAV: ReadonlyArray<NavItem> = [
  DASHBOARD_NAV,
  { to: "/my-timetable", label: "My timetable" },
  { to: "/attendance", label: "My attendance" },
  { to: "/my-transfers", label: "My transfers" },
];

/**
 * Menu shaping is UX only: the backend enforces every rule with @PreAuthorize
 * plus record-level checks, so a hidden link is never the security boundary.
 */
export function navItemsForRole(
  role: Role | undefined,
): ReadonlyArray<NavItem> {
  if (role === "SUPER_ADMIN") {
    return ADMIN_NAV;
  }
  if (role === "ADMISSION_OFFICER") {
    return ADMISSION_NAV;
  }
  if (role === "TIMETABLE_COORDINATOR") {
    return TIMETABLE_NAV;
  }
  if (role === "FACULTY") {
    return FACULTY_NAV;
  }
  if (role === "STUDENT") {
    return STUDENT_NAV;
  }
  return [DASHBOARD_NAV];
}

interface SidebarProps {
  role: Role | undefined;
  onNavigate: () => void;
}

export function Sidebar({ role, onNavigate }: SidebarProps) {
  const items = navItemsForRole(role);

  return (
    <div className="flex h-full flex-col">
      <div className="border-b border-slate-800 px-5 py-4">
        <p className="text-sm font-semibold uppercase tracking-widest text-indigo-300">
          College ERP
        </p>
        <p className="mt-1 text-xs text-slate-400">
          {role === undefined ? "Signed in" : ROLE_LABELS[role]}
        </p>
      </div>
      <nav
        aria-label="Main navigation"
        className="flex-1 overflow-y-auto px-3 py-4"
      >
        <ul className="space-y-1">
          {items.map((item) => (
            <li key={item.to}>
              <NavLink
                to={item.to}
                onClick={onNavigate}
                className={({ isActive }) =>
                  `block rounded-md px-3 py-2 text-sm font-medium ${
                    isActive
                      ? "bg-indigo-600 text-white"
                      : "text-slate-300 hover:bg-slate-800 hover:text-white"
                  }`
                }
              >
                {item.label}
              </NavLink>
            </li>
          ))}
        </ul>
      </nav>
      <p className="border-t border-slate-800 px-5 py-4 text-xs text-slate-500">
        Phase 5 · Weekly timetable
      </p>
    </div>
  );
}
