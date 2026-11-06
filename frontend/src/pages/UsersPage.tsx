import { useState } from "react";
import type { FormEvent } from "react";
import type { ApiRequestError } from "../api/client";
import { toApiRequestError } from "../api/client";
import type { Role, User } from "../api/types";
import {
  createUser,
  deleteUser,
  listUsers,
  resetUserPassword,
  setUserStatus,
  updateUser,
} from "../api/resources";
import { Button } from "../components/Button";
import { ConfirmDialog } from "../components/ConfirmDialog";
import { DataTable } from "../components/DataTable";
import type { Column } from "../components/DataTable";
import { EmptyState } from "../components/EmptyState";
import { ErrorBanner } from "../components/ErrorBanner";
import {
  ActiveFilterSelect,
  ParentFilter,
  SearchInput,
} from "../components/Filters";
import { SelectField, TextField } from "../components/FormField";
import { Modal } from "../components/Modal";
import { PageHeader } from "../components/PageHeader";
import { Pagination } from "../components/Pagination";
import { StatusBadge } from "../components/StatusBadge";
import {
  ACCOUNT_STATUS_LABELS,
  ROLE_LABELS,
  ROLE_OPTIONS,
  formatDate,
} from "../lib/labels";
import { useResourceList } from "../lib/useResourceList";
import { useSubmit } from "../lib/useSubmit";
import {
  collectErrors,
  hasErrors,
  requireText,
  validateEmail,
  validatePassword,
  validateUsername,
} from "../lib/validation";
import type { FieldErrors } from "../lib/validation";

interface UserForm {
  username: string;
  email: string;
  fullName: string;
  role: Role;
  password: string;
}

const EMPTY_FORM: UserForm = {
  username: "",
  email: "",
  fullName: "",
  role: "FACULTY",
  password: "",
};

function roleFromValue(value: string): Role {
  const match = ROLE_OPTIONS.find((option) => option.value === value);
  return match === undefined ? "FACULTY" : match.value;
}

export function UsersPage() {
  const list = useResourceList<User>(
    (query) =>
      listUsers({
        page: query.page,
        size: query.size,
        sort: query.sort.length > 0 ? query.sort : undefined,
        search: query.search.length > 0 ? query.search : undefined,
        role: query.filters.role === "" ? undefined : query.filters.role,
        status:
          query.active === "all"
            ? undefined
            : query.active === "active"
              ? "ACTIVE"
              : "INACTIVE",
      }),
    { sort: "username:asc" },
  );

  const save = useSubmit();
  const remove = useSubmit();
  const passwordReset = useSubmit();

  const [formOpen, setFormOpen] = useState(false);
  const [editing, setEditing] = useState<User | null>(null);
  const [form, setForm] = useState<UserForm>(EMPTY_FORM);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [deleteTarget, setDeleteTarget] = useState<User | null>(null);
  const [passwordTarget, setPasswordTarget] = useState<User | null>(null);
  const [newPassword, setNewPassword] = useState("");
  const [passwordErrors, setPasswordErrors] = useState<FieldErrors>({});
  const [actionError, setActionError] = useState<string | null>(null);
  const [statusPendingId, setStatusPendingId] = useState<number | null>(null);

  const openCreate = () => {
    setEditing(null);
    setForm(EMPTY_FORM);
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const openEdit = (row: User) => {
    setEditing(row);
    setForm({
      username: row.username,
      email: row.email,
      fullName: row.fullName,
      role: row.role,
      password: "",
    });
    setErrors({});
    save.clearError();
    setFormOpen(true);
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const creating = editing === null;
    const nextErrors = collectErrors([
      ["username", creating ? validateUsername(form.username) : null],
      ["email", validateEmail(form.email)],
      ["fullName", requireText(form.fullName, "Full name", 120)],
      ["password", creating ? validatePassword(form.password) : null],
    ]);
    setErrors(nextErrors);
    if (hasErrors(nextErrors)) {
      return;
    }

    const email = form.email.trim();
    const fullName = form.fullName.trim();

    const ok = await save.run(
      async () => {
        if (editing === null) {
          await createUser({
            username: form.username.trim(),
            email,
            password: form.password,
            fullName,
            role: form.role,
          });
        } else {
          await updateUser(editing.id, { email, fullName, role: form.role });
        }
      },
      (apiError: ApiRequestError) => {
        if (Object.keys(apiError.details).length > 0) {
          setErrors(apiError.details);
        }
      },
    );

    if (ok) {
      setFormOpen(false);
      list.reload();
    }
  };

  const handlePasswordReset = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const nextErrors = collectErrors([
      ["newPassword", validatePassword(newPassword)],
    ]);
    setPasswordErrors(nextErrors);
    if (hasErrors(nextErrors) || passwordTarget === null) {
      return;
    }
    const ok = await passwordReset.run(
      () => resetUserPassword(passwordTarget.id, newPassword),
      (apiError) => {
        if (Object.keys(apiError.details).length > 0) {
          setPasswordErrors(apiError.details);
        }
      },
    );
    if (ok) {
      setPasswordTarget(null);
      setNewPassword("");
    }
  };

  const toggleStatus = async (row: User) => {
    setActionError(null);
    setStatusPendingId(row.id);
    try {
      await setUserStatus(row.id, row.status !== "ACTIVE");
      list.reload();
    } catch (cause) {
      setActionError(toApiRequestError(cause).message);
    } finally {
      setStatusPendingId(null);
    }
  };

  const confirmDelete = async () => {
    if (deleteTarget === null) {
      return;
    }
    const ok = await remove.run(() => deleteUser(deleteTarget.id));
    if (ok) {
      setDeleteTarget(null);
      list.reload();
    }
  };

  const columns: ReadonlyArray<Column<User>> = [
    {
      key: "username",
      header: "Username",
      sortField: "username",
      render: (row) => (
        <span className="font-mono text-xs text-slate-700">{row.username}</span>
      ),
    },
    {
      key: "fullName",
      header: "Full name",
      sortField: "fullName",
      render: (row) => row.fullName,
    },
    {
      key: "email",
      header: "Email",
      sortField: "email",
      render: (row) => row.email,
    },
    {
      key: "role",
      header: "Role",
      render: (row) => ROLE_LABELS[row.role],
    },
    {
      key: "status",
      header: "Status",
      render: (row) => (
        <StatusBadge tone={row.status === "ACTIVE" ? "success" : "neutral"}>
          {ACCOUNT_STATUS_LABELS[row.status]}
        </StatusBadge>
      ),
    },
    {
      key: "createdAt",
      header: "Created",
      sortField: "createdAt",
      render: (row) => formatDate(row.createdAt),
    },
    {
      key: "actions",
      header: "Actions",
      className: "text-right",
      render: (row) => (
        <div className="flex justify-end gap-3">
          <Button
            variant="link"
            onClick={() => openEdit(row)}
            aria-label={`Edit ${row.username}`}
          >
            Edit
          </Button>
          <Button
            variant="link"
            onClick={() => {
              setNewPassword("");
              setPasswordErrors({});
              passwordReset.clearError();
              setPasswordTarget(row);
            }}
            aria-label={`Reset password for ${row.username}`}
          >
            Reset password
          </Button>
          <Button
            variant="link"
            disabled={statusPendingId === row.id}
            onClick={() => void toggleStatus(row)}
            aria-label={`${row.status === "ACTIVE" ? "Deactivate" : "Activate"} ${row.username}`}
          >
            {row.status === "ACTIVE" ? "Deactivate" : "Activate"}
          </Button>
          <Button
            variant="linkDanger"
            onClick={() => {
              remove.clearError();
              setDeleteTarget(row);
            }}
            aria-label={`Delete ${row.username}`}
          >
            Delete
          </Button>
        </div>
      ),
    },
  ];

  return (
    <div>
      <PageHeader
        title="Users"
        description="Accounts for every role. Deactivation blocks login immediately; deletion is rejected while academic records reference the account."
        actions={
          <Button variant="primary" onClick={openCreate}>
            New user
          </Button>
        }
      />

      <section className="rounded-lg border border-slate-200 bg-white shadow-sm">
        <div className="flex flex-wrap items-end gap-3 border-b border-slate-200 px-4 py-3">
          <SearchInput
            id="user-search"
            value={list.searchText}
            onChange={list.setSearch}
            placeholder="Search username, name or email"
          />
          <ParentFilter
            id="user-role-filter"
            label="Role"
            allLabel="All roles"
            value={list.query.filters.role ?? ""}
            options={ROLE_OPTIONS}
            onChange={(value) => list.setFilter("role", value)}
          />
          <ActiveFilterSelect
            id="user-status-filter"
            value={list.query.active}
            onChange={list.setActive}
          />
        </div>

        {actionError !== null ? (
          <div className="px-4 pt-3">
            <ErrorBanner message={actionError} />
          </div>
        ) : null}

        {list.error !== null ? (
          <div className="px-4 py-3">
            <ErrorBanner message={list.error.message} onRetry={list.reload} />
          </div>
        ) : (
          <>
            {list.data !== null &&
            !list.loading &&
            list.data.content.length === 0 ? (
              <EmptyState
                title="No accounts match these filters"
                description="Adjust the search or filters, or create a new account."
                action={
                  <Button variant="primary" onClick={openCreate}>
                    New user
                  </Button>
                }
              />
            ) : (
              <DataTable
                caption="User accounts"
                columns={columns}
                rows={list.data?.content ?? []}
                getRowKey={(row) => row.id}
                sort={list.query.sort}
                onSort={list.setSort}
                loading={list.loading}
              />
            )}
            {list.data !== null ? (
              <Pagination
                page={list.data.page}
                totalPages={list.data.totalPages}
                totalElements={list.data.totalElements}
                first={list.data.first}
                last={list.data.last}
                disabled={list.loading}
                onPageChange={list.setPage}
              />
            ) : null}
          </>
        )}
      </section>

      <Modal
        open={formOpen}
        title={editing === null ? "New user" : `Edit ${editing.username}`}
        onClose={() => setFormOpen(false)}
        footer={
          <>
            <Button onClick={() => setFormOpen(false)} disabled={save.pending}>
              Cancel
            </Button>
            <Button
              type="submit"
              form="user-form"
              variant="primary"
              disabled={save.pending}
            >
              {save.pending ? "Saving…" : "Save"}
            </Button>
          </>
        }
      >
        {save.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={save.error} />
          </div>
        ) : null}
        <form
          id="user-form"
          className="space-y-4"
          onSubmit={(event) => void handleSubmit(event)}
          noValidate
        >
          <TextField
            id="user-username"
            label="Username"
            value={form.username}
            onChange={(value) => setForm({ ...form, username: value })}
            error={errors.username}
            hint={
              editing === null
                ? "3-64 characters: letters, digits, dot, underscore or dash."
                : "Usernames cannot be changed after creation."
            }
            disabled={editing !== null}
            required={editing === null}
          />
          <TextField
            id="user-full-name"
            label="Full name"
            value={form.fullName}
            onChange={(value) => setForm({ ...form, fullName: value })}
            error={errors.fullName}
            required
          />
          <TextField
            id="user-email"
            label="Email"
            type="email"
            value={form.email}
            onChange={(value) => setForm({ ...form, email: value })}
            error={errors.email}
            autoComplete="email"
            required
          />
          <SelectField
            id="user-role"
            label="Role"
            value={form.role}
            options={ROLE_OPTIONS}
            onChange={(value) =>
              setForm({ ...form, role: roleFromValue(value) })
            }
            error={errors.role}
            required
          />
          {editing === null ? (
            <TextField
              id="user-password"
              label="Initial password"
              type="password"
              value={form.password}
              onChange={(value) => setForm({ ...form, password: value })}
              error={errors.password}
              hint="8-72 characters. Share it with the user through a secure channel."
              autoComplete="new-password"
              required
            />
          ) : null}
        </form>
      </Modal>

      <Modal
        open={passwordTarget !== null}
        title={`Reset password for ${passwordTarget?.username ?? ""}`}
        onClose={() => setPasswordTarget(null)}
        footer={
          <>
            <Button
              onClick={() => setPasswordTarget(null)}
              disabled={passwordReset.pending}
            >
              Cancel
            </Button>
            <Button
              type="submit"
              form="password-form"
              variant="primary"
              disabled={passwordReset.pending}
            >
              {passwordReset.pending ? "Saving…" : "Reset password"}
            </Button>
          </>
        }
      >
        {passwordReset.error !== null ? (
          <div className="mb-4">
            <ErrorBanner message={passwordReset.error} />
          </div>
        ) : null}
        <form
          id="password-form"
          className="space-y-4"
          onSubmit={(event) => void handlePasswordReset(event)}
          noValidate
        >
          <TextField
            id="reset-password"
            label="New password"
            type="password"
            value={newPassword}
            onChange={setNewPassword}
            error={passwordErrors.newPassword}
            hint="8-72 characters. The user signs in with it immediately."
            autoComplete="new-password"
            required
          />
        </form>
      </Modal>

      <ConfirmDialog
        open={deleteTarget !== null}
        title="Delete user"
        message={`Delete ${deleteTarget?.username ?? "this account"}? Deactivate instead if the account owns any history — the API rejects deletion when records still reference it.`}
        pending={remove.pending}
        error={remove.error}
        onConfirm={() => void confirmDelete()}
        onCancel={() => setDeleteTarget(null)}
      />
    </div>
  );
}
