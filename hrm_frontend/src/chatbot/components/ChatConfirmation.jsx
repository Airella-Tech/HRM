
// status: "pending" (buttons shown), "processing" (buttons disabled),
// "confirmed", "cancelled", "failed" or "inactive" (no buttons, a note instead).
const STATUS_NOTES = {
  confirmed: "You confirmed this request.",
  cancelled: "You cancelled this request.",
  failed: "This request could not be completed.",
  inactive: "This request is no longer active. Please ask again if you still need it.",
};

function ChatConfirmation({
  message,
  onConfirm,
  onCancel,
  disabled = false,
  status = "pending",
}) {
  const showButtons = status === "pending" || status === "processing";
  const buttonsDisabled = disabled || status === "processing";

  return (
    <div className="mt-2 rounded-xl border border-amber-200 bg-amber-50 p-3">
      <p className="text-sm text-slate-700">
        {message || "Are you sure you want to continue?"}
      </p>

      {showButtons ? (
        <div className="mt-3 flex gap-2">
          <button
            type="button"
            onClick={onConfirm}
            disabled={buttonsDisabled}
            className="rounded-lg bg-sky-600 px-3 py-2 text-xs font-medium text-white transition hover:bg-sky-700 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {status === "processing" ? "Working..." : "Confirm"}
          </button>

          <button
            type="button"
            onClick={onCancel}
            disabled={buttonsDisabled}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-700 transition hover:bg-slate-100 disabled:cursor-not-allowed disabled:opacity-50"
          >
            Cancel
          </button>
        </div>
      ) : (
        <p className="mt-2 text-xs italic text-slate-500">
          {STATUS_NOTES[status] || STATUS_NOTES.inactive}
        </p>
      )}
    </div>
  );
}

export default ChatConfirmation;
