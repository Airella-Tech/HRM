import RecruitmentModal, { ModalButton } from "./components/RecruitmentModal";
import React, {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
} from "react";
import { useLocation, useNavigate } from "react-router-dom";
import {
  CalendarDays,
  Clock3,
  Video,
  Plus,
  Search,
  MoreHorizontal,
  Pencil,
  Trash2,
  X,
  MapPin,
  CheckCircle2,
  CircleAlert,
  CalendarCheck,
  UserRound,
  Link as LinkIcon,
  ChevronLeft,
  ChevronRight,
  History,
  Mail,
  Users,
  List,
  CalendarRange,
  ExternalLink,
  RefreshCw,
  Check,
  Save,
} from "lucide-react";
import { PageLayout } from "../../components/PageLayout";
import StatCard, { StatCardGrid } from "../../components/StatCard";
import FilterBar from "./components/FilterBar";
import VacancyGroupCard from "./VacancyGroupCard";
import { recruitmentApi } from "../../services/api";
import { avatarColorClass } from "../../utils/avatarColor";
import ViewButton from "./components/ViewButton";

const ROUNDS = [
  "Technical Interview",
  "HR Interview",
  "Hiring Manager Interview",
  "Final Interview",
];

// Legacy workflow used when a vacancy has no interview template assigned.
const DEFAULT_ROUND_CONFIG = ROUNDS.map((roundName, index) => ({
  roundName,
  roundOrder: index + 1,
  durationMinutes: 60,
}));

const unwrapResponse = (response) =>
  response?.data?.data ?? response?.data ?? response;

const normalizeTemplateRounds = (response) => {
  const template = unwrapResponse(response);
  const source = Array.isArray(template?.rounds)
    ? template.rounds
    : Array.isArray(template?.data?.rounds)
      ? template.data.rounds
      : [];

  return source
    .map((round, index) => ({
      roundName: String(
        round?.roundName || round?.name || round?.title || "",
      ).trim(),
      roundOrder: Number(round?.roundOrder ?? round?.order ?? index + 1),
      durationMinutes: Number(
        round?.durationMinutes ?? round?.duration ?? 60,
      ),
      criteria: Array.isArray(round?.criteria) ? round.criteria : [],
    }))
    .filter(
      (round) =>
        round.roundName &&
        Number.isFinite(round.roundOrder) &&
        round.roundOrder > 0,
    )
    .sort((first, second) => first.roundOrder - second.roundOrder);
};

const STATUSES = ["Scheduled", "Pending", "Completed", "Cancelled"];

const blankForm = {
  applicationId: "",
  vacancyId: "",
  candidate: "",
  email: "",
  vacancy: "",
  round: ROUNDS[0],
  date: "",
  time: "",
  duration: "60",
  interviewers: [],
  interviewerIds: [],
  interviewType: "Online",
  meetingLink: "",
  location: "",
  physicalLocationId: "",
  notes: "",
};

const formatPhysicalLocation = (location = {}) =>
  [location.name, location.building, location.roomNumber]
    .filter(Boolean)
    .join(" - ");

const invitationStyle = {
  Sent: "bg-green-50 text-green-700 border-green-200",
  Failed: "bg-red-50 text-red-700 border-red-200",
  Pending: "bg-amber-50 text-amber-700 border-amber-200",
  "Not sent": "bg-slate-100 text-slate-600 border-slate-200",
};

const statusStyle = {
  Scheduled: "bg-primary-50 text-primary-700 border-primary-200",
  Completed: "bg-green-50 text-green-700 border-green-200",
  Pending: "bg-amber-50 text-amber-700 border-amber-200",
  Cancelled: "bg-red-50 text-red-700 border-red-200",
};

const dateKey = (date = new Date()) =>
  `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(date.getDate()).padStart(2, "0")}`;

const parseDate = (value) => {
  if (!value) return new Date(NaN);
  const [year, month, day] = value.split("-").map(Number);
  return new Date(year, month - 1, day);
};

const formatDate = (value) =>
  value
    ? parseDate(value).toLocaleDateString("en-US", {
        month: "short",
        day: "numeric",
        year: "numeric",
      })
    : "Not scheduled";

const formatTime = (value) => {
  if (!value) return "";
  const [hours, mins] = value.split(":").map(Number);
  const date = new Date();
  date.setHours(hours, mins, 0, 0);
  return date.toLocaleTimeString("en-US", {
    hour: "numeric",
    minute: "2-digit",
  });
};

const minutes = (value) => {
  if (!value) return 0;
  const [hours, mins] = value.split(":").map(Number);
  return hours * 60 + mins;
};

const initials = (name = "") =>
  name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0])
    .join("")
    .toUpperCase();

const getInterviewType = (item) =>
  item.interviewType || (item.meetingLink ? "Online" : "Physical");

const getStart = (item) => new Date(`${item.date}T${item.time}:00`);

const addDays = (date, amount) => {
  const next = new Date(date);
  next.setDate(next.getDate() + amount);
  return next;
};

const weekStart = (date) => {
  const result = new Date(date);
  const day = result.getDay();
  result.setDate(result.getDate() - (day === 0 ? 6 : day - 1));
  result.setHours(0, 0, 0, 0);
  return result;
};

const calendarDates = (date, view) => {
  if (view === "day") {
    return [new Date(date.getFullYear(), date.getMonth(), date.getDate())];
  }

  const start =
    view === "week"
      ? weekStart(date)
      : weekStart(new Date(date.getFullYear(), date.getMonth(), 1));

  return Array.from({ length: view === "week" ? 7 : 42 }, (_, index) =>
    addDays(start, index),
  );
};

const calendarHeading = (date, view) => {
  if (view === "day") {
    return date.toLocaleDateString("en-US", {
      weekday: "long",
      month: "long",
      day: "numeric",
      year: "numeric",
    });
  }

  if (view === "week") {
    const start = weekStart(date);
    const end = addDays(start, 6);
    return `${start.toLocaleDateString("en-US", {
      month: "short",
      day: "numeric",
    })} – ${end.toLocaleDateString("en-US", {
      month: "short",
      day: "numeric",
      year: "numeric",
    })}`;
  }

  return date.toLocaleDateString("en-US", {
    month: "long",
    year: "numeric",
  });
};

// Convert a value to a valid positive integer ID, or null.
// Never send tracking codes such as "APP-TRACKING-CODE" as Long IDs.
const toNumericIdOrNull = (value) => {
  if (value === null || value === undefined || String(value).trim() === "") {
    return null;
  }

  const number = Number(value);

  return Number.isSafeInteger(number) && number > 0 ? number : null;
};

const normalizePeople = (item = {}) => {
  if (Array.isArray(item.interviewers)) {
    return item.interviewers
      .map((person) =>
        typeof person === "string"
          ? person
          : person?.fullName || person?.name || person?.employeeName || "",
      )
      .filter(Boolean);
  }

  if (item.interviewerName) {
    return String(item.interviewerName)
      .split(",")
      .map((person) => person.trim())
      .filter(Boolean);
  }

  if (item.interviewer) return [item.interviewer];
  return [];
};

const normalizeInterviewerIds = (item = {}) => {
  const values = Array.isArray(item.interviewerIds)
    ? item.interviewerIds
    : Array.isArray(item.evaluatorIds)
      ? item.evaluatorIds
      : [];

  return values
    .map(toNumericIdOrNull)
    .filter((id) => id !== null)
    .map(String);
};

const normalizeEmployee = (employee) => {
  const id = employee?.id ?? employee?.userId ?? employee?.employeeId;

  const name =
    employee?.fullName ||
    employee?.name ||
    employee?.employeeName ||
    [employee?.firstName, employee?.lastName].filter(Boolean).join(" ");

  if (id === null || id === undefined || !name) return null;

  const recruitmentRoles = Array.isArray(employee?.recruitmentRoles)
    ? employee.recruitmentRoles
    : Array.isArray(employee?.assignedRecruitmentRoles)
      ? employee.assignedRecruitmentRoles
      : Array.isArray(employee?.recruitmentRoleAssignments)
        ? employee.recruitmentRoleAssignments
        : [];

  const hasInterviewerRole = recruitmentRoles.some((role) => {
    const roleName = String(
      role?.roleName || role?.name || role?.displayName || role?.title || "",
    )
      .trim()
      .toLowerCase();

    return (
      roleName === "interviewer" ||
      roleName === "interviewer / evaluator" ||
      roleName.includes("interviewer")
    );
  });

  return {
    id: String(id),
    name: String(name),
    email: employee?.email || employee?.workEmail || "",
    role:
      employee?.designation ||
      employee?.jobTitle ||
      employee?.position ||
      "Employee",
    status: employee?.status || employee?.employmentStatus || "Active",
    hasInterviewerRole,
  };
};

const fromApiInterview = (dto = {}) => {
  const round = dto.interviewRound || dto.round || ROUNDS[0];

  return {
    id: dto.id,
    applicationId:
      toNumericIdOrNull(dto.applicationId ?? dto.candidateId) ?? "",
    candidate: dto.candidateName || dto.candidate || "",
    email: dto.candidateEmail || dto.email || "",
    vacancy: dto.vacancyTitle || dto.vacancy || "",
    vacancyId: toNumericIdOrNull(dto.vacancyId) ?? "",
    round,
    stageOrder: Math.max(ROUNDS.indexOf(round) + 1, 1),
    templateVersionId: toNumericIdOrNull(dto.templateVersionId) ?? null,
    date: String(dto.interviewDate || dto.date || "").slice(0, 10),
    time: String(dto.interviewTime || dto.time || "").slice(0, 5),
    duration: String(dto.durationMinutes || dto.duration || 60),
    interviewers: normalizePeople(dto),
    interviewerIds: normalizeInterviewerIds(dto),
    interviewType:
      dto.interviewType || (dto.meetingLink ? "Online" : "Physical"),
    meetingLink: dto.meetingLink || "",
    location: dto.location || "",
    physicalLocationId:
      toNumericIdOrNull(dto.physicalLocationId) != null
        ? String(dto.physicalLocationId)
        : "",
    notes: dto.notes || "",
    status: dto.status || "Scheduled",
    invitationStatus: dto.invitationStatus || "Not sent",
  };
};

const toApiInterview = (item) => ({
  applicationId: toNumericIdOrNull(item.applicationId ?? item.candidateId),
  candidateName: item.candidate,
  candidateEmail: item.email,
  vacancyId: toNumericIdOrNull(item.vacancyId),
  vacancyTitle: item.vacancy,
  interviewRound: item.round,
  interviewDate: item.date,
  interviewTime: item.time,
  durationMinutes: Number(item.duration),
  interviewerName: (item.interviewers || []).join(", "),
  interviewerIds: (item.interviewerIds || [])
    .map(toNumericIdOrNull)
    .filter((id) => id !== null),
  interviewType: item.interviewType,
  meetingLink: item.interviewType === "Online" ? item.meetingLink : "",
  location: item.interviewType === "Physical" ? item.location : "",
  physicalLocationId:
    item.interviewType === "Physical"
      ? toNumericIdOrNull(item.physicalLocationId)
      : null,
  notes: item.notes || "",
});

const extractList = (response) => {
  if (Array.isArray(response)) return response;
  if (Array.isArray(response?.data)) return response.data;
  if (Array.isArray(response?.content)) return response.content;
  if (Array.isArray(response?.data?.content)) return response.data.content;
  if (Array.isArray(response?.interviews)) return response.interviews;
  if (Array.isArray(response?.employees)) return response.employees;
  if (Array.isArray(response?.users)) return response.users;
  if (Array.isArray(response?.data?.employees)) return response.data.employees;
  if (Array.isArray(response?.data?.users)) return response.data.users;
  return [];
};

const sameCandidate = (first, second) => {
  const firstApplicationId = first.applicationId ?? first.candidateId;
  const secondApplicationId = second.applicationId ?? second.candidateId;

  if (
    firstApplicationId != null &&
    secondApplicationId != null &&
    String(firstApplicationId) === String(secondApplicationId)
  ) {
    return true;
  }

  const firstEmail = (first.email || "").trim().toLowerCase();
  const secondEmail = (second.email || "").trim().toLowerCase();
  return firstEmail !== "" && firstEmail === secondEmail;
};

const overlaps = (first, second) => {
  if (
    String(first.id) === String(second.id) ||
    first.date !== second.date ||
    first.status === "Cancelled" ||
    second.status === "Cancelled" ||
    !first.date ||
    !first.time ||
    !second.time
  ) {
    return false;
  }

  const firstIds = normalizeInterviewerIds(first);
  const secondIds = normalizeInterviewerIds(second);

  const firstPeople = firstIds.length
    ? firstIds
    : normalizePeople(first).map((person) => person.trim().toLowerCase());

  const secondPeople = secondIds.length
    ? secondIds
    : normalizePeople(second).map((person) => person.trim().toLowerCase());

  if (!firstPeople.some((person) => secondPeople.includes(person))) {
    return false;
  }

  const firstStart = minutes(first.time);
  const secondStart = minutes(second.time);

  return (
    firstStart < secondStart + Number(second.duration || 60) &&
    secondStart < firstStart + Number(first.duration || 60)
  );
};

export default function RecruitmentInterviews() {
  const navigate = useNavigate();
  const location = useLocation();

  const [interviews, setInterviews] = useState([]);
  const [backendConnected, setBackendConnected] = useState(false);
  const [employees, setEmployees] = useState([]);
  const [employeesLoading, setEmployeesLoading] = useState(true);
  const [employeeLoadError, setEmployeeLoadError] = useState("");
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);

  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("All");
  const [roundFilter, setRoundFilter] = useState("All");
  const [mode, setMode] = useState("list");
  const [calendarView, setCalendarView] = useState("month");
  const [calendarDate, setCalendarDate] = useState(new Date());
  const [collapsedGroups, setCollapsedGroups] = useState({});

  const [modalOpen, setModalOpen] = useState(false);
  const [pickerOpen, setPickerOpen] = useState(false);
  const [candidateSearch, setCandidateSearch] = useState("");
  const [candidates, setCandidates] = useState([]);
  const [candidatesLoading, setCandidatesLoading] = useState(false);
  const [candidateLoadError, setCandidateLoadError] = useState("");
  const [editingId, setEditingId] = useState(null);
  const [selected, setSelected] = useState(null);
  const [detailsEditMode, setDetailsEditMode] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [interviewerPickerOpen, setInterviewerPickerOpen] = useState(false);
  const [interviewerSearch, setInterviewerSearch] = useState("");
  const interviewerPickerRef = useRef(null);
  const interviewerSearchRef = useRef(null);

  const [historyOpen, setHistoryOpen] = useState(false);
  const [historyFilter, setHistoryFilter] = useState("All");
  const [history, setHistory] = useState([]);

  const [form, setForm] = useState(blankForm);
  const [activeTemplateRounds, setActiveTemplateRounds] = useState([]);
  const [activeTemplateVersionId, setActiveTemplateVersionId] = useState(null);
  const [templateLoading, setTemplateLoading] = useState(false);
  const [templateError, setTemplateError] = useState("");
  const [formError, setFormError] = useState("");
  const [conflictError, setConflictError] = useState("");
  const [statusError, setStatusError] = useState("");
  const [notice, setNotice] = useState("");

  const [physicalLocations, setPhysicalLocations] = useState([]);
  const [physicalLocationsLoading, setPhysicalLocationsLoading] = useState(false);
  const [physicalLocationsError, setPhysicalLocationsError] = useState("");

  const today = dateKey();

  // Load the exact template version pinned to a vacancy. Never load the
  // template by templateId here, because that could return a newer version.
  const loadVacancyTemplateRounds = useCallback(async (vacancyId) => {
    const numericVacancyId = toNumericIdOrNull(vacancyId);

    if (
      !numericVacancyId ||
      typeof recruitmentApi.getVacancyInterviewTemplate !== "function" ||
      typeof recruitmentApi.getInterviewTemplateVersion !== "function"
    ) {
      setActiveTemplateRounds([]);
      setActiveTemplateVersionId(null);
      setTemplateError(
        numericVacancyId
          ? "Interview template version API is not configured. The default interview rounds will be used."
          : "",
      );
      return DEFAULT_ROUND_CONFIG;
    }

    setTemplateLoading(true);
    setTemplateError("");

    try {
      const assignmentResponse = await recruitmentApi.getVacancyInterviewTemplate(
        numericVacancyId,
      );
      const assignment = unwrapResponse(assignmentResponse);
      const versionId = toNumericIdOrNull(
        assignment?.templateVersionId ??
          assignment?.data?.templateVersionId ??
          assignment?.assignment?.templateVersionId,
      );

      if (!versionId) {
        setActiveTemplateRounds([]);
        setActiveTemplateVersionId(null);
        return DEFAULT_ROUND_CONFIG;
      }

      const versionResponse = await recruitmentApi.getInterviewTemplateVersion(
        versionId,
      );
      const rounds = normalizeTemplateRounds(versionResponse);

      if (!rounds.length) {
        setActiveTemplateRounds([]);
        setActiveTemplateVersionId(null);
        setTemplateError(
          "The assigned interview template has no valid rounds. The default interview rounds will be used.",
        );
        return DEFAULT_ROUND_CONFIG;
      }

      setActiveTemplateRounds(rounds);
      setActiveTemplateVersionId(versionId);
      return rounds;
    } catch (error) {
      console.error("Unable to load the vacancy interview template:", error);
      setActiveTemplateRounds([]);
      setActiveTemplateVersionId(null);
      setTemplateError(
        error?.message ||
          "Could not load the assigned interview template. The default interview rounds will be used.",
      );
      return DEFAULT_ROUND_CONFIG;
    } finally {
      setTemplateLoading(false);
    }
  }, []);

  const currentRoundConfig = useMemo(() => {
    const rounds = activeTemplateRounds.length
      ? activeTemplateRounds
      : DEFAULT_ROUND_CONFIG;
    return rounds;
  }, [activeTemplateRounds]);

  const roundOptions = useMemo(() => {
    const names = new Set(currentRoundConfig.map((round) => round.roundName));
    interviews.forEach((item) => {
      if (item.round) names.add(item.round);
    });
    return [...names];
  }, [currentRoundConfig, interviews]);

  const filteredInterviewers = useMemo(() => {
    const query = interviewerSearch.trim().toLowerCase();

    return employees.filter((employee) => {
      const status = String(employee.status || "Active").toLowerCase();
      const active = ![
        "inactive",
        "terminated",
        "disabled",
        "resigned",
        "deleted",
      ].includes(status);

      return (
        employee.hasInterviewerRole &&
        active &&
        [employee.name, employee.email, employee.role]
          .join(" ")
          .toLowerCase()
          .includes(query)
      );
    });
  }, [employees, interviewerSearch]);

  useEffect(() => {
    let cancelled = false;

    const loadInterviewers = async () => {
      setEmployeesLoading(true);
      setEmployeeLoadError("");

      try {
        const response = await recruitmentApi.getCompanyUsersWithRoles();
        const list = extractList(response)
          .map(normalizeEmployee)
          .filter((employee) => employee?.hasInterviewerRole);

        if (!cancelled) {
          setEmployees(list);

          if (list.length === 0) {
            setEmployeeLoadError(
              'No employees have the "Interviewer" recruitment role assigned. Assign the role in Roles & Permissions and refresh this page.',
            );
          }
        }
      } catch (error) {
        console.error("Unable to load assigned interviewers:", error);

        if (!cancelled) {
          setEmployees([]);
          setEmployeeLoadError(
            error?.message ||
              "Could not load employees with the Interviewer recruitment role. Check the role-assignment API and your permissions.",
          );
        }
      } finally {
        if (!cancelled) setEmployeesLoading(false);
      }
    };

    loadInterviewers();

    return () => {
      cancelled = true;
    };
  }, []);

  useEffect(() => {
    if (!interviewerPickerOpen) return undefined;

    const handleOutsideClick = (event) => {
      if (
        interviewerPickerRef.current &&
        !interviewerPickerRef.current.contains(event.target)
      ) {
        setInterviewerPickerOpen(false);
      }
    };

    const handleEscape = (event) => {
      if (event.key === "Escape") setInterviewerPickerOpen(false);
    };

    document.addEventListener("mousedown", handleOutsideClick);
    document.addEventListener("keydown", handleEscape);

    return () => {
      document.removeEventListener("mousedown", handleOutsideClick);
      document.removeEventListener("keydown", handleEscape);
    };
  }, [interviewerPickerOpen]);

  useEffect(() => {
    if (interviewerPickerOpen) interviewerSearchRef.current?.focus();
  }, [interviewerPickerOpen]);

  const loadInterviews = useCallback(async () => {
    setLoading(true);

    try {
      const response = await recruitmentApi.getInterviews();
      setInterviews(extractList(response).map(fromApiInterview));
      setBackendConnected(true);
      setNotice("");
    } catch (error) {
      console.error("Unable to load interviews from backend:", error);
      setInterviews([]);
      setBackendConnected(false);
      setNotice(
        error?.message ||
          "Could not load interview records from the backend. Check that the Recruitment backend is running on port 5008. No sample data is displayed.",
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadInterviews();
  }, [loadInterviews]);

  useEffect(() => {
    let cancelled = false;

    const loadPhysicalLocations = async () => {
      if (typeof recruitmentApi.getPhysicalLocations !== "function") {
        setPhysicalLocationsError(
          "Physical location API is not configured. Add getPhysicalLocations() in services/api.js.",
        );
        return;
      }

      setPhysicalLocationsLoading(true);
      setPhysicalLocationsError("");

      try {
        const response = await recruitmentApi.getPhysicalLocations("Active");
        const locations = extractList(response).filter(
          (location) =>
            String(location.status || "Active").toLowerCase() === "active",
        );

        if (!cancelled) setPhysicalLocations(locations);
      } catch (error) {
        console.error("Unable to load physical interview locations:", error);
        if (!cancelled) {
          setPhysicalLocations([]);
          setPhysicalLocationsError(
            error?.message || "Could not load physical interview locations.",
          );
        }
      } finally {
        if (!cancelled) setPhysicalLocationsLoading(false);
      }
    };

    loadPhysicalLocations();

    return () => {
      cancelled = true;
    };
  }, []);

  // Open the scheduling form when navigating from Shortlisted Candidates.
  // Supports both a blank schedule and a candidate-specific next-stage schedule.
  const shouldOpenScheduleForm = Boolean(
    location.state?.openScheduleForm || location.state?.openCreateForm,
  );

  const incomingCandidate =
    location.state?.candidate ?? location.state?.candidatePayload ?? null;

  useEffect(() => {
    if (!shouldOpenScheduleForm && !incomingCandidate) return;

    let cancelled = false;
    const initialCandidateForm = {
      ...blankForm,
      ...(incomingCandidate
        ? {
            applicationId:
              toNumericIdOrNull(
                incomingCandidate.applicationId ??
                  incomingCandidate.candidateId ??
                  incomingCandidate.id,
              ) ?? "",
            vacancyId: toNumericIdOrNull(incomingCandidate.vacancyId) ?? "",
            candidate:
              incomingCandidate.name || incomingCandidate.candidateName || "",
            email:
              incomingCandidate.email || incomingCandidate.candidateEmail || "",
            vacancy:
              incomingCandidate.vacancy || incomingCandidate.vacancyTitle || "",
            round: incomingCandidate.round || ROUNDS[0],
          }
        : {}),
    };

    setEditingId(null);
    setForm(initialCandidateForm);
    setActiveTemplateRounds([]);
    setActiveTemplateVersionId(null);
    setTemplateError("");
    setFormError("");
    setConflictError("");
    setStatusError("");
    setSelected(null);
    setInterviewerSearch("");
    setInterviewerPickerOpen(false);
    setModalOpen(true);

    const initializeTemplate = async () => {
      const rounds = await loadVacancyTemplateRounds(
        initialCandidateForm.vacancyId,
      );
      if (cancelled) return;

      const preferredRound = initialCandidateForm.round;
      const selectedRound = rounds.find(
        (round) => round.roundName === preferredRound,
      ) || rounds[0];

      setForm((current) => ({
        ...current,
        round: selectedRound?.roundName || ROUNDS[0],
        duration: String(selectedRound?.durationMinutes || 60),
      }));

      // Clear router state only after the vacancy template has been loaded.
      navigate(location.pathname, { replace: true, state: null });
    };

    initializeTemplate();

    return () => {
      cancelled = true;
    };
  }, [
    shouldOpenScheduleForm,
    incomingCandidate,
    location.pathname,
    navigate,
    loadVacancyTemplateRounds,
  ]);

  const addHistory = (item, action, description) => {
    setHistory((old) => [
      {
        id: `${Date.now()}-${Math.random()}`,
        interviewId: item.id,
        candidate: item.candidate,
        action,
        description,
        dateTime: new Date().toISOString(),
        actor: "Current recruiter",
      },
      ...old,
    ]);
  };

  const filtered = useMemo(
    () =>
      interviews
        .filter((item) => {
          const query = search.toLowerCase().trim();

          const searchable = [
            item.candidate,
            item.email,
            item.vacancy,
            normalizePeople(item).join(" "),
            item.round,
            item.location || "",
            getInterviewType(item),
            item.invitationStatus || "Not sent",
            item.status,
          ]
            .join(" ")
            .toLowerCase();

          return (
            searchable.includes(query) &&
            (statusFilter === "All" || item.status === statusFilter) &&
            (roundFilter === "All" || item.round === roundFilter)
          );
        })
        .sort((first, second) =>
          `${first.date}T${first.time}`.localeCompare(
            `${second.date}T${second.time}`,
          ),
        ),
    [interviews, search, statusFilter, roundFilter],
  );

  const vacancyGroups = useMemo(() => {
    const groups = new Map();

    filtered.forEach((item) => {
      const title = item.vacancy || "Vacancy not specified";
      const key = String(item.vacancyId || title);

      if (!groups.has(key)) {
        groups.set(key, {
          key,
          title,
          rows: [],
        });
      }

      groups.get(key).rows.push(item);
    });

    const now = new Date();
    const groupDate = (group) => {
      const upcoming = group.rows
        .map((item) => getStart(item))
        .filter((date) => !Number.isNaN(date.getTime()) && date >= now);

      return upcoming[0] || getStart(group.rows[0]);
    };

    return Array.from(groups.values()).sort(
      (first, second) => groupDate(first) - groupDate(second),
    );
  }, [filtered]);

  const expandAllGroups = () => setCollapsedGroups({});

  const collapseAllGroups = () => {
    setCollapsedGroups(
      Object.fromEntries(vacancyGroups.map((group) => [group.key, true])),
    );
  };

  const filteredCandidates = useMemo(() => {
    const query = candidateSearch.toLowerCase().trim();
    return candidates.filter((candidate) =>
      [
        candidate.name,
        candidate.email,
        candidate.vacancy,
        candidate.applicationStatus,
      ]
        .join(" ")
        .toLowerCase()
        .includes(query),
    );
  }, [candidates, candidateSearch]);

  useEffect(() => {
    let cancelled = false;
    const loadShortlistedCandidates = async () => {
      setCandidatesLoading(true);
      setCandidateLoadError("");
      try {
        // Use the general applications endpoint and filter backend records locally.
        // The old /applications/shortlisted URL is not mapped by the current backend.
        if (typeof recruitmentApi.getApplications !== "function") {
          throw new Error(
            "recruitmentApi.getApplications() is not configured in services/api.js. Add it using the existing backend applications endpoint.",
          );
        }
        const response = await recruitmentApi.getApplications();
        const list = extractList(response)
          .map((item) => {
            const candidate = item.candidate || {};
            return {
              id: item.applicationId ?? item.application_id ?? item.id ?? null,
              applicationId:
                item.applicationId ?? item.application_id ?? item.id ?? null,
              vacancyId:
                item.vacancyId ?? item.vacancy_id ?? item.vacancy?.id ?? null,
              name:
                item.candidateName ??
                item.candidate_name ??
                item.name ??
                item.fullName ??
                candidate.name ??
                candidate.fullName ??
                "",
              email:
                item.candidateEmail ??
                item.candidate_email ??
                item.email ??
                candidate.email ??
                "",
              vacancy:
                item.vacancyTitle ??
                item.vacancy_title ??
                item.jobTitle ??
                item.job_title ??
                item.vacancy?.title ??
                "",
              applicationStatus:
                item.applicationStatus ??
                item.application_status ??
                item.status ??
                "",
            };
          })
          .filter(
            (candidate) =>
              String(candidate.applicationStatus)
                .trim()
                .toLowerCase()
                .replace(/[_-]+/g, " ") === "shortlisted",
          );
        if (!cancelled) setCandidates(list);
      } catch (error) {
        console.error("Unable to load shortlisted candidates:", error);
        if (!cancelled) {
          setCandidates([]);
          setCandidateLoadError(
            error?.message ||
              "Could not load shortlisted candidates from the backend.",
          );
        }
      } finally {
        if (!cancelled) setCandidatesLoading(false);
      }
    };
    loadShortlistedCandidates();
    return () => {
      cancelled = true;
    };
  }, []);

  const dates = useMemo(
    () => calendarDates(calendarDate, calendarView),
    [calendarDate, calendarView],
  );

  const stats = {
    total: interviews.length,
    scheduled: interviews.filter((item) => item.status === "Scheduled").length,
    completed: interviews.filter((item) => item.status === "Completed").length,
    pending: interviews.filter((item) => item.status === "Pending").length,
  };

  const renderInterviewRow = (item) => {
    const online = getInterviewType(item) === "Online";

    return (
      <tr
        key={item.id}
        className="transition-colors duration-150 hover:bg-slate-50/80"
      >
        <td className="whitespace-nowrap px-3 py-3.5">
          <div className="flex items-center gap-3">
            <div
              className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr ${avatarColorClass(item.candidate || item.id)} text-xs font-bold text-white shadow-sm`}
            >
              {initials(item.candidate)}
            </div>
            <div>
              <p className="font-semibold text-slate-900">{item.candidate}</p>
              <p className="mt-1 text-xs text-slate-500">{item.email}</p>
            </div>
          </div>
        </td>
        <td className="whitespace-nowrap px-3 py-3.5">
          <span className="inline-flex rounded-md bg-primary-50 px-2 py-1 text-xs text-primary-700">
            {item.round}
          </span>
        </td>
        <td className="whitespace-nowrap px-3 py-3.5">
          <p className="whitespace-nowrap text-sm font-medium">
            {formatDate(item.date)}
          </p>
          <p className="mt-1 text-xs text-slate-500">
            {formatTime(item.time)} · {item.duration} min
          </p>
        </td>
        <td className="max-w-64 px-3 py-3.5">
          <div className="flex items-start gap-2 text-sm text-slate-700">
            <Users size={16} className="mt-0.5 shrink-0 text-slate-400" />
            <span>{normalizePeople(item).join(", ")}</span>
          </div>
        </td>
        <td className="px-3 py-3.5">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${
              online
                ? "bg-primary-50 text-primary-700"
                : "bg-slate-100 text-slate-700"
            }`}
          >
            {online ? <Video size={14} /> : <MapPin size={14} />}
            {getInterviewType(item)}
          </span>
          {online && item.meetingLink ? (
            <a
              href={item.meetingLink}
              target="_blank"
              rel="noreferrer"
              className="mt-2 flex max-w-40 items-center gap-1 break-words text-xs text-primary-600"
            >
              <LinkIcon size={13} /> Open meeting link
            </a>
          ) : (
            <p className="mt-2 max-w-40 text-xs text-slate-500">
              {item.location || "Not provided"}
            </p>
          )}
        </td>
        <td className="whitespace-nowrap px-3 py-3.5">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${
              invitationStyle[item.invitationStatus || "Not sent"] ||
              invitationStyle["Not sent"]
            }`}
          >
            <span className="h-1.5 w-1.5 rounded-full bg-current" />
            {item.invitationStatus || "Not sent"}
          </span>
        </td>
        <td className="whitespace-nowrap px-3 py-3.5">
          <span
            className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${
              statusStyle[item.status] ||
              "bg-slate-100 text-slate-600 border-slate-200"
            }`}
          >
            <span className="h-1.5 w-1.5 rounded-full bg-current" />
            {item.status}
          </span>
        </td>
        <td className="min-w-[180px] whitespace-nowrap px-3 py-3.5">
          <div className="flex items-center gap-1">
            <ViewButton
              title="View details"
              aria-label={`View details for ${item.candidate}`}
              onClick={() => {
                setSelected(item);
                setDetailsEditMode(false);
                setEditingId(null);
                setStatusError("");
                setFormError("");
                setConflictError("");
              }}
            />
            <button
              type="button"
              onClick={() => openEdit(item)}
              title="Edit / Reschedule"
              aria-label={`Edit or reschedule interview for ${item.candidate}`}
              className="rounded-xl bg-slate-100 p-2 text-slate-700 hover:bg-slate-200"
            >
              <Pencil size={17} />
            </button>
            <button
              type="button"
              onClick={() => setDeleteTarget(item)}
              title="Delete"
              aria-label={`Delete interview for ${item.candidate}`}
              className="rounded-xl bg-slate-100 p-2 text-slate-700 hover:bg-slate-200"
            >
              <Trash2 size={17} />
            </button>
          </div>
        </td>
      </tr>
    );
  };

  const openCreate = (date = "") => {
    setEditingId(null);
    setActiveTemplateRounds([]);
    setActiveTemplateVersionId(null);
    setTemplateError("");
    setForm({ ...blankForm, date });
    setFormError("");
    setConflictError("");
    setSelected(null);
    setInterviewerSearch("");
    setInterviewerPickerOpen(false);
    setModalOpen(true);
  };

  const openEdit = (item) => {
    if (item?.id == null) {
      setNotice("Cannot edit this interview because its ID is missing.");
      return;
    }

    const people = normalizePeople(item);
    const existingIds = normalizeInterviewerIds(item);
    const matchedPhysicalLocation = physicalLocations.find(
      (location) =>
        formatPhysicalLocation(location) === (item.location || ""),
    );
    const existingPhysicalLocationId =
      toNumericIdOrNull(item.physicalLocationId) ??
      toNumericIdOrNull(matchedPhysicalLocation?.id);

    setForm({
      ...blankForm,
      applicationId:
        toNumericIdOrNull(item.applicationId ?? item.candidateId) ?? "",
      vacancyId: toNumericIdOrNull(item.vacancyId) ?? "",
      candidate: item.candidate || "",
      email: item.email || "",
      vacancy: item.vacancy || "",
      round: item.round || ROUNDS[0],
      date: item.date || "",
      time: item.time || "",
      duration: String(item.duration || "60"),
      interviewers: people,
      interviewerIds: existingIds.length
        ? existingIds
        : people
            .map(
              (name) =>
                employees.find(
                  (employee) =>
                    employee.name.toLowerCase() === name.toLowerCase(),
                )?.id,
            )
            .filter(Boolean),
      interviewType: getInterviewType(item),
      meetingLink: item.meetingLink || "",
      location: item.location || "",
      physicalLocationId: existingPhysicalLocationId
        ? String(existingPhysicalLocationId)
        : "",
      notes: item.notes || "",
    });

    setSelected({ ...item });
    setEditingId(item.id);
    setDetailsEditMode(true);
    setFormError("");
    setConflictError("");
    setStatusError("");
    setNotice("");
    setInterviewerSearch("");
    setInterviewerPickerOpen(false);

    // Editing always happens in Interview Details, never in the schedule modal.
    setModalOpen(false);
    setActiveTemplateRounds([]);
    setActiveTemplateVersionId(null);
    setTemplateError("");

    loadVacancyTemplateRounds(item.vacancyId).then((rounds) => {
      const existingRound = rounds.find(
        (round) => round.roundName === (item.round || ROUNDS[0]),
      );
      if (existingRound) {
        setForm((current) => ({
          ...current,
          duration: String(item.duration || existingRound.durationMinutes || 60),
        }));
      }
    });
  };

  const closeForm = () => {
    setModalOpen(false);
    setEditingId(null);
    setForm({ ...blankForm });
    setActiveTemplateRounds([]);
    setActiveTemplateVersionId(null);
    setTemplateError("");
    setFormError("");
    setConflictError("");
    setInterviewerSearch("");
    setInterviewerPickerOpen(false);
  };

  const changeForm = (event) => {
    const { name, value } = event.target;

    if (name === "interviewType") {
      setForm((old) => ({
        ...old,
        interviewType: value,
        meetingLink: "",
        location: "",
        physicalLocationId: "",
      }));
    } else if (name === "round") {
      const selectedRound = currentRoundConfig.find(
        (round) => round.roundName === value,
      );
      setForm((old) => ({
        ...old,
        round: value,
        duration: selectedRound?.durationMinutes
          ? String(selectedRound.durationMinutes)
          : old.duration,
      }));
    } else {
      setForm((old) => ({ ...old, [name]: value }));
    }

    setConflictError("");
    setFormError("");
  };

  const toggleInterviewer = (employee) => {
    const id = String(employee.id);
    const name = employee.name;

    setForm((old) => {
      const alreadySelected = old.interviewerIds.some(
        (selectedId) => String(selectedId) === id,
      );

      return {
        ...old,
        interviewers: alreadySelected
          ? old.interviewers.filter((person) => person !== name)
          : [...old.interviewers.filter((person) => person !== name), name],
        interviewerIds: alreadySelected
          ? old.interviewerIds.filter((selectedId) => String(selectedId) !== id)
          : [
              ...old.interviewerIds.filter(
                (selectedId) => String(selectedId) !== id,
              ),
              id,
            ],
      };
    });

    setConflictError("");
    setFormError("");
  };

  const removeInterviewer = (person) => {
    const employee = employees.find((entry) => entry.name === person);

    setForm((old) => ({
      ...old,
      interviewers: old.interviewers.filter((name) => name !== person),
      interviewerIds: employee
        ? old.interviewerIds.filter((id) => String(id) !== String(employee.id))
        : old.interviewerIds,
    }));

    setConflictError("");
    setFormError("");
  };

  const clearInterviewers = () => {
    setForm((old) => ({ ...old, interviewers: [], interviewerIds: [] }));
    setConflictError("");
    setFormError("");
  };

  const validateWorkflow = (item) => {
    const orderedRounds = currentRoundConfig;
    const currentIndex = orderedRounds.findIndex(
      (round) => round.roundName === item.round,
    );
    if (currentIndex <= 0) return "";

    const previousRound = orderedRounds[currentIndex - 1].roundName;

    const previousInterview = interviews.find(
      (other) =>
        String(other.id) !== String(editingId) &&
        sameCandidate(item, other) &&
        ((other.vacancyId != null &&
          item.vacancyId != null &&
          String(other.vacancyId) === String(item.vacancyId)) ||
          (other.vacancy || "").trim().toLowerCase() ===
            (item.vacancy || "").trim().toLowerCase()) &&
        other.round === previousRound &&
        other.status !== "Cancelled",
    );

    if (!previousInterview) {
      return `Schedule and complete the ${previousRound} before scheduling the ${item.round}.`;
    }

    if (previousInterview.status !== "Completed") {
      return `The ${previousRound} must be marked Completed before scheduling the ${item.round}.`;
    }

    // If the backend exposes evaluation details, require a submitted passing recommendation.
    const evaluationStatus = String(
      previousInterview.evaluationStatus ??
        previousInterview.evaluation?.status ??
        "",
    ).toUpperCase();
    const recommendation = String(
      previousInterview.recommendation ??
        previousInterview.evaluation?.recommendation ??
        "",
    ).toUpperCase();
    if (
      evaluationStatus &&
      !["SUBMITTED", "SUBMIT", "COMPLETED"].includes(evaluationStatus)
    ) {
      return `Submit the ${previousRound} evaluation before scheduling the ${item.round}.`;
    }
    if (recommendation && !["HIRE", "STRONG_HIRE"].includes(recommendation)) {
      return `The ${previousRound} evaluation must recommend HIRE or STRONG_HIRE before scheduling the ${item.round}.`;
    }

    return "";
  };

  const submit = async (event) => {
    event.preventDefault();
    if (templateLoading) {
      setFormError("Please wait while the assigned interview template is loading.");
      return;
    }
    setFormError("");
    setConflictError("");
    setNotice("");

    if (
      !form.candidate.trim() ||
      !form.email.trim() ||
      !form.vacancy.trim() ||
      !form.date ||
      !form.time ||
      form.interviewers.length === 0
    ) {
      setFormError(
        "Complete all required fields and assign at least one interviewer.",
      );
      return;
    }

    if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      setFormError("Enter a valid candidate email address.");
      return;
    }

    const scheduledAt = new Date(`${form.date}T${form.time}:00`);

    if (Number.isNaN(scheduledAt.getTime())) {
      setFormError("Enter a valid date and time.");
      return;
    }

    if (scheduledAt.getTime() < Date.now()) {
      setFormError("Choose a future interview date and time.");
      return;
    }

    if (
      !Number.isFinite(Number(form.duration)) ||
      Number(form.duration) <= 0 ||
      Number(form.duration) > 480
    ) {
      setFormError("Interview duration must be between 1 and 480 minutes.");
      return;
    }

    if (!currentRoundConfig.some((round) => round.roundName === form.round)) {
      setFormError("Choose a valid interview stage from the assigned vacancy template.");
      return;
    }

    if (form.interviewType === "Online") {
      try {
        const url = new URL(form.meetingLink.trim());

        if (!["http:", "https:"].includes(url.protocol)) {
          throw new Error("Invalid URL protocol");
        }
      } catch {
        setFormError(
          "Enter a valid meeting URL starting with http:// or https://.",
        );
        return;
      }
    }

    if (
      form.interviewType === "Physical" &&
      !toNumericIdOrNull(form.physicalLocationId)
    ) {
      setFormError("Select an active physical interview room.");
      return;
    }

    if (backendConnected && form.interviewerIds.length === 0) {
      setFormError(
        "Select at least one employee with a numeric ID. Backend interviewer assignments require employee IDs.",
      );
      return;
    }

    const oldItem = interviews.find(
      (item) => String(item.id) === String(editingId),
    );

    if (!toNumericIdOrNull(form.applicationId)) {
      setFormError(
        "The selected application has no valid ID. Please select the candidate again from the shortlisted applications.",
      );
      return;
    }

    const selectedPhysicalLocation =
      form.interviewType === "Physical"
        ? physicalLocations.find(
            (location) =>
              String(location.id) === String(form.physicalLocationId),
          )
        : null;

    const item = {
      ...(oldItem || {}),
      ...form,
      id: editingId ?? null,
      candidate: form.candidate.trim(),
      email: form.email.trim(),
      vacancy: form.vacancy.trim(),
      applicationId: toNumericIdOrNull(form.applicationId) ?? "",
      vacancyId: toNumericIdOrNull(form.vacancyId) ?? "",
      interviewers: [...form.interviewers],
      interviewerIds: [...form.interviewerIds],
      duration: String(form.duration),
      stageOrder:
        currentRoundConfig.find((round) => round.roundName === form.round)
          ?.roundOrder || 1,
      templateVersionId: activeTemplateVersionId,
      meetingLink:
        form.interviewType === "Online" ? form.meetingLink.trim() : "",
      location:
        form.interviewType === "Physical"
          ? formatPhysicalLocation(selectedPhysicalLocation) ||
            form.location.trim()
          : "",
      physicalLocationId:
        form.interviewType === "Physical"
          ? String(form.physicalLocationId)
          : "",
      status: oldItem?.status || "Scheduled",
      invitationStatus: oldItem?.invitationStatus || "Not sent",
    };

    const workflowError = validateWorkflow(item);

    if (workflowError) {
      setFormError(workflowError);
      return;
    }

    const conflict = interviews.find((other) => overlaps(item, other));

    if (conflict) {
      const shared = normalizePeople(item).filter((person) =>
        normalizePeople(conflict).some(
          (otherPerson) => otherPerson.toLowerCase() === person.toLowerCase(),
        ),
      );

      setConflictError(
        `Scheduling conflict: ${shared.join(", ")} ${
          shared.length === 1 ? "is" : "are"
        } already assigned to ${conflict.candidate} on ${formatDate(
          conflict.date,
        )} from ${formatTime(conflict.time)} for ${
          conflict.duration
        } minutes. Choose another time or interviewer.`,
      );
      return;
    }

    if (!backendConnected) {
      setFormError(
        "The backend is not connected. Interview changes cannot be saved. Please restore the backend connection and try again.",
      );
      return;
    }

    setSaving(true);

    try {
      let savedItem = item;

      {
        const payload = toApiInterview(item);

        let response;
        if (editingId !== null) {
          response = await recruitmentApi.updateInterview(editingId, payload);
        } else {
          response = await recruitmentApi.createInterview(payload);
        }

        // The API may return an ApiResponse wrapper rather than the interview
        // DTO directly. Unwrap it before mapping the saved interview.
        const dto = response?.data?.data ?? response?.data ?? response;
        const responseHasInterview =
          dto && typeof dto === "object" && dto.id != null;

        // Start with the submitted item so response wrappers or DTOs that omit
        // optional fields cannot clear existing interview details.
        savedItem = {
          ...item,
          ...(responseHasInterview ? fromApiInterview(dto) : {}),
          id: responseHasInterview ? dto.id : (editingId ?? item.id),
        };

        // Keep the selected UI assignments if the response DTO omits them.
        if (!normalizePeople(savedItem).length) {
          savedItem.interviewers = item.interviewers;
        }

        if (!normalizeInterviewerIds(savedItem).length) {
          savedItem.interviewerIds = item.interviewerIds;
        }

        savedItem.status = savedItem.status || item.status;
        savedItem.invitationStatus =
          savedItem.invitationStatus || item.invitationStatus;
      }

      if (editingId !== null) {
        setInterviews((old) =>
          old.map((existing) =>
            String(existing.id) === String(editingId) ? savedItem : existing,
          ),
        );

        const rescheduled =
          oldItem?.date !== savedItem.date ||
          oldItem?.time !== savedItem.time ||
          JSON.stringify(normalizePeople(oldItem || {})) !==
            JSON.stringify(normalizePeople(savedItem));

        addHistory(
          savedItem,
          rescheduled ? "Rescheduled" : "Updated",
          rescheduled
            ? `Interview rescheduled to ${formatDate(
                savedItem.date,
              )} at ${formatTime(savedItem.time)}. Interviewers: ${normalizePeople(
                savedItem,
              ).join(", ")}.`
            : "Interview details were updated.",
        );
      } else {
        setInterviews((old) => [...old, savedItem]);

        addHistory(
          savedItem,
          "Scheduled",
          `${savedItem.round} scheduled for ${formatDate(
            savedItem.date,
          )} at ${formatTime(savedItem.time)} with ${normalizePeople(
            savedItem,
          ).join(", ")}.`,
        );
      }

      if (editingId != null) {
        // Save the changes and close the edit/details panel. Do not return
        // to the read-only Interview Details view or open the schedule modal.
        setSelected(null);
        setDetailsEditMode(false);
        setNotice("Interview details updated successfully.");

        setEditingId(null);
        setModalOpen(false);
        setForm({ ...blankForm });
        setFormError("");
        setConflictError("");
        setStatusError("");
        setInterviewerSearch("");
        setInterviewerPickerOpen(false);
      } else {
        // Only creating a new interview closes the scheduling form.
        setNotice("Interview scheduled successfully.");
        closeForm();
      }

    } catch (error) {
      console.error("Unable to save interview:", error);

      const message =
        error?.response?.data?.message ||
        error?.response?.data?.error ||
        error?.message ||
        "Could not save the interview. Please try again.";

      const lowerMessage = message.toLowerCase();

      const isConflict =
        lowerMessage.includes("approved leave") ||
        lowerMessage.includes("conflict") ||
        lowerMessage.includes("already assigned") ||
        lowerMessage.includes("unavailable interviewer") ||
        lowerMessage.startsWith("409:");

      if (isConflict) {
        setFormError("");
        setConflictError(message.replace(/^\d+:\s*/, ""));
      } else {
        setConflictError("");
        setFormError(message);
      }
    } finally {
      setSaving(false);
    }

  };

  const updateStatus = async (id, status) => {
    const item = interviews.find(
      (interview) => String(interview.id) === String(id),
    );

    if (!item) return;
    if (status === item.status) {
      setStatusError("");
      return;
    }

    if (status === "Completed" && getStart(item).getTime() > Date.now()) {
      setStatusError(
        "You cannot mark this interview as Completed before its scheduled date and time.",
      );
      return;
    }

    if (status === "Completed") {
      const orderedRounds = await loadVacancyTemplateRounds(item.vacancyId);
      const previousIndex = orderedRounds.findIndex(
        (round) => round.roundName === item.round,
      );
      if (previousIndex > 0) {
        const previousRound = orderedRounds[previousIndex - 1].roundName;
        const previousInterview = interviews.find(
          (other) =>
            String(other.id) !== String(item.id) &&
            sameCandidate(item, other) &&
            (other.vacancy || "").trim().toLowerCase() ===
              (item.vacancy || "").trim().toLowerCase() &&
            other.round === previousRound &&
            other.status !== "Cancelled",
        );
        if (!previousInterview || previousInterview.status !== "Completed") {
          setStatusError(
            `Complete the ${previousRound} before completing the ${item.round}.`,
          );
          return;
        }
      }
    }

    try {
      // Use the dedicated PATCH endpoint so changing status cannot overwrite
      // candidate, vacancy, date, interviewer, or other interview details.
      const response = await recruitmentApi.updateInterviewStatus(id, status);
      const dto = response?.data?.data ?? response?.data ?? response;
      const mapped =
        dto && typeof dto === "object" && dto.id != null
          ? fromApiInterview(dto)
          : {};

      // Merge the server result with the existing item to preserve fields that
      // may not be included in the status endpoint's response.
      const updated = {
        ...item,
        ...mapped,
        id: item.id,
        status: mapped.status || dto?.status || status,
      };

      setInterviews((current) =>
        current.map((interview) =>
          String(interview.id) === String(id)
            ? { ...interview, ...updated }
            : interview,
        ),
      );
      setSelected((current) =>
        current && String(current.id) === String(id)
          ? { ...current, ...updated }
          : current,
      );
      setStatusError("");
      setNotice("Interview status updated successfully.");
      addHistory(
        updated,
        status === "Cancelled" ? "Cancelled" : "Status changed",
        `Interview status changed from ${item.status} to ${updated.status}.`,
      );
    } catch (error) {
      console.error("Unable to update interview status:", error);
      setStatusError(
        error?.message ||
          "Could not update interview status on the backend. Please try again.",
      );
    }
  };

  const confirmDelete = async () => {
    if (!deleteTarget) return;
    try {
      if (!backendConnected || deleteTarget.id == null) {
        throw new Error(
          "The backend is not connected or this interview has no backend ID. Nothing was deleted.",
        );
      }
      await recruitmentApi.deleteInterview(deleteTarget.id);
      addHistory(
        deleteTarget,
        "Deleted",
        "Interview was deleted from the backend.",
      );
      setInterviews((old) =>
        old.filter((item) => String(item.id) !== String(deleteTarget.id)),
      );
      setSelected(null);
      setDeleteTarget(null);
      setNotice("Interview deleted from the backend.");
    } catch (error) {
      console.error("Unable to delete interview:", error);
      setNotice(
        error?.response?.data?.message ||
          error?.message ||
          "Could not delete the interview from the backend.",
      );
    }
  };

  const moveCalendar = (direction) => {
    setCalendarDate((old) => {
      const next = new Date(old);

      if (calendarView === "day") {
        next.setDate(next.getDate() + direction);
      } else if (calendarView === "week") {
        next.setDate(next.getDate() + direction * 7);
      } else {
        next.setMonth(next.getMonth() + direction);
      }

      return next;
    });
  };

  const statCards = [
    {
      label: "Total Interviews",
      value: stats.total,
      caption: "All scheduled interviews",
      icon: CalendarDays,
      tone: "primary",
    },
    {
      label: "Scheduled",
      value: stats.scheduled,
      caption: "Upcoming interviews",
      icon: CalendarCheck,
      tone: "primary",
    },
    {
      label: "Completed",
      value: stats.completed,
      caption: "Finished interviews",
      icon: CheckCircle2,
      tone: "green",
    },
    {
      label: "Pending",
      value: stats.pending,
      caption: "Awaiting completion",
      icon: Clock3,
      tone: "amber",
    },
  ];

  return (
    <PageLayout
      role="recruiter"
      activePage="Interviews"
      title="Interview Scheduling"
      subtitle="Schedule, track, and manage candidate interviews"
      actions={
        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={loadInterviews}
            disabled={loading}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-700 text-sm font-semibold hover:bg-slate-50 disabled:opacity-60"
          >
            <RefreshCw size={16} className={loading ? "animate-spin" : ""} />
            Refresh
          </button>
          <button
            onClick={() => navigate("/recruiter/interview-emails")}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-700 text-sm font-semibold hover:bg-slate-50"
          >
            <Mail size={16} />
            Interview Emails
          </button>
          <button
            onClick={() => navigate("/recruitment/shortlisted-candidates")}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-primary-600 hover:bg-primary-700 text-white text-sm font-semibold shadow-sm"
          >
            <CalendarCheck size={16} />
            Schedule Interview
          </button>
        </div>
      }
    >
      <div className="space-y-6 max-w-7xl mx-auto">
        {notice && (
          <div
            role="status"
            className="flex items-start justify-between gap-3 rounded-xl border border-primary-200 bg-primary-50 px-4 py-3 text-sm font-medium text-primary-800"
          >
            <span>{notice}</span>
            <button onClick={() => setNotice("")} aria-label="Dismiss notice">
              <X size={16} />
            </button>
          </div>
        )}

        {loading && (
          <div className="text-sm text-slate-500">Loading interviews...</div>
        )}
        {!loading && !backendConnected && (
          <div
            role="alert"
            className="px-4 py-3 rounded-xl bg-red-50 border border-red-200 text-red-700 text-sm font-medium"
          >
            Backend unavailable — no sample data shown
          </div>
        )}

        <div>
          <StatCardGrid>
            {statCards.map((card) => (
              <StatCard key={card.label} {...card} />
            ))}
          </StatCardGrid>
        </div>

        <div className="space-y-6">
          {mode === "calendar" && (
            <div className="bg-white rounded-xl border border-slate-200 shadow-sm p-4 sm:p-6">
              <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
                <div className="flex flex-wrap items-center gap-2">
                  <button
                    onClick={() => moveCalendar(-1)}
                    aria-label="Previous period"
                    className="rounded-lg border p-2.5"
                  >
                    <ChevronLeft size={18} />
                  </button>
                  <button
                    onClick={() => setCalendarDate(new Date())}
                    className="rounded-lg border px-4 py-2.5 text-sm font-semibold"
                  >
                    Today
                  </button>
                  <button
                    onClick={() => moveCalendar(1)}
                    aria-label="Next period"
                    className="rounded-lg border p-2.5"
                  >
                    <ChevronRight size={18} />
                  </button>
                  <h3 className="font-bold text-slate-800">
                    {calendarHeading(calendarDate, calendarView)}
                  </h3>
                </div>
                <div className="flex flex-wrap gap-2">
                  <button
                    onClick={() => setMode("list")}
                    className={`inline-flex items-center gap-2 rounded-xl border px-4 py-2.5 text-sm font-semibold ${mode === "list" ? "border-primary-600 bg-primary-50 text-primary-700" : "border-slate-200 text-slate-600"}`}
                  >
                    <List size={17} /> List
                  </button>
                  <button
                    onClick={() => setMode("calendar")}
                    className={`inline-flex items-center gap-2 rounded-xl border px-4 py-2.5 text-sm font-semibold ${mode === "calendar" ? "border-primary-600 bg-primary-50 text-primary-700" : "border-slate-200 text-slate-600"}`}
                  >
                    <CalendarRange size={17} /> Calendar
                  </button>
                  {["day", "week", "month"].map((view) => (
                    <button
                      key={view}
                      onClick={() => setCalendarView(view)}
                      className={`rounded-lg border px-4 py-2 text-sm font-semibold capitalize ${calendarView === view ? "border-primary-600 bg-primary-600 text-white" : "border-slate-200 text-slate-600"}`}
                    >
                      {view}
                    </button>
                  ))}
                </div>
              </div>

              <div
                className={`grid gap-px overflow-hidden rounded-xl border bg-slate-200 ${calendarView === "day" ? "grid-cols-1" : calendarView === "week" ? "grid-cols-1 sm:grid-cols-2 lg:grid-cols-7" : "grid-cols-2 sm:grid-cols-4 lg:grid-cols-7"}`}
              >
                {dates.map((date) => {
                  const key = dateKey(date);
                  const dayItems = filtered.filter((item) => item.date === key);
                  const currentMonth =
                    date.getMonth() === calendarDate.getMonth();

                  return (
                    <div
                      key={key}
                      className={`min-h-36 bg-white p-2 ${calendarView === "month" && !currentMonth ? "bg-slate-50" : ""}`}
                    >
                      <div className="mb-2 flex items-center justify-between">
                        <div>
                          <p className="text-[11px] uppercase text-slate-400">
                            {date.toLocaleDateString("en-US", {
                              weekday: "short",
                            })}
                          </p>
                          <p
                            className={`mt-1 flex h-8 w-8 items-center justify-center rounded-full text-sm font-semibold ${key === today ? "bg-primary-600 text-white" : "text-slate-800"}`}
                          >
                            {date.getDate()}
                          </p>
                        </div>
                        <button
                          onClick={() => openCreate(key)}
                          aria-label={`Schedule on ${formatDate(key)}`}
                          className="rounded-lg p-1.5 text-slate-400 hover:bg-primary-50 hover:text-primary-600"
                        >
                          <Plus size={15} />
                        </button>
                      </div>
                      <div className="space-y-1.5">
                        {dayItems.map((item) => (
                          <button
                            key={item.id}
                            onClick={() => setSelected(item)}
                            className="block w-full rounded-lg border border-primary-100 bg-primary-50 px-2 py-2 text-left text-primary-800"
                          >
                            <span className="block truncate text-xs font-bold">
                              {formatTime(item.time)} {item.candidate}
                            </span>
                            <span className="mt-1 block truncate text-[11px]">
                              {item.round}
                            </span>
                          </button>
                        ))}
                        {!dayItems.length && (
                          <p className="px-1 py-2 text-xs text-slate-300">
                            No interviews
                          </p>
                        )}
                      </div>
                    </div>
                  );
                })}
              </div>
            </div>
          )}

          {mode === "list" && (
            <>
              <FilterBar
                search={search}
                onSearchChange={setSearch}
                searchPlaceholder="Search interviews..."
                filters={[
                  {
                    id: "round",
                    label: "Round",
                    value: roundFilter,
                    onChange: setRoundFilter,
                    allLabel: "All rounds",
                    options: roundOptions,
                  },
                ]}
                extras={
                  <div className="flex h-10 items-center rounded-xl border border-slate-200 bg-slate-50 p-0.5">
                    <button
                      type="button"
                      onClick={() => setMode("list")}
                      className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-semibold ${
                        mode === "list"
                          ? "bg-white text-primary-700 shadow-sm"
                          : "text-slate-600"
                      }`}
                    >
                      <List size={14} /> List
                    </button>
                    <button
                      type="button"
                      onClick={() => setMode("calendar")}
                      className={`inline-flex items-center gap-1.5 rounded-lg px-3 py-1.5 text-sm font-semibold ${
                        mode === "calendar"
                          ? "bg-white text-primary-700 shadow-sm"
                          : "text-slate-600"
                      }`}
                    >
                      <CalendarRange size={14} /> Calendar
                    </button>
                  </div>
                }
                pills={{
                  value: statusFilter,
                  onChange: setStatusFilter,
                  items: [
                    { value: "All", label: "All", count: interviews.length },
                    ...STATUSES.map((status) => ({
                      value: status,
                      label: status,
                      count: interviews.filter((item) => item.status === status)
                        .length,
                    })),
                  ],
                }}
                count={filtered.length}
                countLabel="interview"
                onExpandAll={vacancyGroups.length > 0 ? expandAllGroups : undefined}
                onCollapseAll={vacancyGroups.length > 0 ? collapseAllGroups : undefined}
                hasActiveFilters={
                  search !== "" || statusFilter !== "All" || roundFilter !== "All"
                }
                onReset={() => {
                  setSearch("");
                  setStatusFilter("All");
                  setRoundFilter("All");
                }}
              />

              <div className="space-y-6">
                {vacancyGroups.length ? (
                  vacancyGroups.map((group) => {
                    const expanded = !collapsedGroups[group.key];
                    const scheduledCount = group.rows.filter(
                      (item) => item.status === "Scheduled",
                    ).length;
                    const completedCount = group.rows.filter(
                      (item) => item.status === "Completed",
                    ).length;

                    return (
                      <VacancyGroupCard
                        key={group.key}
                        title={group.title}
                        department="Interview schedule"
                        meta={`${group.rows.length} ${
                          group.rows.length === 1 ? "interview" : "interviews"
                        }`}
                        badges={[
                          {
                            label: `${scheduledCount} scheduled`,
                            tone: "primary",
                          },
                          {
                            label: `${completedCount} completed`,
                            tone: "green",
                          },
                        ]}
                        expanded={expanded}
                        onToggle={() =>
                          setCollapsedGroups((current) => ({
                            ...current,
                            [group.key]: expanded ? true : undefined,
                          }))
                        }
                      >
                        <div className="overflow-x-auto">
                          <table className="w-full min-w-[1150px] text-left text-sm text-slate-600">
                            <thead className="border-b border-slate-200 bg-slate-50/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                              <tr>
                                {[
                                  "Candidate",
                                  "Round",
                                  "Date & Time",
                                  "Interviewers",
                                  "Mode",
                                  "Invitation",
                                  "Status",
                                  "Actions",
                                ].map((heading) => (
                                  <th
                                    key={heading}
                                    className="whitespace-nowrap px-3 py-3"
                                  >
                                    {heading}
                                  </th>
                                ))}
                              </tr>
                            </thead>
                            <tbody className="divide-y divide-slate-100">
                              {group.rows.map(renderInterviewRow)}
                            </tbody>
                          </table>
                        </div>
                      </VacancyGroupCard>
                    );
                  })
                ) : (
                  <div className="rounded-xl border border-slate-200 bg-white px-5 py-14 text-center">
                    <CalendarDays
                      size={34}
                      className="mx-auto mb-3 text-slate-300"
                    />
                    <p className="font-semibold text-slate-700">
                      No interviews found
                    </p>
                    <p className="mt-1 text-sm text-slate-500">
                      Try changing your search or filters.
                    </p>
                  </div>
                )}
                <div className="flex flex-col gap-2 text-sm text-slate-500 sm:flex-row sm:justify-between">
                  <span>
                    Showing {filtered.length} of {interviews.length} interviews
                  </span>
                  <span>
                    {backendConnected
                      ? " "
                      : "Backend unavailable — no sample data shown"}
                  </span>
                </div>
              </div>

              <div className="hidden overflow-hidden rounded-xl border border-slate-200 bg-white">
                <div className="overflow-x-auto">
                  <table className="w-full min-w-[1150px] text-left text-sm text-slate-600">
                    <thead className="border-b border-slate-200 bg-slate-50/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                      <tr>
                        {[
                          "Candidate",
                          "Round",
                          "Date & Time",
                          "Interviewers",
                          "Mode",
                          "Invitation",
                          "Status",
                          "Actions",
                        ].map((heading) => (
                          <th
                            key={heading}
                            className="whitespace-nowrap px-3 py-3"
                          >
                            {heading}
                          </th>
                        ))}
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {filtered.map((item) => {
                        const online = getInterviewType(item) === "Online";
                        return (
                          <tr
                            key={item.id}
                            className="transition-colors duration-150 hover:bg-slate-50/80"
                          >
                            <td className="whitespace-nowrap px-3 py-3.5">
                              <div className="flex items-center gap-3">
                                <div
                                  className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl bg-gradient-to-tr ${avatarColorClass(item.candidate || item.id)} text-xs font-bold text-white shadow-sm`}
                                >
                                  {initials(item.candidate)}
                                </div>
                                <div>
                                  <p className="font-semibold text-slate-900">
                                    {item.candidate}
                                  </p>
                                  <p className="mt-1 text-xs text-slate-500">
                                    {item.email}
                                  </p>
                                </div>
                              </div>
                            </td>
                            <td className="whitespace-nowrap px-3 py-3.5">
                              <span className="mt-1 inline-flex rounded-md bg-primary-50 px-2 py-1 text-xs text-primary-700">
                                {item.round}
                              </span>
                            </td>
                            <td className="whitespace-nowrap px-3 py-3.5">
                              <p className="whitespace-nowrap text-sm font-medium">
                                {formatDate(item.date)}
                              </p>
                              <p className="mt-1 text-xs text-slate-500">
                                {formatTime(item.time)} · {item.duration} min
                              </p>
                            </td>
                            <td className="max-w-64 px-3 py-3.5">
                              <div className="flex items-start gap-2 text-sm text-slate-700">
                                <Users
                                  size={16}
                                  className="mt-0.5 shrink-0 text-slate-400"
                                />
                                <span>{normalizePeople(item).join(", ")}</span>
                              </div>
                            </td>
                            <td className="px-3 py-3.5">
                              <span
                                className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-xs font-semibold ${online ? "bg-primary-50 text-primary-700" : "bg-slate-100 text-slate-700"}`}
                              >
                                {online ? (
                                  <Video size={14} />
                                ) : (
                                  <MapPin size={14} />
                                )}
                                {getInterviewType(item)}
                              </span>
                              {online && item.meetingLink ? (
                                <a
                                  href={item.meetingLink}
                                  target="_blank"
                                  rel="noreferrer"
                                  className="mt-2 flex max-w-40 items-center gap-1 break-words text-xs text-primary-600"
                                >
                                  <LinkIcon size={13} /> Open meeting link
                                </a>
                              ) : (
                                <p className="mt-2 max-w-40 text-xs text-slate-500">
                                  {item.location || "Not provided"}
                                </p>
                              )}
                            </td>
                            <td className="whitespace-nowrap px-3 py-3.5">
                              <span
                                className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${invitationStyle[item.invitationStatus || "Not sent"] || invitationStyle["Not sent"]}`}
                              >
                                <span className="h-1.5 w-1.5 rounded-full bg-current" />
                                {item.invitationStatus || "Not sent"}
                              </span>
                            </td>
                            <td className="whitespace-nowrap px-3 py-3.5">
                              <span
                                className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${statusStyle[item.status] || "bg-slate-100 text-slate-600 border-slate-200"}`}
                              >
                                <span className="h-1.5 w-1.5 rounded-full bg-current" />
                                {item.status}
                              </span>
                            </td>

                            <td className="min-w-[180px] whitespace-nowrap px-3 py-3.5">
                              <div className="flex items-center gap-1">
                                {/* View interview details */}
                                <ViewButton
                                  title="View details"
                                  aria-label={`View details for ${item.candidate}`}
                                  onClick={() => {
                                    setSelected(item);
                                    setDetailsEditMode(false);
                                    setEditingId(null);
                                    setStatusError("");
                                    setFormError("");
                                    setConflictError("");
                                  }}
                                />

                                {/* Edit or reschedule the interview */}
                                <button
                                  type="button"
                                  onClick={() => openEdit(item)}
                                  title="Edit / Reschedule"
                                  aria-label={`Edit or reschedule interview for ${item.candidate}`}
                                  className="rounded-xl bg-slate-100 p-2 text-slate-700 hover:bg-slate-200"
                                >
                                  <Pencil size={17} />
                                </button>

                                {/* Delete the interview */}
                                <button
                                  type="button"
                                  onClick={() => setDeleteTarget(item)}
                                  title="Delete"
                                  aria-label={`Delete interview for ${item.candidate}`}
                                  className="rounded-xl bg-slate-100 p-2 text-slate-700 hover:bg-slate-200"
                                >
                                  <Trash2 size={17} />
                                </button>
                              </div>
                            </td>
                          </tr>
                        );
                      })}
                      {!filtered.length && (
                        <tr>
                          <td colSpan={8} className="px-5 py-14 text-center">
                            <CalendarDays
                              size={34}
                              className="mx-auto mb-3 text-slate-300"
                            />
                            <p className="font-semibold text-slate-700">
                              No interviews found
                            </p>
                            <p className="mt-1 text-sm text-slate-500">
                              Try changing your search or filters.
                            </p>
                          </td>
                        </tr>
                      )}
                    </tbody>
                  </table>
                </div>
                <div className="flex flex-col gap-2 border-t px-4 py-3.5 text-sm text-slate-500 sm:flex-row sm:justify-between">
                  <span>
                    Showing {filtered.length} of {interviews.length} interviews
                  </span>
                  <span>
                    {backendConnected
                      ? " "
                      : "Backend unavailable — no sample data shown"}
                  </span>
                </div>
              </div>
            </>
          )}
        </div>

        {/* Backend shortlisted-candidate picker */}
        {pickerOpen && (
          <RecruitmentModal
            open={true}
            title="Shortlisted Candidates"
            subtitle="Select a candidate to schedule an interview."
            onClose={() => setPickerOpen(false)}
            size="2xl"
            footer={
              <ModalButton onClick={() => setPickerOpen(false)}>
                Close
              </ModalButton>
            }
          >
            <div className="border-b p-5">
              <input
                value={candidateSearch}
                onChange={(event) => setCandidateSearch(event.target.value)}
                placeholder="Search name, email, or vacancy..."
                className="w-full rounded-xl border px-4 py-2.5 sm:max-w-md"
              />
            </div>
            <div className="max-h-[55vh] overflow-auto">
              {candidatesLoading ? (
                <p className="p-8 text-center text-sm text-slate-500">
                  Loading shortlisted candidates from backend...
                </p>
              ) : candidateLoadError ? (
                <p
                  role="alert"
                  className="p-8 text-center text-sm text-red-600"
                >
                  {candidateLoadError}
                </p>
              ) : filteredCandidates.length === 0 ? (
                <p className="p-8 text-center text-sm text-slate-500">
                  No shortlisted candidates returned by the backend.
                </p>
              ) : (
                <table className="w-full min-w-[700px] text-left">
                  <thead className="bg-slate-50">
                    <tr>
                      {[
                        "Candidate",
                        "Email",
                        "Vacancy",
                        "Status",
                        "Action",
                      ].map((heading) => (
                        <th
                          key={heading}
                          className="px-5 py-4 text-xs uppercase text-slate-500"
                        >
                          {heading}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody className="divide-y">
                    {filteredCandidates.map((candidate) => (
                      <tr key={candidate.id}>
                        <td className="px-5 py-4 font-semibold">
                          {candidate.name}
                        </td>
                        <td className="px-5 py-4 text-sm">{candidate.email}</td>
                        <td className="px-5 py-4">{candidate.vacancy}</td>
                        <td className="px-5 py-4">
                          <span className="rounded-full bg-green-50 px-3 py-1 text-xs text-green-700">
                            {candidate.applicationStatus}
                          </span>
                        </td>
                        <td className="px-5 py-4">
                          <button
                            onClick={() => {
                              setForm({
                                ...blankForm,
                                applicationId:
                                  toNumericIdOrNull(candidate.applicationId) ??
                                  "",
                                vacancyId:
                                  toNumericIdOrNull(candidate.vacancyId) ?? "",
                                candidate: candidate.name,
                                email: candidate.email,
                                vacancy: candidate.vacancy,
                              });
                              setEditingId(null);
                              setPickerOpen(false);
                              setActiveTemplateRounds([]);
                              setActiveTemplateVersionId(null);
                              setTemplateError("");
                              setInterviewerSearch("");
                              setInterviewerPickerOpen(false);
                              setModalOpen(true);
                              loadVacancyTemplateRounds(candidate.vacancyId).then((rounds) => {
                                const firstRound = rounds[0];
                                setForm((current) => ({
                                  ...current,
                                  round: firstRound?.roundName || ROUNDS[0],
                                  duration: String(firstRound?.durationMinutes || 60),
                                }));
                              });
                            }}
                            className="rounded-lg bg-primary-600 px-3 py-2 text-xs font-semibold text-white"
                          >
                            Schedule Interview
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              )}
            </div>
          </RecruitmentModal>
        )}

        {/* Create / edit / reschedule form */}
        {modalOpen && editingId == null && (
          <RecruitmentModal
            open={true}
            title={
              editingId !== null
                ? "Edit / Reschedule Interview"
                : "Schedule Interview"
            }
            subtitle="Assign the interview stage and one or more interviewers."
            onClose={closeForm}
            size="lg"
            footer={
              <>
                <ModalButton onClick={closeForm} disabled={saving}>
                  Cancel
                </ModalButton>
                <ModalButton
                  variant="primary"
                  type="submit"
                  form="interview-form"
                  disabled={saving || templateLoading}
                >
                  <CalendarCheck size={17} />
                  {saving
                    ? "Saving..."
                    : editingId !== null
                      ? "Save Changes"
                      : "Schedule Interview"}
                </ModalButton>
              </>
            }
          >
            <form id="interview-form" onSubmit={submit}>
              <div className="grid max-h-[68vh] grid-cols-1 gap-5 overflow-y-auto p-5 sm:grid-cols-2 sm:p-6">
                {(templateLoading || templateError || activeTemplateRounds.length > 0) && (
                  <div className="sm:col-span-2 rounded-xl border border-primary-100 bg-primary-50 px-3 py-2 text-xs text-primary-800">
                    {templateLoading
                      ? "Loading the interview rounds assigned to this vacancy..."
                      : activeTemplateRounds.length > 0
                        ? `Assigned interview template loaded (version ${activeTemplateVersionId}). Round durations are taken from this template.`
                        : templateError || "The default interview rounds are being used."}
                  </div>
                )}
                <label className="text-sm font-medium text-slate-700">
                  Candidate name *
                  <input
                    name="candidate"
                    value={form.candidate}
                    onChange={changeForm}
                    required
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                  />
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Candidate email *
                  <input
                    name="email"
                    type="email"
                    value={form.email}
                    onChange={changeForm}
                    required
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                  />
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Job vacancy *
                  <input
                    name="vacancy"
                    value={form.vacancy}
                    onChange={changeForm}
                    required
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                  />
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Interview stage *
                  <select
                    name="round"
                    value={form.round}
                    onChange={changeForm}
                    className="mt-2 w-full rounded-xl border bg-white px-3 py-2.5 font-normal"
                  >
                    {currentRoundConfig.map((round) => (
                      <option key={round.roundName} value={round.roundName}>
                        {round.roundName}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Date *
                  <input
                    name="date"
                    type="date"
                    min={today}
                    value={form.date}
                    onChange={changeForm}
                    required
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                  />
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Start time *
                  <input
                    name="time"
                    type="time"
                    value={form.time}
                    onChange={changeForm}
                    required
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                  />
                </label>
                <label className="text-sm font-medium text-slate-700">
                  Duration *
                  <select
                    name="duration"
                    value={form.duration}
                    onChange={changeForm}
                    disabled={activeTemplateRounds.length > 0}
                    className="mt-2 w-full rounded-xl border bg-white px-3 py-2.5 font-normal"
                  >
                    {! ["30", "45", "60", "90", "120"].includes(String(form.duration)) && (
                      <option value={String(form.duration)}>{form.duration} minutes</option>
                    )}
                    {["30", "45", "60", "90", "120"].map((value) => (
                      <option key={value} value={value}>
                        {value} minutes
                      </option>
                    ))}
                  </select>
                </label>

                <div
                  className="relative sm:col-span-2"
                  ref={interviewerPickerRef}
                >
                  <div className="mb-2 flex items-center justify-between gap-3">
                    <label
                      id="interviewer-picker-label"
                      className="text-sm font-medium text-slate-700"
                    >
                      Assigned interviewers *
                    </label>
                    <span className="text-xs text-slate-500">
                      Select one or more employees
                    </span>
                  </div>
                  <button
                    type="button"
                    aria-labelledby="interviewer-picker-label"
                    aria-haspopup="listbox"
                    aria-expanded={interviewerPickerOpen}
                    onClick={() => {
                      setInterviewerPickerOpen((open) => !open);
                      setInterviewerSearch("");
                    }}
                    className={`flex min-h-[50px] w-full flex-wrap items-center gap-2 rounded-xl border bg-white px-3 py-2.5 text-left transition ${interviewerPickerOpen ? "border-primary-500 ring-2 ring-primary-100" : "border-slate-300 hover:border-slate-400"}`}
                  >
                    {form.interviewers.length ? (
                      <div className="flex flex-1 flex-wrap items-center gap-2">
                        {form.interviewers.map((person) => (
                          <span
                            key={person}
                            className="inline-flex max-w-full items-center gap-1.5 rounded-lg border border-primary-100 bg-primary-50 py-1 pl-2.5 pr-1.5 text-sm font-medium text-primary-700"
                          >
                            <UserRound size={14} className="shrink-0" />
                            <span className="truncate">{person}</span>
                            <span
                              role="button"
                              tabIndex={0}
                              aria-label={`Remove ${person}`}
                              onClick={(event) => {
                                event.stopPropagation();
                                removeInterviewer(person);
                              }}
                              onKeyDown={(event) => {
                                if (
                                  event.key === "Enter" ||
                                  event.key === " "
                                ) {
                                  event.preventDefault();
                                  event.stopPropagation();
                                  removeInterviewer(person);
                                }
                              }}
                              className="ml-0.5 inline-flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-primary-500 hover:bg-primary-200 hover:text-primary-800"
                            >
                              <X size={13} />
                            </span>
                          </span>
                        ))}
                      </div>
                    ) : (
                      <span className="flex-1 text-sm text-slate-400">
                        Search assigned interviewers...
                      </span>
                    )}
                    <ChevronRight
                      size={18}
                      className={`ml-auto shrink-0 text-slate-400 transition-transform ${interviewerPickerOpen ? "rotate-90" : ""}`}
                    />
                  </button>

                  {interviewerPickerOpen && (
                    <div className="absolute left-0 right-0 top-full z-[70] mt-2 overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl">
                      <div className="border-b border-slate-100 p-3">
                        <div className="relative">
                          <Search
                            size={17}
                            className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400"
                          />
                          <input
                            ref={interviewerSearchRef}
                            value={interviewerSearch}
                            onChange={(event) =>
                              setInterviewerSearch(event.target.value)
                            }
                            onKeyDown={(event) =>
                              event.key === "Escape" &&
                              setInterviewerPickerOpen(false)
                            }
                            placeholder="Search employees..."
                            aria-label="Search employees"
                            className="w-full rounded-lg border border-slate-200 py-2.5 pl-9 pr-3 text-sm outline-none focus:border-primary-500 focus:ring-2 focus:ring-primary-100"
                          />
                        </div>
                        <div className="mt-3 flex items-center justify-between gap-3">
                          <span className="text-xs font-medium text-slate-500">
                            {form.interviewers.length} selected
                          </span>
                          {form.interviewers.length > 0 && (
                            <button
                              type="button"
                              onClick={clearInterviewers}
                              className="text-xs font-semibold text-primary-600 hover:text-primary-800"
                            >
                              Clear selection
                            </button>
                          )}
                        </div>
                      </div>

                      <div
                        role="listbox"
                        aria-multiselectable="true"
                        aria-label="Available interviewers"
                        className="max-h-56 overflow-y-auto p-1.5"
                      >
                        {employeesLoading && (
                          <div className="px-4 py-8 text-center text-sm text-slate-500">
                            Loading employees...
                          </div>
                        )}
                        {!employeesLoading &&
                          employeeLoadError &&
                          employees.length === 0 && (
                            <div className="px-4 py-6 text-center">
                              <p className="text-sm font-medium text-amber-700">
                                Unable to load employees
                              </p>
                              <p className="mt-1 text-xs text-slate-500">
                                {employeeLoadError}
                              </p>
                            </div>
                          )}
                        {filteredInterviewers.map((person) => {
                          const isSelected = form.interviewerIds.some(
                            (id) => String(id) === String(person.id),
                          );

                          return (
                            <button
                              key={person.id}
                              type="button"
                              role="option"
                              aria-selected={isSelected}
                              onClick={() => toggleInterviewer(person)}
                              className={`flex w-full items-center gap-3 rounded-lg px-3 py-2.5 text-left transition ${isSelected ? "bg-primary-50 text-primary-800" : "text-slate-700 hover:bg-slate-50"}`}
                            >
                              <span
                                className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-full text-xs font-bold ${isSelected ? "bg-primary-100 text-primary-700" : "bg-slate-100 text-slate-600"}`}
                              >
                                {initials(person.name)}
                              </span>
                              <span className="min-w-0 flex-1">
                                <span className="block truncate text-sm font-medium">
                                  {person.name}
                                </span>
                                <span className="mt-0.5 block truncate text-xs text-slate-500">
                                  {[person.email, person.role]
                                    .filter(Boolean)
                                    .join(" · ") || "Employee"}
                                </span>
                              </span>
                              <span
                                className={`flex h-5 w-5 shrink-0 items-center justify-center rounded border ${isSelected ? "border-primary-600 bg-primary-600 text-white" : "border-slate-300 bg-white text-transparent"}`}
                              >
                                <Check size={13} strokeWidth={3} />
                              </span>
                            </button>
                          );
                        })}
                        {!employeesLoading &&
                          !employeeLoadError &&
                          filteredInterviewers.length === 0 && (
                            <div className="px-4 py-8 text-center">
                              <Users
                                size={25}
                                className="mx-auto mb-2 text-slate-300"
                              />
                              <p className="text-sm font-medium text-slate-700">
                                No employees found
                              </p>
                              <p className="mt-1 text-xs text-slate-500">
                                Try another name.
                              </p>
                            </div>
                          )}
                      </div>

                      <div className="flex items-center justify-between gap-3 border-t border-slate-100 bg-slate-50 px-3 py-2.5">
                        <span className="text-xs text-slate-500">
                          {form.interviewers.length
                            ? `${form.interviewers.length} interviewer${form.interviewers.length === 1 ? "" : "s"} assigned`
                            : "Select at least one interviewer"}
                        </span>
                        <button
                          type="button"
                          onClick={() => setInterviewerPickerOpen(false)}
                          className="rounded-lg bg-primary-600 px-4 py-2 text-xs font-semibold text-white hover:bg-primary-700"
                        >
                          Done
                        </button>
                      </div>
                    </div>
                  )}
                  <p className="mt-2 text-xs leading-5 text-slate-500">
                    The frontend checks overlapping bookings for each selected
                    interviewer. Backend validation is still needed to prevent
                    conflicts across different browsers.
                  </p>
                </div>

                <div className="sm:col-span-2">
                  <p className="mb-2 text-sm font-medium">Interview type *</p>
                  <div className="grid grid-cols-2 gap-3">
                    <button
                      type="button"
                      onClick={() =>
                        changeForm({
                          target: { name: "interviewType", value: "Online" },
                        })
                      }
                      className={`rounded-xl border p-3 text-sm font-semibold ${form.interviewType === "Online" ? "border-primary-500 bg-primary-50 text-primary-700" : "border-slate-200"}`}
                    >
                      <Video className="mr-2 inline" size={17} />
                      Online
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        changeForm({
                          target: {
                            name: "interviewType",
                            value: "Physical",
                          },
                        })
                      }
                      className={`rounded-xl border p-3 text-sm font-semibold ${form.interviewType === "Physical" ? "border-primary-500 bg-primary-50 text-primary-700" : "border-slate-200"}`}
                    >
                      <MapPin className="mr-2 inline" size={17} />
                      Physical
                    </button>
                  </div>
                </div>

                {form.interviewType === "Online" ? (
                  <label className="sm:col-span-2 text-sm font-medium text-slate-700">
                    Meeting URL *
                    <input
                      name="meetingLink"
                      type="url"
                      value={form.meetingLink}
                      onChange={changeForm}
                      required
                      placeholder="https://meet.google.com/..."
                      className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                    />
                    <span className="mt-1 block text-xs font-normal text-slate-500">
                      Saving a meeting URL does not automatically email the
                      candidate.
                    </span>
                  </label>
                ) : (
                  <label className="sm:col-span-2 text-sm font-medium text-slate-700">
                    Physical location *
                    <select
                      name="physicalLocationId"
                      value={form.physicalLocationId}
                      onChange={changeForm}
                      required
                      disabled={physicalLocationsLoading}
                      className="mt-2 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 font-normal disabled:bg-slate-100"
                    >
                      <option value="">
                        {physicalLocationsLoading
                          ? "Loading physical locations..."
                          : "Select a physical location"}
                      </option>

                      {physicalLocations.map((room) => (
                        <option key={room.id} value={String(room.id)}>
                          {formatPhysicalLocation(room)}
                          {room.capacity ? ` (Capacity: ${room.capacity})` : ""}
                        </option>
                      ))}
                    </select>
                    <button
                      type="button"
                      onClick={() =>
                        navigate("/recruitment/interviews/physical-locations")
                      }
                      className="mt-2 text-sm font-semibold text-primary-600 hover:text-primary-700"
                    >
                      + Manage physical locations
                    </button>
                    {physicalLocationsError ? (
                      <span className="mt-1 block text-xs font-normal text-red-600">
                        {physicalLocationsError}
                      </span>
                    ) : (
                      physicalLocations.length === 0 &&
                      !physicalLocationsLoading && (
                        <span className="mt-1 block text-xs font-normal text-amber-600">
                          No active physical locations available. Please add a
                          location first.
                        </span>
                      )
                    )}
                  </label>
                )}

                <label className="sm:col-span-2 text-sm font-medium text-slate-700">
                  Notes
                  <textarea
                    name="notes"
                    value={form.notes}
                    onChange={changeForm}
                    rows={3}
                    className="mt-2 w-full rounded-xl border px-3 py-2.5 font-normal"
                    placeholder="Optional interview notes"
                  />
                </label>


                {conflictError && (
                  <div
                    role="alert"
                    className="sm:col-span-2 overflow-hidden rounded-xl border border-amber-200 bg-amber-50 shadow-sm"
                  >
                    <div className="flex items-start gap-3 p-4">
                      <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-amber-100">
                        <CircleAlert
                          size={21}
                          className="text-amber-600"
                        />
                      </div>

                      <div className="min-w-0 flex-1">
                        <h3 className="text-sm font-bold text-amber-900">
                          Interview Scheduling Conflict
                        </h3>

                        <p className="mt-1 text-sm leading-6 text-amber-800">
                          {conflictError}
                        </p>

                        <div className="mt-3 rounded-lg border border-amber-200/70 bg-white/70 p-3">
                          <p className="text-xs font-semibold text-amber-900">
                            How to resolve this
                          </p>
                          <p className="mt-1 text-xs leading-5 text-amber-800">
                            Select another available interviewer or choose a
                            different interview date.
                          </p>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={() => setConflictError("")}
                        aria-label="Dismiss conflict message"
                        className="rounded-lg p-1 text-amber-600 transition hover:bg-amber-100"
                      >
                        <X size={18} />
                      </button>
                    </div>
                  </div>
                )}

                {formError && (
                  <div
                    role="alert"
                    className="sm:col-span-2 rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
                  >
                    {formError}
                  </div>
                )}
              </div>
            </form>
          </RecruitmentModal>
        )}

        {/* Interview details */}
        {selected && (
          <RecruitmentModal
            open={true}
            title={
              detailsEditMode ? "Edit Interview Details" : "Interview Details"
            }
            subtitle={selected.round}
            onClose={() => setSelected(null)}
            size="lg"
            footer={
              detailsEditMode ? (
                <>
                  <ModalButton
                    onClick={() => {
                      setDetailsEditMode(false);
                      setEditingId(null);
                      setFormError("");
                      setConflictError("");
                      setStatusError("");
                      setInterviewerSearch("");
                      setInterviewerPickerOpen(false);
                    }}
                    disabled={saving}
                  >
                    Cancel
                  </ModalButton>
                  <ModalButton
                    variant="primary"
                    type="submit"
                    form="interview-details-form"
                    disabled={saving || templateLoading}
                  >
                    <Save size={15} />
                    {saving ? "Saving..." : "Save Changes"}
                  </ModalButton>
                </>
              ) : (
                <>
                  <ModalButton onClick={() => setSelected(null)}>
                    Close
                  </ModalButton>
                  <ModalButton
                    variant="danger"
                    onClick={() => setDeleteTarget(selected)}
                  >
                    <Trash2 size={15} />
                    Delete
                  </ModalButton>
                </>
              )
            }
          >
            <div className="max-h-[72vh] space-y-5 overflow-y-auto p-5">
              {detailsEditMode ? (
                <form
                  id="interview-details-form"
                  onSubmit={submit}
                  className="space-y-4"
                >
                  <p className="text-sm text-slate-500">
                    Edit the interview details below. Changes will be saved
                    without opening a separate scheduling form.
                  </p>
                  {templateLoading || templateError || activeTemplateRounds.length > 0 ? (
                    <div className="rounded-xl border border-primary-100 bg-primary-50 px-3 py-2 text-xs text-primary-800">
                      {templateLoading
                        ? "Loading the interview rounds assigned to this vacancy..."
                        : activeTemplateRounds.length > 0
                          ? `Assigned interview template loaded (version ${activeTemplateVersionId}). Round durations are taken from this template.`
                          : templateError || "The default interview rounds are being used."}
                    </div>
                  ) : null}
                  <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                    <label className="text-sm font-medium text-slate-700">
                      Candidate name *
                      <input
                        name="candidate"
                        value={form.candidate}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                      />
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Candidate email *
                      <input
                        name="email"
                        type="email"
                        value={form.email}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                      />
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Job vacancy *
                      <input
                        name="vacancy"
                        value={form.vacancy}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                      />
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Interview stage *
                      <select
                        name="round"
                        value={form.round}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border bg-white px-3 py-2.5 font-normal"
                      >
                        {currentRoundConfig.map((round) => (
                          <option key={round.roundName} value={round.roundName}>
                            {round.roundName}
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Date *
                      <input
                        name="date"
                        type="date"
                        value={form.date}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                      />
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Start time *
                      <input
                        name="time"
                        type="time"
                        value={form.time}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                      />
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Duration *
                      <select
                        name="duration"
                        value={form.duration}
                        onChange={changeForm}
                        required
                        disabled={activeTemplateRounds.length > 0}
                        className="mt-1.5 w-full rounded-xl border bg-white px-3 py-2.5 font-normal"
                      >
                        {! ["30", "45", "60", "90", "120"].includes(String(form.duration)) && (
                          <option value={String(form.duration)}>{form.duration} minutes</option>
                        )}
                        {["30", "45", "60", "90", "120"].map((value) => (
                          <option key={value} value={value}>
                            {value} minutes
                          </option>
                        ))}
                      </select>
                    </label>
                    <label className="text-sm font-medium text-slate-700">
                      Interview type *
                      <select
                        name="interviewType"
                        value={form.interviewType}
                        onChange={changeForm}
                        required
                        className="mt-1.5 w-full rounded-xl border bg-white px-3 py-2.5 font-normal"
                      >
                        <option value="Online">Online</option>
                        <option value="Physical">Physical</option>
                      </select>
                    </label>
                    <label className="text-sm font-medium text-slate-700 sm:col-span-2">
                      Assigned interviewers *
                      <input
                        value={form.interviewers.join(", ")}
                        onChange={(event) => {
                          const people = event.target.value
                            .split(",")
                            .map((name) => name.trim())
                            .filter(Boolean);
                          setForm((old) => ({
                            ...old,
                            interviewers: people,
                            interviewerIds: people
                              .map(
                                (name) =>
                                  employees.find(
                                    (employee) =>
                                      employee.name.toLowerCase() ===
                                      name.toLowerCase(),
                                  )?.id,
                              )
                              .filter(Boolean),
                          }));
                        }}
                        required
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                        placeholder="Enter names separated by commas"
                      />
                      <span className="mt-1 block text-xs font-normal text-slate-500">
                        Separate interviewer names with commas.
                      </span>
                    </label>
                    {form.interviewType === "Online" ? (
                      <label className="text-sm font-medium text-slate-700 sm:col-span-2">
                        Meeting link *
                        <input
                          name="meetingLink"
                          type="url"
                          value={form.meetingLink}
                          onChange={changeForm}
                          required
                          className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                          placeholder="https://..."
                        />
                      </label>
                    ) : (
                      <label className="text-sm font-medium text-slate-700 sm:col-span-2">
                        Physical location *
                        <select
                          name="physicalLocationId"
                          value={form.physicalLocationId}
                          onChange={changeForm}
                          required
                          disabled={physicalLocationsLoading}
                          className="mt-1.5 w-full rounded-xl border border-slate-300 bg-white px-3 py-2.5 font-normal disabled:bg-slate-100"
                        >
                          <option value="">
                            {physicalLocationsLoading
                              ? "Loading physical locations..."
                              : "Select a physical location"}
                          </option>

                          {physicalLocations.map((room) => (
                            <option key={room.id} value={String(room.id)}>
                              {formatPhysicalLocation(room)}
                              {room.capacity
                                ? ` (Capacity: ${room.capacity})`
                                : ""}
                            </option>
                          ))}
                        </select>
                        <button
                          type="button"
                          onClick={() =>
                            navigate(
                              "/recruitment/interviews/physical-locations",
                            )
                          }
                          className="mt-2 text-sm font-semibold text-primary-600 hover:text-primary-700"
                        >
                          + Manage physical locations
                        </button>
                      </label>
                    )}
                    <label className="text-sm font-medium text-slate-700 sm:col-span-2">
                      Notes
                      <textarea
                        name="notes"
                        value={form.notes}
                        onChange={changeForm}
                        rows={3}
                        className="mt-1.5 w-full rounded-xl border px-3 py-2.5 font-normal"
                        placeholder="Optional interview notes"
                      />
                    </label>
                  </div>

                  {conflictError && (
                    <div
                      role="alert"
                      className="overflow-hidden rounded-xl border border-amber-200 bg-amber-50 shadow-sm"
                    >
                      <div className="flex items-start gap-3 p-4">
                        <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-amber-100">
                          <CircleAlert
                            size={21}
                            className="text-amber-600"
                          />
                        </div>

                        <div className="min-w-0 flex-1">
                          <h3 className="text-sm font-bold text-amber-900">
                            Interview Scheduling Conflict
                          </h3>

                          <p className="mt-1 text-sm leading-6 text-amber-800">
                            {conflictError}
                          </p>

                          <div className="mt-3 rounded-lg border border-amber-200/70 bg-white/70 p-3">
                            <p className="text-xs font-semibold text-amber-900">
                              How to resolve this
                            </p>
                            <p className="mt-1 text-xs leading-5 text-amber-800">
                              Select another available interviewer or choose a
                              different interview date.
                            </p>
                          </div>
                        </div>

                        <button
                          type="button"
                          onClick={() => setConflictError("")}
                          aria-label="Dismiss conflict message"
                          className="rounded-lg p-1 text-amber-600 transition hover:bg-amber-100"
                        >
                          <X size={18} />
                        </button>
                      </div>
                    </div>
                  )}

                  {formError && (
                    <div
                      role="alert"
                      className="rounded-xl border border-red-200 bg-red-50 p-3 text-sm text-red-700"
                    >
                      {formError}
                    </div>
                  )}
                </form>
              ) : (
                <>
                  <div>
                    <p className="text-xs text-slate-500">Candidate</p>
                    <p className="mt-1 font-semibold">{selected.candidate}</p>
                    <p className="text-sm text-slate-500">{selected.email}</p>
                  </div>
                  <div className="grid grid-cols-2 gap-4">
                    <div>
                      <p className="text-xs text-slate-500">Vacancy</p>
                      <p className="mt-1 font-medium">{selected.vacancy}</p>
                    </div>
                    <div>
                      <p className="text-xs text-slate-500">Status</p>
                      <span
                        className={`mt-1 inline-block rounded-full px-3 py-1 text-xs ${statusStyle[selected.status] || ""}`}
                      >
                        {selected.status}
                      </span>
                    </div>
                    <div>
                      <p className="text-xs text-slate-500">Date and time</p>
                      <p className="mt-1 font-medium">
                        {formatDate(selected.date)} ·{" "}
                        {formatTime(selected.time)}
                      </p>
                      <p className="text-xs text-slate-500">
                        {selected.duration} minutes
                      </p>
                    </div>
                    <div>
                      <p className="text-xs text-slate-500">Interviewers</p>
                      <p className="mt-1 text-sm font-medium">
                        {normalizePeople(selected).join(", ")}
                      </p>
                    </div>
                  </div>
                  <div className="rounded-xl border bg-slate-50 p-4">
                    <p className="font-semibold">Location / meeting</p>
                    {getInterviewType(selected) === "Online" ? (
                      selected.meetingLink ? (
                        <a
                          href={selected.meetingLink}
                          target="_blank"
                          rel="noreferrer"
                          className="mt-2 flex items-center gap-2 break-all text-sm text-primary-600"
                        >
                          <LinkIcon size={16} />
                          {selected.meetingLink}
                          <ExternalLink size={14} />
                        </a>
                      ) : (
                        <p className="mt-2 text-sm text-slate-500">
                          No meeting link provided.
                        </p>
                      )
                    ) : (
                      <p className="mt-2 text-sm">
                        {selected.location || "No location provided."}
                      </p>
                    )}
                    {selected.notes && (
                      <p className="mt-3 whitespace-pre-wrap text-sm text-slate-600">
                        {selected.notes}
                      </p>
                    )}
                  </div>
                  <div className="rounded-xl border bg-slate-50 p-4">
                    <div className="flex items-start gap-3">
                      <Mail className="text-slate-500" />
                      <div>
                        <p className="font-semibold">Email invitation</p>
                        <p className="mt-1 text-xs text-slate-500">
                          Email sending and invitation status are shown only
                          when supported by the backend. This page does not
                          create mock email records or simulate sending.
                        </p>
                      </div>
                    </div>
                  </div>
                  <div>
                    <p className="mb-2 text-sm font-semibold">Update status</p>
                    <div className="flex flex-wrap gap-2">
                      {STATUSES.map((status) => (
                        <button
                          key={status}
                          onClick={() => updateStatus(selected.id, status)}
                          className={`rounded-lg border px-3 py-2 text-xs font-semibold ${selected.status === status ? "border-primary-600 bg-primary-50 text-primary-700" : "border-slate-200"}`}
                        >
                          {status}
                        </button>
                      ))}
                    </div>
                    {statusError && (
                      <p role="alert" className="mt-2 text-sm text-red-600">
                        {statusError}
                      </p>
                    )}
                  </div>
                  <div className="border-t pt-4">
                    <div className="mb-3 flex items-center gap-2 font-semibold">
                      <History size={17} />
                      Recent changes
                    </div>
                    {history
                      .filter(
                        (entry) =>
                          String(entry.interviewId) === String(selected.id),
                      )
                      .slice(0, 4)
                      .map((entry) => (
                        <div key={entry.id} className="mb-3 pl-3">
                          <p className="text-sm font-semibold">
                            {entry.action}
                          </p>
                          <p className="text-xs text-slate-500">
                            {entry.description}
                          </p>
                          <p className="mt-1 text-xs text-slate-400">
                            {new Date(entry.dateTime).toLocaleString()}
                          </p>
                        </div>
                      ))}
                    {!history.some(
                      (entry) =>
                        String(entry.interviewId) === String(selected.id),
                    ) && (
                      <p className="text-sm text-slate-500">
                        No changes recorded in this session.
                      </p>
                    )}
                  </div>
                </>
              )}
            </div>
          </RecruitmentModal>
        )}

        {/* Interview history */}
        {historyOpen && (
          <RecruitmentModal
            open={true}
            title="Interview History"
            subtitle="Changes recorded during this page session."
            onClose={() => setHistoryOpen(false)}
            size="lg"
            footer={
              <ModalButton onClick={() => setHistoryOpen(false)}>
                Close
              </ModalButton>
            }
          >
            <div className="border-b p-4">
              <select
                value={historyFilter}
                onChange={(event) => setHistoryFilter(event.target.value)}
                className="w-full rounded-xl border px-3 py-2.5 sm:max-w-xs"
              >
                <option>All</option>
                {[
                  "Scheduled",
                  "Rescheduled",
                  "Updated",
                  "Status changed",
                  "Cancelled",
                  "Invitation status updated",
                  "Deleted",
                ].map((action) => (
                  <option key={action}>{action}</option>
                ))}
              </select>
            </div>
            <div className="max-h-[60vh] space-y-4 overflow-y-auto p-5">
              {history
                .filter(
                  (entry) =>
                    historyFilter === "All" || entry.action === historyFilter,
                )
                .map((entry) => (
                  <div key={entry.id} className="flex gap-3 border-b pb-4">
                    <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-primary-50 text-primary-600">
                      <History size={18} />
                    </div>
                    <div>
                      <p className="font-semibold">
                        {entry.action}
                        <span className="ml-1 rounded-full bg-slate-100 px-2 py-1 text-xs font-normal">
                          {entry.candidate}
                        </span>
                      </p>
                      <p className="mt-1 text-sm text-slate-600">
                        {entry.description}
                      </p>
                      <p className="mt-2 text-xs text-slate-400">
                        {new Date(entry.dateTime).toLocaleString()} ·{" "}
                        {entry.actor}
                      </p>
                    </div>
                  </div>
                ))}
              {!history.length && (
                <p className="py-10 text-center text-sm text-slate-500">
                  No changes recorded during this session.
                </p>
              )}
            </div>
            <div className="border-t bg-slate-50 p-4 text-xs text-slate-500">
              This history is session-only; backend audit history is not
              configured in this page.
            </div>
          </RecruitmentModal>
        )}

        {/* Delete confirmation */}
        {deleteTarget && (
          <RecruitmentModal
            open={true}
            title="Delete interview?"
            subtitle={`Delete the interview for ${deleteTarget.candidate}? This cannot be undone.`}
            onClose={() => setDeleteTarget(null)}
            size="sm"
            tone="danger"
            footer={
              <>
                <ModalButton onClick={() => setDeleteTarget(null)}>
                  Cancel
                </ModalButton>
                <ModalButton variant="danger" onClick={confirmDelete}>
                  Delete interview
                </ModalButton>
              </>
            }
          >
            <div className="flex items-center gap-3 text-red-600">
              <Trash2 size={24} />
              <p className="text-sm font-semibold">Confirm deletion</p>
            </div>
            <p className="mt-3 text-sm leading-6 text-slate-600">
              Are you sure you want to delete the interview for{" "}
              <strong>{deleteTarget.candidate}</strong>? This cannot be undone.
            </p>
          </RecruitmentModal>
        )}
      </div>
    </PageLayout>
  );
}
