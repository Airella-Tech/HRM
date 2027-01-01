
import { MessageSquare, Plus, Trash2 } from "lucide-react";

function ChatHistory({
  conversations = [],
  activeConversationId,
  onSelect,
  onNewChat,
  onDelete,
}) {
  return (
    <div className="flex h-full flex-col bg-slate-50">
      <div className="flex items-center justify-between border-b border-slate-200 bg-white p-3">
        <h3 className="text-sm font-semibold text-slate-800">
          Chats since you logged in
        </h3>

        <button
          type="button"
          onClick={onNewChat}
          className="flex items-center gap-1 rounded-lg bg-sky-600 px-3 py-2 text-xs font-medium text-white transition hover:bg-sky-700"
        >
          <Plus size={15} />
          New chat
        </button>
      </div>

      <div className="flex-1 space-y-2 overflow-y-auto p-3">
        {conversations.length === 0 ? (
          <div className="flex h-full flex-col items-center justify-center text-center">
            <MessageSquare size={30} className="mb-2 text-slate-300" />
            <p className="text-sm font-medium text-slate-600">
              No conversations yet
            </p>
            <p className="mt-1 text-xs text-slate-400">
              Chats are temporary and are not saved.
            </p>
          </div>
        ) : (
          conversations.map((conversation) => (
            <div
              key={conversation.id}
              className={`flex items-center gap-2 rounded-xl border p-3 transition ${
                activeConversationId === conversation.id
                  ? "border-sky-300 bg-sky-50"
                  : "border-slate-200 bg-white hover:border-sky-200"
              }`}
            >
              <button
                type="button"
                onClick={() => onSelect(conversation.id)}
                className="min-w-0 flex-1 text-left"
              >
                <p className="truncate text-sm font-medium text-slate-800">
                  {conversation.title}
                </p>

                <p className="mt-1 text-xs text-slate-400">
                  {new Date(
                    conversation.updatedAt
                  ).toLocaleString([], {
                    dateStyle: "medium",
                    timeStyle: "short",
                  })}
                </p>
              </button>

              <button
                type="button"
                onClick={() => onDelete(conversation.id)}
                title="Delete conversation"
                aria-label={`Delete ${conversation.title}`}
                className="shrink-0 rounded-lg p-2 text-slate-400 transition hover:bg-red-50 hover:text-red-600"
              >
                <Trash2 size={16} />
              </button>
            </div>
          ))
        )}
      </div>
    </div>
  );
}

export default ChatHistory;
