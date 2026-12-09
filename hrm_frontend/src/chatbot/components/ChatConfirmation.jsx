
function ChatConfirmation({
  message,
  onConfirm,
  onCancel,
  disabled = false,
}) {
  return (
    <div className="mt-2 rounded-xl border border-amber-200 bg-amber-50 p-3">
      <p className="text-sm text-slate-700">
        {message || "Are you sure you want to continue?"}
      </p>

      <div className="mt-3 flex gap-2">
        <button
          type="button"
          onClick={onConfirm}
          disabled={disabled}
          className="rounded-lg bg-sky-600 px-3 py-2 text-xs font-medium text-white transition hover:bg-sky-700 disabled:cursor-not-allowed disabled:opacity-50"
        >
          Confirm
        </button>

        <button
          type="button"
          onClick={onCancel}
          disabled={disabled}
          className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700 transition hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50"
        >
          Cancel
        </button>
      </div>
    </div>
  );
}

export default ChatConfirmation;
