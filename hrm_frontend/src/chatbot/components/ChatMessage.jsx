
import { Link } from "react-router-dom";
import ReactMarkdown from "react-markdown";
import remarkGfm from "remark-gfm";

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

  const sources = Array.isArray(message.sources)
    ? message.sources
    : [];

  // Normalize backend message type.
  const messageType = String(message.type || "")
    .toLowerCase()
    .replace(/[\s-]+/g, "_");

  // Support different confirmation data property names.
  const confirmationData =
    message.confirmationData ||
    message.confirmationDetails ||
    message.confirmation ||
    null;

  // Detect confirmation messages.
  const isConfirmation =
    !isUser &&
    (
      ["confirmation", "tool_confirmation"].includes(messageType) ||
      Boolean(confirmationData) ||
      /please confirm the interview details|waiting for your confirmation|the interview will be created only after your confirmation/i.test(
        String(message.content || "")
      )
    );

  // Format timestamp.
  const formattedTime = message.timestamp
    ? new Date(message.timestamp).toLocaleTimeString([], {
        hour: "2-digit",
        minute: "2-digit",
      })
    : null;

  // Convert [Source 1] references into clickable source links.
  const formatCitations = (content) =>
    String(content || "").replace(
      /\[Source\s+(\d+)\]/gi,
      (_, number) => `[Source ${number}](#source-${number})`
    );

  // Professional Markdown renderer.
  const renderMarkdown = (content, userMessage = false) => (
    <div
      className={`
        min-w-0 break-words text-sm leading-7

        ${userMessage ? "text-white" : "text-slate-700"}

        [&_p]:mb-3
        [&_p:last-child]:mb-0

        [&_strong]:font-bold
        [&_strong]:text-inherit

        [&_em]:italic

        [&_h1]:mb-3
        [&_h1]:mt-4
        [&_h1]:text-lg
        [&_h1]:font-bold

        [&_h2]:mb-2
        [&_h2]:mt-4
        [&_h2]:text-base
        [&_h2]:font-bold

        [&_h3]:mb-2
        [&_h3]:mt-3
        [&_h3]:text-sm
        [&_h3]:font-semibold

        [&_ul]:mb-3
        [&_ul]:ml-5
        [&_ul]:list-disc

        [&_ol]:mb-3
        [&_ol]:ml-5
        [&_ol]:list-decimal

        [&_li]:mb-1
        [&_li]:pl-1

        [&_blockquote]:my-3
        [&_blockquote]:border-l-4
        [&_blockquote]:border-blue-300
        [&_blockquote]:pl-3
        [&_blockquote]:text-slate-500

        [&_hr]:my-4
        [&_hr]:border-slate-200

        [&_code]:rounded
        [&_code]:bg-slate-100
        [&_code]:px-1.5
        [&_code]:py-0.5
        [&_code]:text-xs
        [&_code]:text-slate-800

        [&_pre]:my-3
        [&_pre]:overflow-x-auto
        [&_pre]:rounded-xl
        [&_pre]:bg-slate-900
        [&_pre]:p-4
        [&_pre]:text-white

        [&_pre_code]:bg-transparent
        [&_pre_code]:p-0
        [&_pre_code]:text-white

        [&_table]:w-full
        [&_table]:border-collapse

        [&_th]:border
        [&_th]:border-slate-200
        [&_th]:bg-slate-50
        [&_th]:p-2
        [&_th]:text-left
        [&_th]:text-xs
        [&_th]:font-semibold
        [&_th]:text-slate-700

        [&_td]:border
        [&_td]:border-slate-200
        [&_td]:p-2
        [&_td]:text-sm
      `}
    >
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          a: ({ href, children }) => {
            // RAG source references.
            if (/^#source-\d+$/.test(href || "")) {
              return (
                <a
                  href={href}
                  className="
                    inline-flex items-center
                    rounded-md border border-sky-100
                    bg-sky-50 px-2 py-0.5
                    text-xs font-semibold text-sky-700
                    no-underline transition
                    hover:bg-sky-100
                  "
                >
                  {children}
                </a>
              );
            }

            // External links.
            return (
              <a
                href={href}
                target="_blank"
                rel="noopener noreferrer"
                className={`
                  font-medium underline underline-offset-2
                  ${
                    userMessage
                      ? "text-white decoration-white/60 hover:text-blue-100"
                      : "text-blue-600 decoration-blue-300 hover:text-blue-800"
                  }
                `}
              >
                {children}
              </a>
            );
          },

          table: ({ children }) => (
            <div className="my-4 overflow-x-auto rounded-xl border border-slate-200">
              <table className="w-full border-collapse">
                {children}
              </table>
            </div>
          ),
        }}
      >
        {userMessage
          ? String(content || "")
          : formatCitations(content)}
      </ReactMarkdown>
    </div>
  );

  // Message content renderer.
  const renderContent = () => {
    if (isConfirmation) {
      return (
        <ChatConfirmation
          message={message.content}
          confirmationData={confirmationData}
          onConfirm={() => onConfirm?.(message)}
          onCancel={() => onCancel?.(message)}
          disabled={confirmationDisabled}
          status={
            message.confirmationStatus ||
            message.status ||
            "pending"
          }
        />
      );
    }

    switch (messageType) {
      case "table":
        return (
          <div className="overflow-hidden rounded-xl border border-slate-200">
            <ChatTable
              title={message.title}
              columns={message.columns}
              rows={message.rows}
              note={message.note}
            />
          </div>
        );

      case "link":
        return (
          <div className="space-y-3">
            {renderMarkdown(message.content, isUser)}

            {message.url && (
              <a
                href={message.url}
                target="_blank"
                rel="noopener noreferrer"
                className="
                  inline-flex items-center gap-2
                  rounded-lg border border-blue-200
                  bg-blue-50 px-4 py-2.5
                  text-sm font-semibold text-blue-700
                  transition duration-200
                  hover:border-blue-300 hover:bg-blue-100
                "
              >
                {message.label || "Open link"}
                <span aria-hidden="true">↗</span>
              </a>
            )}
          </div>
        );

      case "error":
        return (
          <div className="
            flex items-start gap-3
            rounded-xl border border-red-200
            bg-red-50 px-4 py-3
          ">
            <div className="
              flex h-7 w-7 shrink-0 items-center
              justify-center rounded-full bg-red-100
              text-sm font-bold text-red-600
            ">
              !
            </div>

            <div className="min-w-0">
              <p className="text-xs font-semibold text-red-800">
                Unable to process request
              </p>

              <div className="mt-1 break-words text-sm leading-6 text-red-700">
                {renderMarkdown(
                  message.content || "Something went wrong. Please try again.",
                  false
                )}
              </div>
            </div>
          </div>
        );

      default:
        return renderMarkdown(message.content, isUser);
    }
  };

  // Assistant avatar.
  const AssistantAvatar = () => (
    <div className="
      flex h-9 w-9 shrink-0 items-center
      justify-center rounded-xl
      bg-gradient-to-br from-slate-800 to-blue-900
      text-xs font-bold tracking-wide text-white
      shadow-sm
    ">
      AI
    </div>
  );

  // User avatar.
  const UserAvatar = () => (
    <div className="
      flex h-9 w-9 shrink-0 items-center
      justify-center rounded-xl
      border border-slate-200 bg-slate-100
      text-xs font-semibold text-slate-600
    ">
      You
    </div>
  );

  // Confirmation messages use full available width.
  if (isConfirmation) {
    return (
      <div className="flex w-full justify-start">
        <div className="w-full min-w-0">
          <div className="mb-3 flex items-center gap-3">
            <AssistantAvatar />

            <div>
              <p className="text-sm font-semibold text-slate-800">
                {assistantName}
              </p>

              <p className="text-[11px] text-slate-400">
                Interview confirmation
              </p>
            </div>
          </div>

          {renderContent()}

          {formattedTime && (
            <p className="mt-2 text-[11px] text-slate-400">
              {formattedTime}
            </p>
          )}
        </div>
      </div>
    );
  }

  // User message design.
  if (isUser) {
    return (
      <div className="flex w-full justify-end">
        <div className="
          flex max-w-[90%] items-end gap-2
          sm:max-w-[80%]
        ">
          <div className="min-w-0">
            <div className="
              rounded-2xl rounded-br-md
              border border-blue-700
              bg-gradient-to-br from-blue-600 to-blue-700
              px-4 py-3
              text-white shadow-sm
              shadow-blue-900/10
            ">
              {renderContent()}
            </div>

            {formattedTime && (
              <p className="mt-1.5 px-1 text-right text-[10px] font-medium text-slate-400">
                {formattedTime}
              </p>
            )}
          </div>

          <UserAvatar />
        </div>
      </div>
    );
  }

  // Assistant message design.
  return (
    <div className="flex w-full justify-start">
      <div className="
        flex w-full min-w-0 max-w-[95%]
        items-start gap-3
        sm:max-w-[90%]
      ">
        <AssistantAvatar />

        <div className="
          min-w-0 flex-1 overflow-hidden
          rounded-2xl rounded-tl-md
          border border-slate-200
          bg-white shadow-sm
          transition-shadow duration-200
          hover:shadow-md
        ">

          {/* Assistant header */}
          <div className="
            flex items-center justify-between
            border-b border-slate-100
            bg-slate-50/80 px-4 py-3
          ">
            <div>
              <p className="text-xs font-semibold text-slate-800">
                {assistantName}
              </p>

              <div className="mt-1 flex items-center gap-1.5">
                <span className="
                  h-1.5 w-1.5 rounded-full bg-emerald-500
                " />

                <span className="text-[10px] text-slate-400">
                  AI Assistant
                </span>
              </div>
            </div>

            {messageType === "error" && (
              <span className="
                rounded-full border border-red-200
                bg-red-50 px-2.5 py-1
                text-[10px] font-semibold text-red-600
              ">
                Error
              </span>
            )}
          </div>

          {/* Message body */}
          <div className="min-w-0 px-4 py-4">
            {renderContent()}

            {/* RAG document references */}
            {sources.length > 0 && (
              <div className="mt-5 border-t border-slate-100 pt-4">
                <div className="mb-3 flex items-center gap-2">
                  <div className="
                    flex h-8 w-8 items-center
                    justify-center rounded-lg
                    bg-blue-50 text-blue-700
                  ">
                    <svg
                      xmlns="http://www.w3.org/2000/svg"
                      width="16"
                      height="16"
                      viewBox="0 0 24 24"
                      fill="none"
                      stroke="currentColor"
                      strokeWidth="1.8"
                      strokeLinecap="round"
                      strokeLinejoin="round"
                    >
                      <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                      <path d="M14 2v6h6" />
                      <path d="M8 13h8" />
                      <path d="M8 17h8" />
                    </svg>
                  </div>

                  <div>
                    <p className="text-xs font-semibold text-slate-800">
                      Document References
                    </p>

                    <p className="text-[10px] text-slate-400">
                      {sources.length} supporting document
                      {sources.length !== 1 ? "s" : ""}
                    </p>
                  </div>
                </div>

                <div className="space-y-2">
                  {sources.map((source, index) => {
                    const sourceNumber =
                      source.sourceNumber ?? index + 1;

                    return (
                      <div
                        id={`source-${sourceNumber}`}
                        key={`${source.documentId || index}-${source.pageNumber || "unknown"}-${index}`}
                        className="
                          scroll-mt-4 rounded-xl
                          border border-slate-200
                          bg-slate-50 px-3 py-3
                          transition duration-200
                          hover:border-blue-200
                          hover:bg-blue-50/50
                        "
                      >
                        <div className="flex items-start gap-3">
                          <div className="
                            flex h-7 w-7 shrink-0
                            items-center justify-center
                            rounded-lg bg-blue-100
                            text-xs font-bold text-blue-700
                          ">
                            {sourceNumber}
                          </div>

                          <div className="min-w-0 flex-1">
                            <p className="break-words text-xs font-semibold text-slate-700">
                              {source.documentTitle ||
                                source.fileName ||
                                "HR Document"}
                            </p>

                            {(source.pageNumber != null ||
                              source.heading) && (
                              <p className="mt-1 text-[11px] leading-5 text-slate-500">
                                {[
                                  source.pageNumber != null
                                    ? `Page ${source.pageNumber}`
                                    : null,
                                  source.heading || null,
                                ]
                                  .filter(Boolean)
                                  .join(" · ")}
                              </p>
                            )}
                          </div>
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>
            )}

            {/* HRM navigation button */}
            {message.linkPath && (
              <Link
                to={message.linkPath}
                className="
                  mt-4 inline-flex items-center gap-2
                  rounded-lg border border-blue-200
                  bg-blue-50 px-4 py-2.5
                  text-xs font-semibold text-blue-700
                  transition duration-200
                  hover:border-blue-300
                  hover:bg-blue-100
                "
              >
                {message.linkLabel || "Open page"}
                <span aria-hidden="true">→</span>
              </Link>
            )}
          </div>

          {/* Message footer */}
          <div className="
            flex items-center justify-between
            border-t border-slate-100
            bg-slate-50/60 px-4 py-2
          ">
            <span className="text-[10px] text-slate-400">
              {formattedTime || ""}
            </span>

            {messageType !== "error" && (
              <span className="
                text-[10px] font-medium
                text-slate-400
              ">
                HRM Assistant
              </span>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export default ChatMessage;
