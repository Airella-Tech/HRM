import { useCallback, useEffect, useRef, useState } from "react";
import { MessageCircle, X } from "lucide-react";

import ChatWindow from "./ChatWindow";
import chatbotApi from "../services/chatbotApi";

function ChatWidget({ role = "employee" }) {
  const [isOpen, setIsOpen] = useState(false);
  const [messages, setMessages] = useState([]);
  const [suggestions, setSuggestions] = useState([]);
  const [conversations, setConversations] = useState([]);
  const [activeConversationId, setActiveConversationId] = useState(null);
  const [isLoading, setIsLoading] = useState(false);

  // Changes when the login token changes in another tab, so that the
  // previous login's chat is cleared from the screen.
  const [loginToken, setLoginToken] = useState(() =>
    localStorage.getItem("token"),
  );

  useEffect(() => {
    const syncLogin = () => setLoginToken(localStorage.getItem("token"));

    window.addEventListener("storage", syncLogin);
    return () => window.removeEventListener("storage", syncLogin);
  }, []);

  // Tracks requests so responses from a previous area cannot update
  // the currently active chatbot.
  const requestVersionRef = useRef(0);

  // Keep the current role available to asynchronous callbacks.
  const currentRoleRef = useRef(role);
  currentRoleRef.current = role;

  const assistantNames = {
    employee: "Employee Assistant",
    hr: "HR Assistant",
    admin: "Admin Assistant",
    recruiter: "Recruitment Assistant",
  };

  const assistantName = assistantNames[role] || "HR Assistant";

  const createWelcomeMessage = useCallback(async () => {
    const welcome = await chatbotApi.getWelcomeMessage(role);

    return {
      id: `welcome-${Date.now()}`,
      sender: "assistant",
      type: "text",
      content: welcome,
      timestamp: new Date().toISOString(),
    };
  }, [role]);

  // Check whether an asynchronous request still belongs to
  // the currently active chatbot area.
  const isCurrentRequest = useCallback(
    (requestVersion) =>
      requestVersionRef.current === requestVersion &&
      currentRoleRef.current === role,
    [role],
  );

  // Refresh conversations only for the currently selected area.
  const refreshConversations = useCallback(
    async (requestVersion = requestVersionRef.current) => {
      const history = await chatbotApi.getConversations(role);

      if (isCurrentRequest(requestVersion)) {
        setConversations(history);
      }

      return history;
    },
    [role, isCurrentRequest],
  );

  // Start a new empty conversation.
  // The backend creates it when the first message is sent.
  const handleNewConversation = async () => {
    if (isLoading) return;

    const requestVersion = requestVersionRef.current;

    setActiveConversationId(null);

    try {
      const welcome = await createWelcomeMessage();

      if (!isCurrentRequest(requestVersion)) return;

      setMessages([welcome]);
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Failed to create welcome message:", error);
    }
  };

  // Load an existing conversation from the active area.
  const handleSelectConversation = async (conversationId) => {
    if (isLoading) return;

    const requestVersion = requestVersionRef.current;

    try {
      const conversation = await chatbotApi.getConversation(
        conversationId,
        role,
      );

      if (!isCurrentRequest(requestVersion)) return;

      setActiveConversationId(conversation.id);
      setMessages(conversation.messages);
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Failed to load conversation:", error);
    }
  };

  // Delete a conversation from the active area.
  const handleDeleteConversation = async (conversationId) => {
    if (isLoading) return;

    const requestVersion = requestVersionRef.current;

    try {
      try {
        await chatbotApi.deleteConversation(conversationId, role);
      } catch (error) {
        // 404 means the temporary chat has already expired on the server.
        if (!error.message?.startsWith("404")) throw error;
      }

      if (!isCurrentRequest(requestVersion)) return;

      const history = await refreshConversations(requestVersion);

      if (!isCurrentRequest(requestVersion)) return;

      if (activeConversationId === conversationId) {
        if (history.length > 0) {
          const conversation = await chatbotApi.getConversation(
            history[0].id,
            role,
          );

          if (!isCurrentRequest(requestVersion)) return;

          setActiveConversationId(conversation.id);
          setMessages(conversation.messages);
        } else {
          setActiveConversationId(null);

          const welcome = await createWelcomeMessage();

          if (!isCurrentRequest(requestVersion)) return;

          setMessages([welcome]);
        }
      }
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Failed to delete conversation:", error);
    }
  };

  // Delete the active conversation.
  const handleClearConversation = async () => {
    if (!activeConversationId || isLoading) return;

    await handleDeleteConversation(activeConversationId);
  };

  // Initialize the chatbot whenever the active area or login changes.
  useEffect(() => {
    const requestVersion = ++requestVersionRef.current;

    let isMounted = true;

    const isActive = () =>
      isMounted &&
      requestVersionRef.current === requestVersion &&
      currentRoleRef.current === role;

    // Clear the previous area's data immediately.
    setMessages([]);
    setSuggestions([]);
    setConversations([]);
    setActiveConversationId(null);
    setIsLoading(true);

    const initializeChat = async () => {
      try {
        const [roleSuggestions, history] = await Promise.all([
          chatbotApi.getSuggestions(role),
          chatbotApi.getConversations(role),
        ]);

        if (!isActive()) return;

        setSuggestions(roleSuggestions);
        setConversations(history);

        if (history.length > 0) {
          const latestConversation = await chatbotApi.getConversation(
            history[0].id,
            role,
          );

          if (!isActive()) return;

          setActiveConversationId(latestConversation.id);
          setMessages(latestConversation.messages);
        } else {
          const welcome = await createWelcomeMessage();

          if (!isActive()) return;

          setActiveConversationId(null);
          setMessages([welcome]);
        }
      } catch (error) {
        if (!isActive()) return;

        console.error("Failed to initialize chatbot:", error);

        setMessages([
          {
            id: `error-${Date.now()}`,
            sender: "assistant",
            type: "error",
            content: error.message || "Unable to connect to the chatbot.",
            timestamp: new Date().toISOString(),
          },
        ]);
      } finally {
        if (isActive()) {
          setIsLoading(false);
        }
      }
    };

    initializeChat();

    return () => {
      isMounted = false;
    };
  }, [role, loginToken, createWelcomeMessage]);

  // Send a message to the backend using the active area.
  const handleSendMessage = async (message) => {
    if (!message.trim() || isLoading) return;

    const requestVersion = requestVersionRef.current;

    const userMessage = {
      id: `${Date.now()}-user`,
      sender: "user",
      type: "text",
      content: message,
      timestamp: new Date().toISOString(),
    };

    setMessages((previous) => [...previous, userMessage]);
    setIsLoading(true);

    try {
      const response = await chatbotApi.sendMessage(
        message,
        activeConversationId,
        role,
      );

      if (!isCurrentRequest(requestVersion)) return;

      // The first response contains the newly created conversation ID.
      if (response.conversationId) {
        setActiveConversationId(response.conversationId);
      }

      // A different ID means the old temporary chat expired and the server
      // started a new one, so drop the old messages from the screen.
      const startedOver =
        activeConversationId &&
        response.conversationId &&
        response.conversationId !== activeConversationId;

      setMessages((previous) =>
        startedOver ? [userMessage, response] : [...previous, response],
      );

      await refreshConversations(requestVersion);
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Chatbot message error:", error);

      setMessages((previous) => [
        ...previous,
        {
          id: `${Date.now()}-error`,
          sender: "assistant",
          type: "error",
          content: error.message || "Sorry, something went wrong.",
          timestamp: new Date().toISOString(),
        },
      ]);
    } finally {
      if (isCurrentRequest(requestVersion)) {
        setIsLoading(false);
      }
    }
  };

  // Update one message in place.
  const updateMessage = (messageId, changes) => {
    setMessages((previous) =>
      previous.map((item) =>
        item.id === messageId ? { ...item, ...changes } : item,
      ),
    );
  };

  // Handle confirmation cards from both chatbot implementations.
  const handleConfirm = async (message) => {
    if (isLoading || !message) return;
    const requestVersion = requestVersionRef.current;

    // Recruitment pending-action confirmation.
    if (message.pendingActionId && role === "recruiter") {
      setIsLoading(true);

      try {
        const result = await chatbotApi.confirmAction(
          { pendingActionId: message.pendingActionId },
          role,
        );

        if (!isCurrentRequest(requestVersion)) return;

        updateMessage(message.id, {
          type: "text",
          needsConfirmation: false,
          pendingActionId: null,
        });

        setMessages((previous) => [
          ...previous,
          {
            id: `${Date.now()}-confirmation`,
            sender: "assistant",
            type: "text",
            content:
              result?.message ||
              result?.text ||
              "Action confirmed successfully.",
            timestamp: new Date().toISOString(),
          },
        ]);

        await refreshConversations(requestVersion);
      } catch (error) {
        if (!isCurrentRequest(requestVersion)) return;

        console.error("Chatbot confirmation error:", error);

        setMessages((previous) => [
          ...previous,
          {
            id: `${Date.now()}-confirmation-error`,
            sender: "assistant",
            type: "error",
            content: error.message || "Unable to confirm this action.",
            timestamp: new Date().toISOString(),
          },
        ]);
      } finally {
        if (isCurrentRequest(requestVersion)) {
          setIsLoading(false);
        }
      }

      return;
    }

    // Employee / HR / Admin confirmation-card flow.
    if (!(message.confirmationId || message.pendingActionId)) return;

    await resolveConfirmation(message, true);
  };

  // Handle Yes / No confirmation cards.
  const resolveConfirmation = async (message, confirmed) => {
    if (
      !message ||
      isLoading ||
      !(message.confirmationId || message.pendingActionId)
    )
      return;

    const status = message.confirmationStatus || "pending";

    if (status !== "pending") return;

    const requestVersion = requestVersionRef.current;

    updateMessage(message.id, {
      confirmationStatus: "processing",
    });

    setIsLoading(true);

    try {
      const response = await chatbotApi.confirmAction(
        {
          conversationId: message.conversationId || activeConversationId,
          confirmationId: message.confirmationId || message.pendingActionId,
          confirmed,
        },
        role,
      );

      if (!isCurrentRequest(requestVersion)) return;

      updateMessage(message.id, {
        type: "text",
        needsConfirmation: false,
        pendingActionId: null,
        confirmationStatus:
          response.type === "error"
            ? "failed"
            : confirmed
              ? "confirmed"
              : "cancelled",
      });

      setMessages((previous) => [...previous, response]);

      await refreshConversations(requestVersion);
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Chatbot confirmation error:", error);

      updateMessage(message.id, {
        confirmationStatus: "pending",
      });

      setMessages((previous) => [
        ...previous,
        {
          id: `${Date.now()}-confirmation-error`,
          sender: "assistant",
          type: "error",
          content: error.message || "Unable to process this confirmation.",
          timestamp: new Date().toISOString(),
        },
      ]);
    } finally {
      if (isCurrentRequest(requestVersion)) {
        setIsLoading(false);
      }
    }
  };

  // Cancel a Recruitment pending action.
  const handleCancel = async (message) => {
    if (isLoading || !message) return;

    const requestVersion = requestVersionRef.current;

    // Employee / HR / Admin confirmation cards use the same
    // confirmation endpoint with confirmed=false.
    if (
      role !== "recruiter" &&
      (message.confirmationId || message.pendingActionId)
    ) {
      await resolveConfirmation(message, false);
      return;
    }

    if (!message.pendingActionId) return;

    setIsLoading(true);

    try {
      const result = await chatbotApi.cancelAction(
        message.pendingActionId,
        role,
      );

      if (!isCurrentRequest(requestVersion)) return;

      updateMessage(message.id, {
        type: "text",
        needsConfirmation: false,
        pendingActionId: null,
      });

      setMessages((previous) => [
        ...previous,
        {
          id: `${Date.now()}-cancel`,
          sender: "assistant",
          type: "text",
          content: result?.message || result?.text || "Action cancelled.",
          timestamp: new Date().toISOString(),
        },
      ]);

      await refreshConversations(requestVersion);
    } catch (error) {
      if (!isCurrentRequest(requestVersion)) return;

      console.error("Chatbot cancellation error:", error);

      setMessages((previous) => [
        ...previous,
        {
          id: `${Date.now()}-cancel-error`,
          sender: "assistant",
          type: "error",
          content: error.message || "Unable to cancel this action.",
          timestamp: new Date().toISOString(),
        },
      ]);
    } finally {
      if (isCurrentRequest(requestVersion)) {
        setIsLoading(false);
      }
    }
  };

  return (
    <>
      {isOpen && (
        <ChatWindow
          assistantName={assistantName}
          messages={messages}
          suggestions={suggestions}
          conversations={conversations}
          activeConversationId={activeConversationId}
          isLoading={isLoading}
          onClose={() => setIsOpen(false)}
          onSend={handleSendMessage}
          onClear={handleClearConversation}
          onNewChat={handleNewConversation}
          onSelectConversation={handleSelectConversation}
          onDeleteConversation={handleDeleteConversation}
          onConfirm={handleConfirm}
          onCancel={handleCancel}
        />
      )}

      {/* Floating chatbot button */}
      <button
        type="button"
        onClick={() => setIsOpen((previous) => !previous)}
        aria-label={`Open ${assistantName}`}
        title={assistantName}
        className="fixed bottom-5 right-5 z-[1001] flex h-14 w-14 items-center justify-center rounded-full bg-sky-600 text-white shadow-xl transition hover:scale-105 hover:bg-sky-700 focus:outline-none focus:ring-4 focus:ring-sky-200"
      >
        {isOpen ? <X size={25} /> : <MessageCircle size={25} />}
      </button>
    </>
  );
}

export default ChatWidget;
