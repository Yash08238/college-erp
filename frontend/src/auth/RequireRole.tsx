import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import type { Role } from "../api/types";
import { useAuth } from "./useAuth";
import { FullPageLoading } from "../components/LoadingState";

interface RequireRoleProps {
  roles: ReadonlyArray<Role>;
  children: ReactNode;
}

/**
 * Route-level gate for the admin screens.
 *
 * This is a UX guard only. The backend re-checks every request with
 * @PreAuthorize and record-level rules, so bypassing this component still
 * returns 403 from the API.
 */
export function RequireRole({ roles, children }: RequireRoleProps) {
  const { user } = useAuth();

  if (user === null) {
    return <FullPageLoading label="Loading your access…" />;
  }

  if (!roles.includes(user.role)) {
    return (
      <section className="mx-auto max-w-xl rounded-lg border border-amber-200 bg-amber-50 p-6">
        <h1 className="text-lg font-semibold text-amber-900">
          Not available for your role
        </h1>
        <p className="mt-2 text-sm text-amber-800">
          This screen is limited to the roles that administer the academic
          structure. Your account is signed in, but the API will reject this
          request with 403 as well.
        </p>
        <Link
          to="/dashboard"
          className="mt-4 inline-block text-sm font-medium text-amber-900 underline hover:no-underline"
        >
          Back to dashboard
        </Link>
      </section>
    );
  }

  return <>{children}</>;
}
