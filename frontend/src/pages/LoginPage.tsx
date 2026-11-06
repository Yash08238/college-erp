import { useState } from "react";
import type { FormEvent } from "react";
import { Navigate, useLocation } from "react-router-dom";
import { useAuth } from "../auth/useAuth";
import { Button } from "../components/Button";
import { ErrorBanner } from "../components/ErrorBanner";
import { FullPageLoading } from "../components/LoadingState";
import { TextField } from "../components/FormField";
import { useSubmit } from "../lib/useSubmit";
import { collectErrors, hasErrors, requireText } from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

function redirectTarget(state: unknown): string {
  if (typeof state === "object" && state !== null) {
    const from = (state as { from?: unknown }).from;
    if (
      typeof from === "string" &&
      from.startsWith("/") &&
      !from.startsWith("/login")
    ) {
      return from;
    }
  }
  return "/dashboard";
}

export function LoginPage() {
  const { status, login, bootError } = useAuth();
  const location = useLocation();
  const submit = useSubmit();

  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [errors, setErrors] = useState<FieldErrors>({});

  if (status === "loading") {
    return <FullPageLoading label="Restoring your session…" />;
  }

  if (status === "authenticated") {
    return <Navigate to={redirectTarget(location.state)} replace />;
  }

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["username", requireText(username, "Username", 64)],
      ["password", password.length === 0 ? "Password is required." : null],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }
    await submit.run(() => login(username.trim(), password));
  };

  const message = submit.error ?? bootError;

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-100 px-4 py-10">
      <div className="w-full max-w-md rounded-lg border border-slate-200 bg-white p-6 shadow-sm sm:p-8">
        <p className="text-xs font-semibold uppercase tracking-widest text-indigo-600">
          College ERP
        </p>
        <h1 className="mt-2 text-2xl font-semibold text-slate-900">Sign in</h1>
        <p className="mt-1 text-sm text-slate-500">
          Use the account provisioned for you by the super admin.
        </p>

        {message !== null ? (
          <div className="mt-5">
            <ErrorBanner message={message} />
          </div>
        ) : null}

        <form
          className="mt-6 space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <TextField
            id="username"
            label="Username"
            value={username}
            onChange={setUsername}
            autoComplete="username"
            required
            error={errors.username}
          />
          <TextField
            id="password"
            label="Password"
            type="password"
            value={password}
            onChange={setPassword}
            autoComplete="current-password"
            required
            error={errors.password}
          />
          <Button
            type="submit"
            variant="primary"
            disabled={submit.pending}
            className="w-full"
          >
            {submit.pending ? "Signing in…" : "Sign in"}
          </Button>
        </form>

        <p className="mt-6 text-xs text-slate-500">
          Sessions expire after the token lifetime; you will be returned here
          automatically.
        </p>
      </div>
    </div>
  );
}
