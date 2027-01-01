
const STATUS_NOTES = {
  confirmed: "You confirmed this request.",
  cancelled: "You cancelled this request.",
  failed: "This request could not be completed.",
  inactive:
    "This request is no longer active. Please ask again if you still need it.",
};

const STATUS_STYLES = {
  pending: {
    container: "border-amber-200 bg-amber-50/80",
    icon: "bg-amber-100 text-amber-700",
    label: "Awaiting confirmation",
    labelColor: "text-amber-800",
  },
  processing: {
    container: "border-blue-200 bg-blue-50/80",
    icon: "bg-blue-100 text-blue-700",
    label: "Processing request",
    labelColor: "text-blue-800",
  },
  confirmed: {
    container: "border-emerald-200 bg-emerald-50/80",
    icon: "bg-emerald-100 text-emerald-700",
    label: "Request confirmed",
    labelColor: "text-emerald-800",
  },
  cancelled: {
    container: "border-slate-200 bg-slate-50",
    icon: "bg-slate-200 text-slate-600",
    label: "Request cancelled",
    labelColor: "text-slate-700",
  },
  failed: {
    container: "border-red-200 bg-red-50",
    icon: "bg-red-100 text-red-700",
    label: "Request failed",
    labelColor: "text-red-800",
  },
  inactive: {
    container: "border-slate-200 bg-slate-50",
    icon: "bg-slate-200 text-slate-600",
    label: "Request inactive",
    labelColor: "text-slate-700",
  },
};

function ChatConfirmation({
  message,
  onConfirm,
  onCancel,
  disabled = false,
  status = "pending",
}) {
  const normalizedStatus = String(status || "pending").toLowerCase();

  const showButtons =
    normalizedStatus === "pending" ||
    normalizedStatus === "processing";

  const buttonsDisabled =
    disabled || normalizedStatus === "processing";

  const currentStyle =
    STATUS_STYLES[normalizedStatus] || STATUS_STYLES.inactive;

  const isProcessing = normalizedStatus === "processing";

  return (
    <div
      className={`
        w-full overflow-hidden rounded-xl
        border ${currentStyle.container}
        shadow-sm
        transition duration-200
      `}
    >
      {/* Confirmation header */}
      <div className="
        flex items-center justify-between gap-3
        border-b border-black/5
        px-4 py-3
      ">
        <div className="flex min-w-0 items-center gap-3">
          <div className={`
            flex h-9 w-9 shrink-0
            items-center justify-center
            rounded-xl ${currentStyle.icon}
          `}>
            {isProcessing ? (
              <svg
                className="h-5 w-5 animate-spin"
                xmlns="http://www.w3.org/2000/svg"
                fill="none"
                viewBox="0 0 24 24"
              >
                <circle
                  className="opacity-25"
                  cx="12"
                  cy="12"
                  r="10"
                  stroke="currentColor"
                  strokeWidth="4"
                />
                <path
                  className="opacity-75"
                  fill="currentColor"
                  d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"
                />
              </svg>
            ) : (
              <svg
                xmlns="http://www.w3.org/2000/svg"
                width="19"
                height="19"
                viewBox="0 0 24 24"
                fill="none"
                stroke="currentColor"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
              >
                <path d="M12 9v4" />
                <path d="M12 17h.01" />
                <path d="M10.3 3.9 1.8 18.2a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0Z" />
              </svg>
            )}
          </div>

          <div className="min-w-0">
            <p className={`text-sm font-semibold ${currentStyle.labelColor}`}>
              {currentStyle.label}
            </p>

            <p className="mt-0.5 text-[11px] text-slate-500">
              HRM action confirmation
            </p>
          </div>
        </div>

        <span className="
          shrink-0 rounded-full
          border border-black/5
          bg-white/70 px-2.5 py-1
          text-[10px] font-semibold uppercase
          tracking-wide text-slate-600
        ">
          {normalizedStatus}
        </span>
      </div>

      {/* Confirmation message */}
      <div className="px-4 py-4">
        <p className="whitespace-pre-wrap break-words text-sm leading-6 text-slate-700">
          {message || "Are you sure you want to continue?"}
        </p>

        {showButtons ? (
          <>
            <p className="mt-3 text-xs leading-5 text-slate-500">
              {isProcessing
                ? "Your request is being processed. Please wait."
                : "Please review the details before confirming this action."}
            </p>

            {/* Action buttons */}
            <div className="mt-4 flex flex-wrap gap-2">
              <button
                type="button"
                onClick={onConfirm}
                disabled={buttonsDisabled}
                className="
                  inline-flex items-center justify-center gap-2
                  rounded-lg bg-blue-700
                  px-5 py-2.5
                  text-xs font-semibold text-white
                  shadow-sm shadow-blue-900/10
                  transition duration-200
                  hover:bg-blue-800
                  focus:outline-none focus:ring-2
                  focus:ring-blue-500 focus:ring-offset-2
                  disabled:cursor-not-allowed
                  disabled:opacity-50
                "
              >
                {isProcessing ? (
                  <>
                    <svg
                      className="h-4 w-4 animate-spin"
                      xmlns="http://www.w3.org/2000/svg"
                      fill="none"
                      viewBox="0 0 24 24"
                    >
                      <circle
                        className="opacity-25"
                        cx="12"
                        cy="12"
                        r="10"
                        stroke="currentColor"
                        strokeWidth="4"
                      />
                      <path
                        className="opacity-75"
                        fill="currentColor"
                        d="M4 12a8 8 0 018-8V0C5.373 0 0 5.373 0 12h4z"
                      />
                    </svg>
                    Processing...
                  </>
                ) : (
                  <>
                    <svg
                      xmlns="http://www.w3.org/2000/svg"
                      width="15"
                      height="15"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="2"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    >
                      <path d="m5 12 4 4L19 6" />
                    </svg>
                    Confirm
                  </>
                )}
              </button>

              <button
                type="button"
                onClick={onCancel}
                disabled={buttonsDisabled}
                className="
                  inline-flex items-center justify-center gap-2
                  rounded-lg border border-slate-300
                  bg-white px-5 py-2.5
                  text-xs font-semibold text-slate-700
                  transition duration-200
                  hover:border-slate-400 hover:bg-slate-100
                  focus:outline-none focus:ring-2
                  focus:ring-slate-300 focus:ring-offset-2
                  disabled:cursor-not-allowed
                  disabled:opacity-50
                "
              >
                Cancel
              </button>
            </div>
          </>
        ) : (
          /* Final status message */
          <div className="
            mt-4 flex items-start gap-2
            rounded-lg border border-black/5
            bg-white/70 px-3 py-2.5
          ">
            <svg
              xmlns="http://www.w3.org/2000/svg"
              width="16"
              height="16"
              viewBox="0 0 24 24"
              fill="none"
              stroke="currentColor"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
              className={`mt-0.5 shrink-0 ${currentStyle.labelColor}`}
            >
              {normalizedStatus === "confirmed" ? (
                <path d="m5 12 4 4L19 6" />
              ) : (
                <>
                  <circle cx="12" cy="12" r="10" />
                  <path d="M12 8v4" />
                  <path d="M12 16h.01" />
                </>
              )}
            </svg>

            <p className="text-xs leading-5 text-slate-600">
              {STATUS_NOTES[normalizedStatus] || STATUS_NOTES.inactive}
            </p>
          </div>
        )}
      </div>
    </div>
  );
}

export default ChatConfirmation;
