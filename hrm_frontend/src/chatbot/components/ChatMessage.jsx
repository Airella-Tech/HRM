
import { Link } from "react-router-dom";

import ChatTable from "./ChatTable";
import ChatConfirmation from "./ChatConfirmation";

function ChatMessage({
  message,
  assistantName = "HR Assistant",
  onConfirm,
  onCancel,
  confirmationDisabled = false,
}) {
  const isUser = message.sender === "user";

  const renderContent = () => {
    switch (message.type) {
      case "table":
        return (
          <ChatTable
            title={message.title}
            columns={message.columns}
            rows={message.rows}
            note={message.note}
          />
        );

      case "link":
        return (
          <div className="mt-2">
            <p className="text-sm">{message.content}</p>

            {message.url && (
              <a
                href={message.url}
                target="_blank"
                rel="noopener noreferrer"
                className="mt-2 inline-block text-sm font-medium text-sky-600 underline"
              >
                {message.label || "Open link"}
              </a>
            )}
          </div>
        );

      case "confirmation":
        return (
          <ChatConfirmation
            message={message.content}
            onConfirm={() => onConfirm?.(message)}
            onCancel={() => onCancel?.(message)}
            disabled={confirmationDisabled}
            status={message.confirmationStatus || "pending"}
          />
        );

      case "error":
        return (
          <p className="text-sm text-red-700">
            {message.content || "Something went wrong."}
          </p>
        );

      default:
        return (
          <p className="whitespace-pre-wrap break-words text-sm">
            {message.content}
          </p>
        );
    }
  };

  const sources = Array.isArray(message.sources)
    ? message.sources
    : [];

  return (
    <div
      className={`flex w-full ${
        isUser ? "justify-end" : "justify-start"
      }`}
    >
      <div
        className={`max-w-[85%] rounded-2xl px-3 py-2 ${
          isUser
            ? "rounded-br-sm bg-sky-600 text-white"
            : "rounded-bl-sm border border-slate-200 bg-white text-slate-800"
        }`}
      >
        {/* Role-based assistant name */}
        {!isUser && (
          <p className="mb-1 text-xs font-semibold text-sky-700">
            {assistantName}
          </p>
        )}

        {renderContent()}

        {/* RAG source references */}
        {!isUser && sources.length > 0 && (
          <div className="mt-3 border-t border-slate-200 pt-2">
            <p className="mb-1 text-xs font-semibold text-slate-600">
              Sources
            </p>

            <ul className="space-y-1">
              {sources.map((source, index) => (
                <li
                  key={`${source.documentId || index}-${source.pageNumber || "unknown"}-${index}`}
                  className="text-xs text-slate-500"
                >
                  <span className="font-medium text-slate-700">
                    {source.documentTitle || source.fileName || "Document"}
                  </span>

                  {source.pageNumber != null && (
                    <span> · Page {source.pageNumber}</span>
                  )}

                  {source.heading && (
                    <span> · {source.heading}</span>
                  )}
                </li>
              ))}
            </ul>
          </div>
        )}

        {/* Button to the matching HRM page */}
        {message.linkPath && (
          <Link
            to={message.linkPath}
            className="mt-2 inline-block rounded-lg border border-sky-200 bg-sky-50 px-3 py-1.5 text-xs font-medium text-sky-700 transition hover:bg-sky-100"
          >
            {message.linkLabel || "Open page"}
          </Link>
        )}

        {/* Message timestamp */}
        {message.timestamp && (
          <p
            className={`mt-1 text-right text-[10px] ${
              isUser ? "text-sky-100" : "text-slate-400"
            }`}
          >
            {new Date(message.timestamp).toLocaleTimeString([], {
              hour: "2-digit",
              minute: "2-digit",
            })}
          </p>
        )}
      </div>
    </div>
  );
}

export default ChatMessage;
