
const ROLE_CONFIG = {
  employee: {
    welcome: "Hello! I'm your Employee Assistant. How can I help you today?",
    suggestions: [
      "Show my leave information",
      "How many leave days do I have?",
      "Show my profile",
      "Show leave policy",
    ],
  },

  hr: {
    welcome: "Hello! I'm your HR Assistant. How can I help you today?",
    suggestions: [
      "Show recruitment statistics",
      "List current vacancies",
      "Show pending applications",
      "Show interview schedule",
    ],
  },

  admin: {
    welcome: "Hello! I'm your Admin Assistant. How can I help you today?",
    suggestions: [
      "Show company statistics",
      "List pending companies",
      "Show system overview",
      "Show admin help",
    ],
  },

  recruiter: {
    welcome: "Hello! I'm your Recruitment Assistant. How can I help you today?",
    suggestions: [
      "List current vacancies",
      "Show application statistics",
      "Show my interviews",
      "Check offer status",
    ],
  },
};

export const getRoleConfig = (role = "employee") => {
  return ROLE_CONFIG[role] || ROLE_CONFIG.employee;
};

const createTextResponse = (content) => ({
  type: "text",
  content,
});

const createTableResponse = (title, columns, rows, note) => ({
  type: "table",
  title,
  columns,
  rows,
  note,
});

export const createMockResponse = (message, role = "employee") => {
  const query = message.toLowerCase().trim();

  // Empty message
  if (!query) {
    return createTextResponse("Please enter a message so I can help you.");
  }

  // Help
  if (query.includes("help") || query.includes("what can you do")) {
    return createTextResponse(
      `I'm your ${role} assistant. I can help with information available for your role. These responses use sample data in demo mode.`
    );
  }

  // Test error message component
  if (query.includes("test error") || query.includes("simulate error")) {
    return {
      type: "error",
      content: "This is a sample error message for testing the chatbot UI.",
    };
  }

  // Test link message component
  if (query.includes("policy link") || query.includes("open policy")) {
    return {
      type: "link",
      content: "You can use this sample link to view the HR policy page.",
      label: "View HR Policy",
      url: "https://www.ilo.org/",
    };
  }

  // Employee assistant responses
  if (role === "employee") {
    if (query.includes("leave") || query.includes("leave balance")) {
      return createTableResponse(
        "Sample Leave Information",
        [
          { key: "category", label: "Leave Type" },
          { key: "allocated", label: "Allocated" },
          { key: "used", label: "Used" },
          { key: "remaining", label: "Remaining" },
        ],
        [
          {
            category: "Annual Leave",
            allocated: 14,
            used: 5,
            remaining: 9,
          },
          {
            category: "Casual Leave",
            allocated: 7,
            used: 2,
            remaining: 5,
          },
          {
            category: "Medical Leave",
            allocated: 7,
            used: 1,
            remaining: 6,
          },
        ],
        "These are sample figures, not your actual leave balance."
      );
    }

    if (query.includes("profile")) {
      return createTextResponse(
        "Your employee profile information would be displayed here after connecting to the HRM backend."
      );
    }

    if (query.includes("policy")) {
      return createTextResponse(
        "The HR leave policy explains leave eligibility, leave types, application procedures and approval requirements. This is a sample explanation."
      );
    }

    if (
      query.includes("vacanc") ||
      query.includes("application") ||
      query.includes("interview") ||
      query.includes("offer") ||
      query.includes("company")
    ) {
      return createTextResponse(
        "Sorry, this information is not available through the Employee Assistant demo."
      );
    }

    return createTextResponse(
      "I can help you with leave information, your employee profile and HR policies. Try one of the suggested questions."
    );
  }

  // HR assistant responses
  if (role === "hr") {
    if (query.includes("statistic") || query.includes("application")) {
      return createTableResponse(
        "Sample Recruitment Statistics",
        [
          { key: "category", label: "Category" },
          { key: "count", label: "Count" },
        ],
        [
          { category: "Total Applications", count: 120 },
          { category: "Shortlisted", count: 35 },
          { category: "Pending Review", count: 45 },
          { category: "Rejected", count: 40 },
        ],
        "These are demonstration figures, not live HRM data."
      );
    }

    if (query.includes("vacanc")) {
      return createTableResponse(
        "Sample Job Vacancies",
        [
          { key: "title", label: "Position" },
          { key: "department", label: "Department" },
          { key: "status", label: "Status" },
        ],
        [
          {
            title: "Software Engineer",
            department: "IT",
            status: "Published",
          },
          {
            title: "HR Executive",
            department: "Human Resources",
            status: "Published",
          },
          {
            title: "QA Engineer",
            department: "IT",
            status: "Pending",
          },
        ],
        "These are sample vacancy records."
      );
    }

    if (query.includes("interview")) {
      return createTableResponse(
        "Sample Interview Schedule",
        [
          { key: "candidate", label: "Candidate" },
          { key: "position", label: "Position" },
          { key: "status", label: "Status" },
        ],
        [
          {
            candidate: "Candidate A",
            position: "Software Engineer",
            status: "Scheduled",
          },
          {
            candidate: "Candidate B",
            position: "QA Engineer",
            status: "Completed",
          },
        ],
        "This is sample interview information."
      );
    }

    if (query.includes("offer")) {
      return createTextResponse(
        "The HR team can review recruitment offer information. Live offer details will be available after backend integration."
      );
    }

    return createTextResponse(
      "I can help with recruitment statistics, vacancies, applications and interview information."
    );
  }

  // Admin assistant responses
  if (role === "admin") {
    if (query.includes("company") || query.includes("pending")) {
      return createTableResponse(
        "Sample Company Overview",
        [
          { key: "category", label: "Category" },
          { key: "count", label: "Count" },
        ],
        [
          { category: "Approved Companies", count: 8 },
          { category: "Pending Companies", count: 3 },
          { category: "Rejected Companies", count: 1 },
        ],
        "These are sample figures for demonstration."
      );
    }

    if (query.includes("system") || query.includes("overview")) {
      return createTableResponse(
        "Sample System Overview",
        [
          { key: "category", label: "Category" },
          { key: "status", label: "Status" },
        ],
        [
          { category: "User Management", status: "Available" },
          { category: "Company Management", status: "Available" },
          { category: "System Monitoring", status: "Demo only" },
        ],
        "This overview contains demonstration information."
      );
    }

    return createTextResponse(
      "I can help with company statistics, pending company registrations and system overview information."
    );
  }

  // Recruitment assistant responses
  if (role === "recruiter") {
    if (query.includes("vacanc")) {
      return createTableResponse(
        "Sample Job Vacancies",
        [
          { key: "title", label: "Position" },
          { key: "department", label: "Department" },
          { key: "status", label: "Status" },
        ],
        [
          {
            title: "Software Engineer",
            department: "IT",
            status: "Published",
          },
          {
            title: "HR Executive",
            department: "Human Resources",
            status: "Published",
          },
          {
            title: "QA Engineer",
            department: "IT",
            status: "Pending",
          },
        ],
        "These are sample vacancy records."
      );
    }

    if (query.includes("statistic") || query.includes("application")) {
      return createTableResponse(
        "Sample Application Statistics",
        [
          { key: "category", label: "Category" },
          { key: "count", label: "Count" },
        ],
        [
          { category: "Total Applications", count: 120 },
          { category: "Shortlisted", count: 35 },
          { category: "Pending Review", count: 45 },
          { category: "Rejected", count: 40 },
        ],
        "These are demonstration figures, not live HRM data."
      );
    }

    if (query.includes("interview")) {
      return createTableResponse(
        "Sample Interview Schedule",
        [
          { key: "candidate", label: "Candidate" },
          { key: "position", label: "Position" },
          { key: "status", label: "Status" },
        ],
        [
          {
            candidate: "Candidate A",
            position: "Software Engineer",
            status: "Scheduled",
          },
          {
            candidate: "Candidate B",
            position: "QA Engineer",
            status: "Completed",
          },
        ],
        "This is sample interview information."
      );
    }

    if (query.includes("offer")) {
      return createTableResponse(
        "Sample Job Offer Status",
        [
          { key: "candidate", label: "Candidate" },
          { key: "position", label: "Position" },
          { key: "status", label: "Offer Status" },
        ],
        [
          {
            candidate: "Candidate A",
            position: "Software Engineer",
            status: "Sent",
          },
          {
            candidate: "Candidate B",
            position: "QA Engineer",
            status: "Accepted",
          },
        ],
        "These are sample offer records."
      );
    }

    if (query.includes("create vacancy") || query.includes("schedule interview")) {
      return {
        type: "confirmation",
        content: "This is a demo action. Would you like to continue?",
        action: query.includes("create vacancy")
          ? "Create vacancy"
          : "Schedule interview",
      };
    }

    return createTextResponse(
      "I can help with job vacancies, application statistics, interview schedules and job offer status."
    );
  }

  return createTextResponse(
    "I'm currently running in demo mode. I received your message, but I don't have access to live HRM data yet."
  );
};

export default ROLE_CONFIG;
