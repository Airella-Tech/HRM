import { getRoleConfig } from "../utils/mockResponses";

const CHATBOT_API_URL =
  import.meta.env.VITE_CHATBOT_API_URL || "http://localhost:5009/api/chat";

// Get the authenticated user's JWT.
const getAuthHeaders = () => {
  const token = localStorage.getItem("token");

  return {
    "Content-Type": "application/json",
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
  };
};

// Normalize frontend role names into backend active-area values.
const normalizeActiveArea = (activeArea = "employee") => {
  const normalizedArea = String(activeArea).trim().toLowerCase();

  const allowedAreas = ["employee", "hr", "admin", "recruiter"];

  if (!allowedAreas.includes(normalizedArea)) {
    throw new Error("Invalid chatbot area.");
  }

  return normalizedArea.toUpperCase();
};

// Common API request function.
// Every request includes JWT authentication and X-Active-Area.
const request = async (endpoint, options = {}, activeArea = "employee") => {
  const verifiedArea = normalizeActiveArea(activeArea);

  const response = await fetch(`${CHATBOT_API_URL}${endpoint}`, {
    ...options,
    headers: {
      ...getAuthHeaders(),
      "X-Active-Area": verifiedArea,
      ...(options.headers || {}),
    },
  });

  if (!response.ok) {
    let message = "Something went wrong.";

    try {
      const errorData = await response.json();

      message =
        errorData.message || errorData.error || errorData.detail || message;
    } catch {
      message = response.statusText || message;
    }

    if (response.status === 401) {
      throw new Error("Your session has expired. Please log in again.");
    }

    if (response.status === 403) {
      throw new Error("You do not have permission to use this chatbot.");
    }

    if (response.status === 503) {
      throw new Error(
        message ||
          "The chatbot service is temporarily unavailable. Please try again later.",
      );
    }

    throw new Error(`${response.status}: ${message}`);
  }

  if (response.status === 204) {
    return null;
  }

  return response.json();
};

// Convert backend table data into the format ChatTable.jsx expects.
const mapTable = (table) => {
  if (!table) return null;

  const columns = (table.columns || []).map((column, index) => ({
    key: `column_${index}`,
    label: column,
  }));

  const rows = (table.rows || []).map((row, rowIndex) => {
    const mappedRow = { id: rowIndex };

    (row || []).forEach((value, index) => {
      mappedRow[`column_${index}`] = value;
    });

    return mappedRow;
  });

  return { columns, rows };
};

// Convert backend response types into existing frontend message types.
const mapMessage = (message) => {
  const backendType = String(message.type || "INFORMATION").toUpperCase();

  const typeMap = {
    INFORMATION: "text",
    CONFIRMATION: "confirmation",
    TABLE: "table",
    LINK: "link",
    ERROR: "error",
  };

  const mappedType = typeMap[backendType] || "text";

  const mappedMessage = {
    id: message.messageId || `${Date.now()}-${Math.random()}`,
    sender: String(message.sender || "ASSISTANT").toLowerCase(),
    type: mappedType,
    content: message.text || "",
    timestamp: message.timestamp || new Date().toISOString(),
    pendingActionId: message.pendingActionId || null,
    needsConfirmation: message.needsConfirmation || false,
  };

  if (mappedType === "table") {
    const table = mapTable(message.table);

    mappedMessage.columns = table?.columns || [];
    mappedMessage.rows = table?.rows || [];
    mappedMessage.title = message.text || "";
  }

  if (mappedType === "link" && message.link) {
    mappedMessage.label = message.link.label || "Open link";
    mappedMessage.url = message.link.path || "";
  }

  return mappedMessage;
};

// Convert backend conversation summaries into the frontend format.
const mapConversationSummary = (conversation) => ({
  id: conversation.conversationId,
  title: conversation.title || "New conversation",
  createdAt: conversation.createdAt,
  updatedAt: conversation.updatedAt,
});

// Create a role-specific welcome message.
const createWelcomeMessage = (role) => ({
  id: `welcome-${Date.now()}`,
  sender: "assistant",
  type: "text",
  content: getRoleConfig(role).welcome,
  timestamp: new Date().toISOString(),
});

export const chatbotApi = {
  // Load conversations belonging to the authenticated user
  // within the selected chatbot area.
  async getConversations(activeArea = "employee") {
    const data = await request("/history", {}, activeArea);

    return (Array.isArray(data) ? data : []).map(mapConversationSummary);
  },

  // Load one conversation from the selected chatbot area.
  async getConversation(conversationId, activeArea = "employee") {
    const data = await request(
      `/history/${encodeURIComponent(conversationId)}`,
      {},
      activeArea,
    );

    return {
      id: data.conversationId,
      title: data.title || "New conversation",
      createdAt: data.createdAt,
      updatedAt: data.updatedAt,
      messages: (data.messages || []).map(mapMessage),
    };
  },

  // Send a message in the selected chatbot area.
  // A null conversationId starts a new conversation.
  async sendMessage(message, conversationId = null, activeArea = "employee") {
    const data = await request(
      "/message",
      {
        method: "POST",
        body: JSON.stringify({
          conversationId,
          message,
        }),
      },
      activeArea,
    );

    return {
      ...mapMessage({
        ...data,
        sender: "ASSISTANT",
      }),
      conversationId: data.conversationId,
    };
  },

  // Delete a conversation from the selected chatbot area.
  async deleteConversation(conversationId, activeArea = "employee") {
    return request(
      `/history/${encodeURIComponent(conversationId)}`,
      {
        method: "DELETE",
      },
      activeArea,
    );
  },

  // Load starter suggestions for the selected chatbot area.
  async getSuggestions(activeArea = "employee") {
    const data = await request("/suggestions", {}, activeArea);

    return data?.suggestions || [];
  },

  // Keep the existing role-specific welcome message.
  async getWelcomeMessage(role = "employee") {
    return createWelcomeMessage(role).content;
  },

  // Confirm a pending action through the backend.
  async confirmAction(pendingActionId, activeArea = "recruiter") {
    if (!pendingActionId) {
      throw new Error("Pending action ID is required.");
    }

    return request(
      "/actions/confirm",
      {
        method: "POST",
        body: JSON.stringify({
          pendingActionId,
        }),
      },
      activeArea,
    );
  },

  // Cancel a pending action through the backend.
  async cancelAction(pendingActionId, activeArea = "recruiter") {
    if (!pendingActionId) {
      throw new Error("Pending action ID is required.");
    }

    return request(
      "/actions/cancel",
      {
        method: "POST",
        body: JSON.stringify({
          pendingActionId,
        }),
      },
      activeArea,
    );
  },
};

export default chatbotApi;
