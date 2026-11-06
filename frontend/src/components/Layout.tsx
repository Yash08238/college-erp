import { useState } from "react";
import { Outlet } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import { Sidebar } from "./Sidebar";
import { Topbar } from "./Topbar";

export function Layout() {
  const { user } = useAuth();
  const [navOpen, setNavOpen] = useState(false);
  const closeNav = () => setNavOpen(false);

  return (
    <div className="min-h-screen bg-slate-100 lg:flex">
      <aside className="hidden lg:sticky lg:top-0 lg:block lg:h-screen lg:w-64 lg:flex-none lg:bg-slate-900">
        <Sidebar role={user?.role} onNavigate={closeNav} />
      </aside>

      <div className="flex min-w-0 flex-1 flex-col">
        <Topbar navOpen={navOpen} onOpenNav={() => setNavOpen(true)} />
        <main className="flex-1 px-4 py-6 sm:px-6">
          <Outlet />
        </main>
      </div>

      {navOpen ? (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div className="w-64 bg-slate-900">
            <Sidebar role={user?.role} onNavigate={closeNav} />
          </div>
          <button
            type="button"
            aria-label="Close navigation"
            onClick={closeNav}
            className="h-full flex-1 bg-slate-900/60"
          />
        </div>
      ) : null}
    </div>
  );
}
