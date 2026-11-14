import { Modal } from "./Modal";
import { ErrorBanner } from "./ErrorBanner";

interface ConfirmDialogProps {
  open: boolean;
  title: string;
  message: string;
  confirmLabel?: string;
  pending: boolean;
  error?: string | null;
  /**
   * Destructive actions (delete, revoke) get the red button. Irreversible but
   * constructive actions - locking an attendance sheet - pass false so the
   * dialog does not read like a delete.
   */
  destructive?: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

const CONFIRM_TONES = {
  destructive:
    "rounded-md bg-rose-600 px-4 py-2 text-sm font-semibold text-white hover:bg-rose-700 disabled:cursor-not-allowed disabled:opacity-60",
  primary:
    "rounded-md bg-indigo-600 px-4 py-2 text-sm font-semibold text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-60",
} as const;

export function ConfirmDialog({
  open,
  title,
  message,
  confirmLabel = "Delete",
  pending,
  error = null,
  destructive = true,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  return (
    <Modal
      open={open}
      title={title}
      onClose={pending ? () => undefined : onCancel}
      footer={
        <>
          <button
            type="button"
            onClick={onCancel}
            disabled={pending}
            className="rounded-md border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-60"
          >
            Cancel
          </button>
          <button
            type="button"
            onClick={onConfirm}
            disabled={pending}
            className={
              destructive ? CONFIRM_TONES.destructive : CONFIRM_TONES.primary
            }
          >
            {pending ? "Working…" : confirmLabel}
          </button>
        </>
      }
    >
      <div className="space-y-3">
        <p className="text-sm text-slate-600">{message}</p>
        {error !== null ? <ErrorBanner message={error} /> : null}
      </div>
    </Modal>
  );
}
