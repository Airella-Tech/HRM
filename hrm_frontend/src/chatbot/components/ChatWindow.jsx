
import { useEffect, useRef, useState } from "react";
import {
  Bot,
  History,
  Plus,
  Trash2,
  X,
  ArrowLeft,
} from "lucide-react";

import ChatMessage from "./ChatMessage";
import ChatInput from "./ChatInput";
import ChatLoading from "./ChatLoading";
import ChatHistory from "./ChatHistory";

function ChatWindow({
  assistantName = "HR Assistant",
  messages = [],
  suggestions = [],
  conversations = [],
  activeConversationId,
  isLoading = false,
  confirmationDisabled = false,
  onClose,
  onSend,
  onClear,
  onNewChat,
  onSelectConversation,
  onDeleteConversation,
  onConfirm,
  onCancel,
}) {
  const messagesEndRef = useRef(null);
  const [showHistory, setShowHistory] = useState(false);

  useEffect(() => {
    if (!showHistory) {
      messagesEndRef.current?.scrollIntoView({
        behavior: "smooth",
      });
    }
  }, [messages, isLoading, showHistory]);

  const handleNewChat = async () => {
    await onNewChat?.();
    setShowHistory(false);
  };

  const handleSelectConversation = async (conversationId) => {
    await onSelectConversation?.(conversationId);
    setShowHistory(false);
  };

  const handleDeleteConversation = async (conversationId) => {
    await onDeleteConversation?.(conversationId);
  };

  // Support both object-based and string-based suggestions.
  const getSuggestionLabel = (suggestion) => {
    if (typeof suggestion === "string") {
      return suggestion;
    }

    return suggestion?.label || suggestion?.prompt || "";
  };

  const getSuggestionPrompt = (suggestion) => {
    if (typeof suggestion === "string") {
      return suggestion;
    }

    return suggestion?.prompt || suggestion?.label || "";
  };

  return (
    <section className="fixed bottom-24 right-4 z-[1000] flex h-[min(600px,calc(100vh-120px))] w-[min(390px,calc(100vw-32px))] flex-col overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-2xl sm:right-6">
      {/* Header */}
      <div className="flex items-center justify-between bg-slate-900 px-4 py-3 text-white">
        <div className="flex min-w-0 items-center gap-3">
          {showHistory ? (
            <button
              type="button"
              onClick={() => setShowHistory(false)}
              title="Back to chat"
              aria-label="Back to chat"
              className="rounded-lg p-2 text-slate-300 transition hover:bg-slate-700 hover:text-white"
            >
              <ArrowLeft size={19} />
            </button>
          ) : (
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-sky-500">
              <Bot size={22} />
            </div>
          )}

          <div className="min-w-0">
            <h2 className="truncate text-sm font-semibold">
              {showHistory ? "Conversation History" : assistantName}
            </h2>

            <p className="text-xs text-slate-300">
              Online · Demo mode
            </p>
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-1">
          {!showHistory && (
            <>
              <button
                type="button"
                onClick={() => setShowHistory(true)}
                title="Conversation history"
                aria-label="Conversation history"
                className="rounded-lg p-2 text-slate-300 transition hover:bg-slate-700 hover:text-white"
              >
                <History size={17} />
              </button>

              <button
                type="button"
                onClick={handleNewChat}
                title="New conversation"
                aria-label="New conversation"
                className="rounded-lg p-2 text-slate-300 transition hover:bg-slate-700 hover:text-white"
              >
                <Plus size={19} />
              </button>

              <button
                type="button"
                onClick={onClear}
                title="Delete current conversation"
                aria-label="Delete current conversation"
                className="rounded-lg p-2 text-slate-300 transition hover:bg-slate-700 hover:text-white"
              >
                <Trash2 size={17} />
              </button>
            </>
          )}

          <button
            type="button"
            onClick={onClose}
            title="Close chat"
            aria-label="Close chat"
            className="rounded-lg p-2 text-slate-300 transition hover:bg-slate-700 hover:text-white"
          >
            <X size={19} />
          </button>
        </div>
      </div>

      {/* Conversation History */}
      {showHistory ? (
        <ChatHistory
          conversations={conversations}
          activeConversationId={activeConversationId}
          onSelect={handleSelectConversation}
          onNewChat={handleNewChat}
          onDelete={handleDeleteConversation}
        />
      ) : (
        <>
          {/* Messages */}
          <div className="flex-1 space-y-4 overflow-y-auto bg-slate-50 p-3">
            {messages.map((message, index) => (
              <ChatMessage
                key={message.id ?? `message-${index}`}
                message={message}
                assistantName={assistantName}
                onConfirm={onConfirm}
                onCancel={onCancel}
                confirmationDisabled={isLoading || confirmationDisabled}
              />
            ))}

            {isLoading && <ChatLoading />}

            {/* Suggested questions */}
            {messages.length <= 1 &&
              !isLoading &&
              suggestions.length > 0 && (
                <div className="pt-2">
                  <p className="mb-2 text-xs font-medium text-slate-500">
                    Suggested questions
                  </p>

                  <div className="flex flex-wrap gap-2">
                    {suggestions.map((suggestion, index) => {
                      const label = getSuggestionLabel(suggestion);
                      const prompt = getSuggestionPrompt(suggestion);

                      if (!label || !prompt) {
                        return null;
                      }

                      const category =
                        typeof suggestion === "object"
                          ? suggestion.category || "suggestion"
                          : "suggestion";

                      return (
                        <button
                          key={`${category}-${prompt}-${index}`}
                          type="button"
                          onClick={() => onSend?.(prompt)}
                          disabled={isLoading}
                          className="rounded-full border border-sky-200 bg-white px-3 py-2 text-left text-xs text-sky-700 transition hover:bg-sky-50 disabled:cursor-not-allowed disabled:opacity-50"
                        >
                          {label}
                        </button>
                      );
                    })}
                  </div>
                </div>
              )}

            <div ref={messagesEndRef} />
          </div>

          {/* Input */}
          <ChatInput
            onSend={onSend}
            disabled={isLoading}
          />
        </>
      )}
    </section>
  );
}

export default ChatWindow;
