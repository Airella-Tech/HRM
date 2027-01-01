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

const REQUEST_TIMEOUT_MS = 90000; // must be longer than the backend timeouts

// Common API request function.
// Every request includes JWT authentication and X-Active-Area.
const request = async (endpoint, options = {}, activeArea = "employee") => {
  const verifiedArea = normalizeActiveArea(activeArea);

  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), REQUEST_TIMEOUT_MS);

  let response;
  try {
    response = await fetch(`${CHATBOT_API_URL}${endpoint}`, {
      ...options,
      signal: controller.signal,
      headers: {
        ...getAuthHeaders(),
        "X-Active-Area": verifiedArea,
        ...(options.headers || {}),
      },
    });
  } catch (error) {
    if (error.name === "AbortError") {
      throw new Error(
        "The assistant is taking too long to answer. Please try again in a moment.",
      );
    }
    throw new Error(
      "Cannot reach the chatbot service. Please check your connection and try again.",
    );
  } finally {
    clearTimeout(timer);
  }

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

    if (response.status === 429) {
      throw new Error(
        "You are sending messages too quickly. Please wait a moment and try again.",
      );
    }

    if (response.status === 504) {
      throw new Error("The AI service timed out. Please try again.");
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


// Multipart request for document uploads.
// Do not set Content-Type: the browser adds the multipart boundary.
const requestForm = async (endpoint, formData, activeArea = "hr") => {
  const verifiedArea = normalizeActiveArea(activeArea);

  const response = await fetch(`${CHATBOT_API_URL}${endpoint}`, {
    method: "POST",
    headers: {
      ...(localStorage.getItem("token")
        ? { Authorization: `Bearer ${localStorage.getItem("token")}` }
        : {}),
      "X-Active-Area": verifiedArea,
    },
    body: formData,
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
      throw new Error("You do not have permission to manage documents.");
    }

    throw new Error(`${response.status}: ${message}`);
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
    sources: Array.isArray(message.sources) ? message.sources : [],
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

  // Any other reply (text, table) can also carry a link to an HRM page.
  if (mappedType !== "link" && message.link?.path) {
    mappedMessage.linkLabel = message.link.label || "Open page";
    mappedMessage.linkPath = message.link.path;
  }

  // A confirmation card can only be answered while the backend still holds
  // its pending action. The id is only sent with a live reply; messages
  // loaded from history have no id, so their buttons are not shown.
if (mappedType === "confirmation") {
  if (message.pendingActionId) {
    mappedMessage.pendingActionId = message.pendingActionId;
    mappedMessage.confirmationStatus = "pending";
  } else if (message.confirmationId) {
    mappedMessage.confirmationId = message.confirmationId;
    mappedMessage.confirmationStatus = "pending";
  } else {
    mappedMessage.confirmationStatus = "inactive";
  }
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


  // Confirm an action through the backend.
  async confirmAction(
    {
      pendingActionId = null,
      conversationId = null,
      confirmationId = null,
      confirmed = true,
    },
    activeArea = "employee"
  ) {
    // Recruitment pending-action confirmation.
    if (pendingActionId) {
      return request(
        "/actions/confirm",
        {
          method: "POST",
          body: JSON.stringify({ pendingActionId }),
        },
        activeArea
      );
    }

    // Employee, HR and Admin confirmation.
    if (confirmationId) {
      const data = await request(
        "/confirm",
        {
          method: "POST",
          body: JSON.stringify({
            conversationId,
            confirmationId,
            confirmed: Boolean(confirmed),
          }),
        },
        activeArea
      );

      return {
        ...mapMessage({
          ...data,
          sender: "ASSISTANT",
        }),
        conversationId: data.conversationId,
      };
    }

    throw new Error("Confirmation ID is required.");
  },


  // Upload a document.
  async uploadDocument(file, title = "", accessScope = "", activeArea = "hr") {
    const formData = new FormData();
    formData.append("file", file);

    if (title.trim()) formData.append("title", title.trim());
    if (accessScope) formData.append("accessScope", accessScope);

    return requestForm("/documents", formData, activeArea);
  },

  // List documents.
  async getDocuments(activeArea = "hr") {
    return request("/documents", {}, activeArea);
  },

  // Get document processing status.
  async getDocumentStatus(documentId, activeArea = "hr") {
    return request(`/documents/${encodeURIComponent(documentId)}`, {}, activeArea);
  },

  // Delete a document.
  async deleteDocument(documentId, activeArea = "hr") {
    return request(
      `/documents/${encodeURIComponent(documentId)}`,
      { method: "DELETE" },
      activeArea
    );
  },


  
  // Cancel a recruitment pending action.
  async cancelAction(pendingActionId, activeArea = "recruiter") {
    if (!pendingActionId) {
      throw new Error("Pending action ID is required.");
    }

    return request(
      "/actions/cancel",
      {
        method: "POST",
        body: JSON.stringify({ pendingActionId }),
      },
      activeArea
    );
  },
};

export default chatbotApi;



