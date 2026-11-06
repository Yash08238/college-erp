import { useNavigate } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import { ROLE_LABELS } from "../lib/labels";
import { Button } from "./Button";

interface TopbarProps {
  navOpen: boolean;
  onOpenNav: () => void;
}

export function Topbar({ navOpen, onOpenNav }: TopbarProps) {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  return (
    <header className="sticky top-0 z-30 flex items-center justify-between gap-3 border-b border-slate-200 bg-white px-4 py-3 sm:px-6">
      <div className="flex items-center gap-3">
        <button
          type="button"
          onClick={onOpenNav}
          aria-label="Open navigation"
          aria-expanded={navOpen}
          className="rounded-md border border-slate-300 p-2 text-slate-600 hover:bg-slate-50 lg:hidden"
        >
          <span aria-hidden="true">☰</span>
        </button>
        <span className="text-sm font-semibold text-slate-900 lg:hidden">
          College ERP
        </span>
      </div>

      <div className="flex items-center gap-3">
        <div className="text-right">
          <p className="text-sm font-medium text-slate-900">
            {user?.fullName ?? "Signed in"}
          </p>
          <p className="text-xs text-slate-500">
            {user === null ? "" : ROLE_LABELS[user.role]}
          </p>
        </div>
        <Button
          variant="secondary"
          onClick={() => {
            logout();
            navigate("/login", { replace: true });
          }}
        >
          Sign out
        </Button>
      </div>
    </header>
  );
}
