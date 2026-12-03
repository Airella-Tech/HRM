
import RecruitmentModal, { ModalButton } from "./components/RecruitmentModal";
import ViewButton from "./components/ViewButton";
import React, { useCallback, useEffect, useMemo, useState } from "react";
import {
  RefreshCw,
  X,
  CheckCircle2,
  XCircle,
  Clock,
  UserRound,
  CalendarDays,
  Star,
  MessageSquare,
  AlertCircle,
  ClipboardCheck,
  ChevronDown,
  ChevronUp,
} from "lucide-react";
import PageLayout from "../../components/PageLayout";
import StatCard, { StatCardGrid } from "../../components/StatCard";
import FilterBar from "./components/FilterBar";
import VacancyGroupCard from "./VacancyGroupCard";
import { recruitmentApi } from "../../services/api";
import { avatarColorClass } from "../../utils/avatarColor";

// Interview rounds must follow this order.
const ROUND_ORDER = [
  "Technical Interview",
  "HR Interview",
  "Hiring Manager Interview",
  "Final Interview",
];

const RECOMMENDATIONS = {
  STRONG_HIRE: "Strong Hire",
  HIRE: "Hire",
  HOLD: "Hold",
  NO_HIRE: "No Hire",
  STRONG_NO_HIRE: "Strong No Hire",
};

/* -------------------------------------------------------
   API RESPONSE HELPERS
------------------------------------------------------- */

// Handles Axios responses and Spring Boot ApiResponse wrappers.
const unwrapApiData = (response) => {
  let value = response?.data ?? response;

  if (
    value &&
    typeof value === "object" &&
    !Array.isArray(value) &&
    Object.prototype.hasOwnProperty.call(value, "data") &&
    (
      Object.prototype.hasOwnProperty.call(value, "success") ||
      Object.prototype.hasOwnProperty.call(value, "message")
    )
  ) {
    value = value.data;
  }

  return value;
};

const getArray = (response) => {
  const value = unwrapApiData(response);

  if (Array.isArray(value)) return value;

  const candidates = [
    value?.content,
    value?.items,
    value?.interviews,
    value?.evaluations,
    value?.data,
    value?.data?.content,
    value?.data?.items,
    value?.data?.interviews,
    value?.data?.evaluations,
  ];

  return candidates.find(Array.isArray) || [];
};

const getValue = (...values) =>
  values.find(
    (value) => value !== undefined && value !== null && value !== "",
  );

const getInterviewId = (interview) =>
  getValue(interview?.id, interview?.interviewId);

const getCandidateName = (interview) =>
  getValue(
    interview?.candidateName,
    interview?.candidate?.candidateName,
    interview?.candidate?.name,
    interview?.application?.candidateName,
    interview?.application?.candidate?.name,
    "Unknown Candidate",
  );

const getVacancyName = (interview) =>
  getValue(
    interview?.vacancyTitle,
    interview?.jobTitle,
    interview?.vacancy?.title,
    interview?.application?.vacancyTitle,
    interview?.application?.vacancy?.title,
    "Not specified",
  );

const getRoundName = (interview) =>
  getValue(
    interview?.round,
    interview?.interviewRound,
    interview?.interviewType,
    "Interview",
  );

// Normalizes names such as:
// "Technical Interview"
// "TECHNICAL_INTERVIEW"
// "technical-interview"
const normalizeRoundName = (round) =>
  String(round || "")
    .trim()
    .toUpperCase()
    .replace(/[_-]+/g, " ")
    .replace(/\s+/g, " ");

const getInterviewStatus = (interview) =>
  String(
    getValue(interview?.status, interview?.interviewStatus, ""),
  ).toUpperCase();

const isCompleted = (interview) =>
  ["COMPLETED", "COMPLETE"].includes(getInterviewStatus(interview));

const isSubmitted = (evaluation) => {
  const status = String(evaluation?.status || "").toUpperCase();

  return (
    evaluation?.submitted === true ||
    evaluation?.isSubmitted === true ||
    status === "SUBMITTED" ||
    Boolean(evaluation?.submittedAt)
  );
};

const getInterviewerName = (evaluation) =>
  getValue(
    evaluation?.interviewerName,
    evaluation?.evaluatorName,
    evaluation?.employeeName,
    evaluation?.interviewer?.name,
    evaluation?.evaluator?.name,
    evaluation?.employee?.name,
    "Interviewer",
  );

const getRecommendation = (evaluation) => {
  const value = String(
    getValue(
      evaluation?.recommendation,
      evaluation?.overallRecommendation,
      "",
    ),
  ).toUpperCase();

  return (
    RECOMMENDATIONS[value] ||
    value.replace(/_/g, " ") ||
    "Not provided"
  );
};

/* -------------------------------------------------------
   SCORE HELPERS
------------------------------------------------------- */

// Supports dynamic criteriaScores and older evaluation records.
const getScore = (evaluation, criterion) => {
  let scores = evaluation?.criteriaScores;

  // Some API responses may return JSONB as a JSON string.
  if (typeof scores === "string") {
    try {
      scores = JSON.parse(scores);
    } catch (error) {
      console.warn("Could not parse evaluation criteriaScores:", error);
      scores = {};
    }
  }

  // Dynamic backend format.
  // The key must match the criterionKey from the assigned template.
  const value = scores?.[criterion.key];

  if (value !== undefined && value !== null && value !== "") {
    return value;
  }

  // Fallback for older evaluation records.
  const legacyFields = {
    programmingKnowledge: ["technicalKnowledge"],
    technicalSkills: ["technicalSkills", "technicalKnowledge"],
    problemSolvingAbility: ["problemSolving"],
    codingAndLogicalThinking: ["technicalKnowledge"],
    practicalExperience: ["experience"],
    technicalAssessment: ["technicalKnowledge"],

    communicationSkills: ["communication"],
    confidence: ["professionalism"],
    teamwork: ["communication"],
    adaptability: ["professionalism"],
    salaryExpectationsAndCulturalFit: ["cultureFit"],
    behaviouralAssessment: ["professionalism"],

    roleSpecificKnowledge: ["roleSpecificSkills"],
    decisionMaking: ["problemSolving"],
    leadershipOwnership: ["professionalism"],
    relevantWorkExperience: ["experience"],
    jobRoleSuitability: ["roleSpecificSkills"],
    strategicThinking: ["problemSolving"],

    overallSuitability: ["professionalism"],
    careerGoals: ["professionalism"],
    longTermCommitment: ["professionalism"],
    professionalAttitude: ["professionalism"],
    finalHiringRecommendation: ["professionalism"],
    finalAssessment: ["professionalism"],
  };

  const fields = legacyFields[criterion.key] || [];

  for (const field of fields) {
    const legacyValue = evaluation?.[field];

    if (
      legacyValue !== undefined &&
      legacyValue !== null &&
      legacyValue !== ""
    ) {
      return legacyValue;
    }
  }

  return "—";
};

const getEvaluationFeedback = (evaluation) =>
  getValue(
    evaluation?.comments,
    evaluation?.feedback,
    evaluation?.overallFeedback,
    evaluation?.interviewerFeedback,
    "No feedback provided.",
  );

const getEvaluationStrengths = (evaluation) =>
  getValue(
    evaluation?.strengths,
    evaluation?.keyStrengths,
    "Not provided",
  );

const getEvaluationWeaknesses = (evaluation) =>
  getValue(
    evaluation?.areasForImprovement,
    evaluation?.weaknesses,
    evaluation?.improvementAreas,
    "Not provided",
  );

const formatDate = (value) => {
  if (!value) return "Not specified";

  const date = new Date(value);

  if (Number.isNaN(date.getTime())) return String(value);

  return date.toLocaleString();
};

const getErrorMessage = (error) =>
  error?.response?.data?.message ||
  error?.response?.data?.error ||
  error?.message ||
  "Something went wrong. Please try again.";

const getHttpStatus = (error) =>
  error?.response?.status ||
  Number(String(error?.message || "").match(/^(\d{3})/)?.[1]) ||
  null;

/* -------------------------------------------------------
   INTERVIEWER ASSIGNMENT HELPERS
------------------------------------------------------- */

const getAssignments = (interview) => {
  const possibleAssignments = [
    interview?.interviewerIds,
    interview?.interviewers,
    interview?.evaluators,
    interview?.assignments,
    interview?.interviewerAssignments,
    interview?.evaluatorAssignments,
  ];

  return (
    possibleAssignments.find(
      (value) => Array.isArray(value) && value.length > 0,
    ) || []
  );
};

const getAssignmentId = (assignment) => {
  if (
    typeof assignment === "string" ||
    typeof assignment === "number"
  ) {
    return String(assignment);
  }

  return getValue(
    assignment?.employeeId,
    assignment?.evaluatorId,
    assignment?.userId,
    assignment?.employeeUserId,
    assignment?.id,
  );
};

/*
 * Compare assigned interviewer IDs with submitted evaluator IDs.
 *
 * This assumes interviewerIds and evaluatorId represent the same
 * employee identifier in the backend.
 */
const checkEvaluationCompletion = (interview, evaluations = []) => {
  const assignments = getAssignments(interview);

  const assignedIds = [
    ...new Set(
      assignments
        .map(getAssignmentId)
        .filter((id) => id !== undefined && id !== null && id !== "")
        .map(String),
    ),
  ];

  if (assignedIds.length === 0) {
    return {
      complete: false,
      assignedCount: 0,
      submittedCount: 0,
      message:
        "Assigned interviewer information is unavailable or no interviewers are assigned.",
    };
  }

  const submittedIds = new Set(
    evaluations
      .filter(isSubmitted)
      .map((evaluation) =>
        getValue(
          evaluation?.evaluatorId,
          evaluation?.interviewerId,
          evaluation?.employeeId,
        ),
      )
      .filter((id) => id !== undefined && id !== null && id !== "")
      .map(String),
  );

  const submittedCount = assignedIds.filter((id) =>
    submittedIds.has(id),
  ).length;

  const complete = submittedCount === assignedIds.length;

  return {
    complete,
    assignedCount: assignedIds.length,
    submittedCount,
    message: complete
      ? "All assigned interviewers have submitted their evaluations."
      : `${submittedCount} of ${assignedIds.length} assigned interviewers have submitted evaluations.`,
  };
};

/* -------------------------------------------------------
   API METHOD HELPER
------------------------------------------------------- */

const callFirstAvailable = async (methodNames, ...args) => {
  for (const methodName of methodNames) {
    if (typeof recruitmentApi?.[methodName] === "function") {
      return recruitmentApi[methodName](...args);
    }
  }

  throw new Error(
    `API method not found. Expected one of: ${methodNames.join(
      ", ",
    )}. Check src/services/api.js.`,
  );
};

/* =======================================================
   MAIN COMPONENT
======================================================= */

export default function InterviewEvaluationReview() {
  const [interviews, setInterviews] = useState([]);
  const [evaluationsByInterview, setEvaluationsByInterview] = useState({});
  const [decisionsByInterview, setDecisionsByInterview] = useState({});

  // Dynamic criteria loaded from each interview's assigned template version.
  const [criteriaByInterview, setCriteriaByInterview] = useState({});

  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [error, setError] = useState("");
  const [successMessage, setSuccessMessage] = useState("");

  const [search, setSearch] = useState("");
  const [roundFilter, setRoundFilter] = useState("ALL");

  const [selectedInterview, setSelectedInterview] = useState(null);
  const [expandedEvaluations, setExpandedEvaluations] = useState({});
  const [collapsedGroups, setCollapsedGroups] = useState({});

  const [decisionComments, setDecisionComments] = useState("");
  const [decisionReason, setDecisionReason] = useState("");
  const [submittingDecision, setSubmittingDecision] = useState(false);

  /* -------------------------------------------------------
     LOAD INTERVIEWS, DYNAMIC CRITERIA, EVALUATIONS AND DECISIONS
  ------------------------------------------------------- */

  const loadData = useCallback(async (showRefresh = false) => {
    if (showRefresh) {
      setRefreshing(true);
    } else {
      setLoading(true);
    }

    setError("");

    try {
      // 1. Load all interviews.
      const interviewResponse = await callFirstAvailable([
        "getAllInterviews",
        "getRecruitmentInterviews",
        "getInterviews",
      ]);

      const interviewList = getArray(interviewResponse);

      // 2. Load individual interview details.
      const detailedInterviews = await Promise.all(
        interviewList.map(async (interview) => {
          const id = getInterviewId(interview);

          if (!id || typeof recruitmentApi.getInterview !== "function") {
            return interview;
          }

          try {
            const detailResponse = await recruitmentApi.getInterview(id);
            const details = unwrapApiData(detailResponse);

            return {
              ...interview,
              ...(details && typeof details === "object" ? details : {}),
            };
          } catch (detailError) {
            console.warn(
              `Could not load interview details for ${id}:`,
              detailError,
            );

            return interview;
          }
        }),
      );

      // 3. Load dynamic criteria from each vacancy's assigned template version.
      //
      // Cache template versions by vacancy ID so multiple interviews
      // for the same vacancy do not repeat the same API requests.
      const templateVersionCache = new Map();

      const criteriaResults = await Promise.all(
        detailedInterviews.map(async (interview) => {
          const interviewId = getInterviewId(interview);

          const vacancyId = getValue(
            interview?.vacancyId,
            interview?.vacancy?.id,
            interview?.jobVacancyId,
            interview?.jobVacancy?.id,
            interview?.application?.vacancyId,
            interview?.application?.vacancy?.id,
          );

          if (!interviewId) {
            return null;
          }

          if (!vacancyId) {
            console.warn(
              `Vacancy ID not found for interview ${interviewId}.`,
            );

            return [String(interviewId), []];
          }

          try {
            const vacancyKey = String(vacancyId);

            let versionPromise = templateVersionCache.get(vacancyKey);

            if (!versionPromise) {
              versionPromise = (async () => {
                // Get the template assigned to this vacancy.
                const assignmentResponse =
                  await recruitmentApi.getVacancyInterviewTemplate(
                    vacancyId,
                  );

                const assignmentData = unwrapApiData(assignmentResponse);

                // The confirmed assignment response contains templateVersionId.
                const versionId = assignmentData?.templateVersionId;

                if (!versionId) {
                  console.warn(
                    `No template version assigned to vacancy ${vacancyId}.`,
                    assignmentData,
                  );

                  return [];
                }

                // Fetch the exact version assigned to the vacancy.
                const versionResponse =
                  await recruitmentApi.getInterviewTemplateVersion(
                    versionId,
                  );

                const versionData = unwrapApiData(versionResponse);

                // Return the rounds from the assigned template version.
                return Array.isArray(versionData?.rounds)
                  ? versionData.rounds
                  : [];
              })();

              templateVersionCache.set(vacancyKey, versionPromise);
            }

            const templateRounds = await versionPromise;

            // Find the template round matching this interview.
            const currentRound = templateRounds.find(
              (round) =>
                normalizeRoundName(round?.roundName) ===
                normalizeRoundName(getRoundName(interview)),
            );

            if (
              !currentRound ||
              !Array.isArray(currentRound.criteria)
            ) {
              console.warn(
                `No matching template criteria found for interview ${interviewId}.`,
                {
                  interviewRound: getRoundName(interview),
                  availableTemplateRounds: templateRounds.map(
                    (round) => round.roundName,
                  ),
                },
              );

              return [String(interviewId), []];
            }

            // Convert backend criteria into the format used by the UI.
            const criteria = [...currentRound.criteria]
              .sort(
                (a, b) =>
                  (a.displayOrder ?? 0) - (b.displayOrder ?? 0),
              )
              .map((criterion) => ({
                key: criterion.criteriaKey,
                label: criterion.criteriaName,
                description: criterion.description || "",
                required: criterion.required,
                displayOrder: criterion.displayOrder,
              }))
              .filter(
                (criterion) => criterion.key && criterion.label,
              );

            console.log(
              `Dynamic criteria loaded for interview ${interviewId}:`,
              criteria,
            );

            return [String(interviewId), criteria];
          } catch (criteriaError) {
            console.error(
              `Could not load template criteria for interview ${interviewId}:`,
              criteriaError,
            );

            return [String(interviewId), []];
          }
        }),
      );

      // Store criteria separately for each interview.
      setCriteriaByInterview(
        Object.fromEntries(criteriaResults.filter(Boolean)),
      );

      setInterviews(detailedInterviews);

      const completedInterviews =
        detailedInterviews.filter(isCompleted);

      // 4. Load evaluations for completed interviews.
      const evaluationResults = await Promise.all(
        completedInterviews.map(async (interview) => {
          const id = getInterviewId(interview);

          if (!id) return null;

          try {
            const response =
              await recruitmentApi.getInterviewEvaluations(id);

            return [String(id), getArray(response)];
          } catch (evaluationError) {
            console.error(
              `Could not load evaluations for interview ${id}:`,
              evaluationError,
            );

            return [String(id), []];
          }
        }),
      );

      // 5. Load manager decisions.
      const decisionResults = await Promise.all(
        completedInterviews.map(async (interview) => {
          const id = getInterviewId(interview);

          if (
            !id ||
            typeof recruitmentApi.getInterviewDecision !== "function"
          ) {
            return id ? [String(id), null] : null;
          }

          try {
            const response =
              await recruitmentApi.getInterviewDecision(id);

            const decisionData = unwrapApiData(response);

            return [String(id), decisionData ?? null];
          } catch (decisionError) {
            const status = getHttpStatus(decisionError);

            if (status === 404) {
              return [String(id), null];
            }

            console.error(
              `Could not load manager decision for interview ${id}:`,
              decisionError,
            );

            return [
              String(id),
              {
                _loadError: true,
                message: getErrorMessage(decisionError),
              },
            ];
          }
        }),
      );

      setEvaluationsByInterview(
        Object.fromEntries(evaluationResults.filter(Boolean)),
      );

      setDecisionsByInterview(
        Object.fromEntries(decisionResults.filter(Boolean)),
      );
    } catch (loadError) {
      console.error("Failed to load interview review data:", loadError);
      setError(getErrorMessage(loadError));
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  /* -------------------------------------------------------
     FILTER AND SORT INTERVIEWS
  ------------------------------------------------------- */

  const reviewableInterviews = useMemo(() => {
    return interviews
      .filter(isCompleted)
      .sort((a, b) => {
        const aRound = ROUND_ORDER.findIndex(
          (round) =>
            normalizeRoundName(round) ===
            normalizeRoundName(getRoundName(a)),
        );

        const bRound = ROUND_ORDER.findIndex(
          (round) =>
            normalizeRoundName(round) ===
            normalizeRoundName(getRoundName(b)),
        );

        const safeA = aRound === -1 ? ROUND_ORDER.length : aRound;
        const safeB = bRound === -1 ? ROUND_ORDER.length : bRound;

        return safeA - safeB;
      });
  }, [interviews]);

  const filteredInterviews = useMemo(() => {
    return reviewableInterviews.filter((interview) => {
      const id = getInterviewId(interview);

      const candidateName = String(
        getCandidateName(interview),
      ).toLowerCase();

      const vacancyName = String(
        getVacancyName(interview),
      ).toLowerCase();

      const round = normalizeRoundName(getRoundName(interview));

      const matchesSearch =
        candidateName.includes(search.toLowerCase()) ||
        vacancyName.includes(search.toLowerCase());

      const matchesRound =
        roundFilter === "ALL" ||
        round === normalizeRoundName(roundFilter);

      return matchesSearch && matchesRound && Boolean(id);
    });
  }, [reviewableInterviews, search, roundFilter]);

  const vacancyGroups = useMemo(() => {
    const groups = new Map();

    filteredInterviews.forEach((interview) => {
      const title = getVacancyName(interview);
      const vacancyId = getValue(
        interview?.vacancyId,
        interview?.vacancy?.id,
        interview?.jobVacancyId,
        interview?.jobVacancy?.id,
      );
      const key = String(vacancyId ?? title);

      if (!groups.has(key)) {
        groups.set(key, {
          key,
          title,
          department: getValue(
            interview?.department,
            interview?.vacancy?.department,
            interview?.jobVacancy?.department,
            "Department not specified",
          ),
          rows: [],
        });
      }

      groups.get(key).rows.push(interview);
    });

    return Array.from(groups.values());
  }, [filteredInterviews]);

  const expandAllGroups = () => setCollapsedGroups({});

  const collapseAllGroups = () => {
    setCollapsedGroups(
      Object.fromEntries(vacancyGroups.map((group) => [group.key, true])),
    );
  };

  /* -------------------------------------------------------
     SELECTED INTERVIEW DATA
  ------------------------------------------------------- */

  const selectedId = selectedInterview
    ? String(getInterviewId(selectedInterview))
    : null;

  const selectedEvaluations = selectedId
    ? evaluationsByInterview[selectedId] || []
    : [];

  const selectedCriteria = selectedId
    ? criteriaByInterview[selectedId] || []
    : [];

  const decision = selectedId
    ? decisionsByInterview[selectedId]
    : null;

  const evaluationCompletion = selectedInterview
    ? checkEvaluationCompletion(
        selectedInterview,
        selectedEvaluations,
      )
    : {
        complete: false,
        assignedCount: 0,
        submittedCount: 0,
        message: "",
      };

  const allEvaluationsSubmitted = evaluationCompletion.complete;

  const decisionStatus = String(
    decision?.decision || decision?.status || "",
  ).toUpperCase();

  const decisionLoadError = Boolean(decision?._loadError);

  const alreadyDecided =
    decisionStatus === "APPROVED" ||
    decisionStatus === "REJECTED";

  /* -------------------------------------------------------
     MODAL FUNCTIONS
  ------------------------------------------------------- */

  const toggleEvaluation = (id) => {
    setExpandedEvaluations((previous) => ({
      ...previous,
      [id]: !previous[id],
    }));
  };

  const openReview = (interview) => {
    setSelectedInterview(interview);
    setDecisionComments("");
    setDecisionReason("");
    setExpandedEvaluations({});
    setSuccessMessage("");
    setError("");
  };

  const closeReview = () => {
    if (submittingDecision) return;

    setSelectedInterview(null);
    setDecisionComments("");
    setDecisionReason("");
  };

  /* -------------------------------------------------------
     MANAGER APPROVE / REJECT
  ------------------------------------------------------- */

  const submitManagerDecision = async (managerDecision) => {
    if (!selectedInterview || submittingDecision) return;

    if (decisionLoadError) {
      setError(
        "The existing manager decision could not be loaded. Refresh the page before making another decision.",
      );
      return;
    }

    if (!allEvaluationsSubmitted) {
      setError(
        "You cannot make a decision until all assigned interviewers submit their evaluations.",
      );
      return;
    }

    if (alreadyDecided) {
      setError(
        "A manager decision has already been recorded for this round.",
      );
      return;
    }

    if (
      managerDecision === "REJECTED" &&
      !decisionReason.trim()
    ) {
      setError("Please enter a reason for rejecting this candidate.");
      return;
    }

    const interviewId = getInterviewId(selectedInterview);

    const payload = {
      decision: managerDecision,
      comments:
        managerDecision === "REJECTED"
          ? decisionReason.trim()
          : decisionComments.trim(),
    };

    setSubmittingDecision(true);
    setError("");
    setSuccessMessage("");

    try {
      await callFirstAvailable(
        [
          "decideInterviewRound",
          "submitInterviewDecision",
          "createInterviewDecision",
          "saveInterviewDecision",
          "approveInterviewRound",
        ],
        interviewId,
        payload,
      );

      setSuccessMessage(
        managerDecision === "APPROVED"
          ? "Interview round approved successfully. The next round can now be scheduled."
          : "Candidate rejected successfully.",
      );

      await loadData(true);

      setSelectedInterview(null);
      setDecisionComments("");
      setDecisionReason("");
    } catch (decisionError) {
      console.error(
        "Failed to submit manager decision:",
        decisionError,
      );

      setError(getErrorMessage(decisionError));
    } finally {
      setSubmittingDecision(false);
    }
  };

  /* -------------------------------------------------------
     STATUS HELPERS
  ------------------------------------------------------- */

  const getEvaluationStatus = (interview) => {
    const id = String(getInterviewId(interview));
    const evaluations = evaluationsByInterview[id] || [];

    return checkEvaluationCompletion(interview, evaluations);
  };

  const getDecisionLabel = (interview) => {
    const id = String(getInterviewId(interview));
    const currentDecision = decisionsByInterview[id];

    if (currentDecision?._loadError) {
      return "Unable to Load";
    }

    if (!currentDecision) {
      return "Pending Review";
    }

    const value = String(
      currentDecision.decision || currentDecision.status || "",
    ).toUpperCase();

    if (value === "APPROVED") return "Approved";
    if (value === "REJECTED") return "Rejected";

    return "Pending Review";
  };

  /* =======================================================
     UI
  ======================================================= */

  return (
    <PageLayout
      role="recruiter"
      activePage="Evaluation Review"
      title="Interview Evaluation Review"
      subtitle="Review interviewer feedback and approve candidates for the next round"
      actions={
        <button
          type="button"
          onClick={() => loadData(true)}
          disabled={refreshing || loading}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-xl border border-slate-200 bg-white text-slate-700 text-sm font-semibold hover:bg-slate-50 disabled:opacity-60"
        >
          <RefreshCw size={16} className={refreshing ? "animate-spin" : ""} />
          Refresh
        </button>
      }
    >
      <>
        <div className="space-y-6">
          {/* Error message */}
          {error && (
            <div className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm font-medium text-red-700">
              <AlertCircle
                size={19}
                className="mt-0.5 shrink-0"
              />

              <span>{error}</span>

              <button
                type="button"
                onClick={() => setError("")}
                className="ml-auto"
                aria-label="Close error"
              >
                <X size={17} />
              </button>
            </div>
          )}

          {/* Success message */}
          {successMessage && (
            <div className="flex items-start gap-3 rounded-lg border border-green-200 bg-green-50 p-4 text-sm text-green-700">
              <CheckCircle2
                size={19}
                className="mt-0.5 shrink-0"
              />

              <span>{successMessage}</span>

              <button
                type="button"
                onClick={() => setSuccessMessage("")}
                className="ml-auto"
                aria-label="Close message"
              >
                <X size={17} />
              </button>
            </div>
          )}

          {/* Summary cards */}
          <StatCardGrid cols={3}>
            <StatCard
              label="Completed Interviews"
              value={reviewableInterviews.length}
              caption="Rounds finished"
              icon={CalendarDays}
              tone="primary"
            />
            <StatCard
              label="Awaiting Manager Review"
              value={reviewableInterviews.filter(
                (interview) => getDecisionLabel(interview) === "Pending Review",
              ).length}
              caption="Need a decision"
              icon={Clock}
              tone="amber"
            />
            <StatCard
              label="Approved Rounds"
              value={reviewableInterviews.filter(
                (interview) => getDecisionLabel(interview) === "Approved",
              ).length}
              caption="Moved forward"
              icon={CheckCircle2}
              tone="green"
            />
          </StatCardGrid>

          {/* Filters */}
          <FilterBar
            search={search}
            onSearchChange={setSearch}
            searchPlaceholder="Search candidate or vacancy..."
            filters={[
              {
                id: "round",
                label: "Round",
                value: roundFilter,
                onChange: setRoundFilter,
                allLabel: "All rounds",
                allValue: "ALL",
                options: ROUND_ORDER,
              },
            ]}
            count={filteredInterviews.length}
            countLabel="interview"
            onExpandAll={filteredInterviews.length > 0 ? expandAllGroups : undefined}
            onCollapseAll={filteredInterviews.length > 0 ? collapseAllGroups : undefined}
            hasActiveFilters={search !== "" || roundFilter !== "ALL"}
            onReset={() => {
              setSearch("");
              setRoundFilter("ALL");
            }}
          />

          {/* Interview list */}
          <div>
            {loading ? (
              <div className="flex items-center justify-center gap-3 p-12 text-sm text-slate-500">
                <RefreshCw className="animate-spin" size={19} />
                Loading interview reviews...
              </div>
            ) : filteredInterviews.length === 0 ? (
              <div className="p-12 text-center">
                <ClipboardCheck
                  size={36}
                  className="mx-auto text-slate-300"
                />

                <h3 className="mt-3 font-semibold text-slate-700">
                  No completed interviews found
                </h3>

                <p className="mt-1 text-sm text-slate-500">
                  Completed interviews will appear here for manager review.
                </p>
              </div>
            ) : (
              <div>
                <div className="space-y-4">
                  {vacancyGroups.map((group) => {
                    const expanded = !collapsedGroups[group.key];
                    const pendingCount = group.rows.filter(
                      (interview) =>
                        getDecisionLabel(interview) === "Pending Review",
                    ).length;
                    const approvedCount = group.rows.filter(
                      (interview) =>
                        getDecisionLabel(interview) === "Approved",
                    ).length;

                    return (
                      <VacancyGroupCard
                        key={group.key}
                        title={group.title}
                        department={group.department}
                        meta={`${group.rows.length} ${
                          group.rows.length === 1 ? "candidate" : "candidates"
                        }`}
                        badges={[
                          {
                            label: `${pendingCount} awaiting decision`,
                            tone: "amber",
                          },
                          { label: `${approvedCount} approved`, tone: "green" },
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
                          <table className="w-full min-w-[800px] text-left text-sm text-slate-600">
                            <thead className="border-b border-slate-200 bg-slate-50/80 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                              <tr>
                                <th className="whitespace-nowrap px-4 py-3 font-semibold">
                                  Candidate
                                </th>
                                <th className="whitespace-nowrap px-4 py-3 font-semibold">
                                  Round
                                </th>
                                <th className="whitespace-nowrap px-4 py-3 font-semibold">
                                  Evaluations
                                </th>
                                <th className="whitespace-nowrap px-4 py-3 font-semibold">
                                  Decision
                                </th>
                                <th className="whitespace-nowrap px-4 py-3 text-right font-semibold">
                                  Action
                                </th>
                              </tr>
                            </thead>
                            <tbody className="divide-y divide-slate-100">
                              {group.rows.map((interview) => {
                                const id = String(getInterviewId(interview));
                                const evaluationStatus =
                                  getEvaluationStatus(interview);
                                const managerDecision =
                                  getDecisionLabel(interview);

                                return (
                                  <tr
                                    key={id}
                                    className="transition-colors duration-150 hover:bg-slate-50/80"
                                  >
                                    <td className="whitespace-nowrap px-4 py-3.5">
                                      <div className="flex items-center gap-3">
                                        <div
                                          className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-xl ${avatarColorClass(getCandidateName(interview))} text-xs font-bold text-white shadow-sm`}
                                        >
                                          {getCandidateName(interview)
                                            .split(/\s+/)
                                            .map((part) => part[0])
                                            .filter(Boolean)
                                            .slice(0, 2)
                                            .join("")
                                            .toUpperCase()}
                                        </div>
                                        <span className="font-semibold text-slate-800">
                                          {getCandidateName(interview)}
                                        </span>
                                      </div>
                                    </td>
                                    <td className="whitespace-nowrap px-4 py-3.5">
                                      <span className="inline-flex whitespace-nowrap rounded-md bg-primary-50 px-2 py-1 text-xs font-semibold text-primary-700">
                                        {getRoundName(interview)}
                                      </span>
                                    </td>
                                    <td className="whitespace-nowrap px-4 py-3.5">
                                      <span
                                        className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${
                                          evaluationStatus.complete
                                            ? "border-green-200 bg-green-50 text-green-700"
                                            : "border-amber-200 bg-amber-50 text-amber-700"
                                        }`}
                                      >
                                        <span className="h-1.5 w-1.5 rounded-full bg-current" />
                                        {evaluationStatus.submittedCount}/
                                        {evaluationStatus.assignedCount} submitted
                                      </span>
                                    </td>
                                    <td className="whitespace-nowrap px-4 py-3.5">
                                      <span
                                        className={`inline-flex whitespace-nowrap rounded-full border px-2.5 py-1 text-xs font-bold shadow-xs ${
                                          managerDecision === "Approved"
                                            ? "border-green-200 bg-green-50 text-green-700"
                                            : managerDecision === "Rejected"
                                              ? "border-red-200 bg-red-50 text-red-700"
                                              : managerDecision === "Unable to Load"
                                                ? "border-red-200 bg-red-50 text-red-700"
                                                : "border-amber-200 bg-amber-50 text-amber-700"
                                        }`}
                                      >
                                        {managerDecision}
                                      </span>
                                    </td>
                                    <td className="whitespace-nowrap px-4 py-3.5 text-right">
                                      <ViewButton
                                        onClick={() => openReview(interview)}
                                        label="View Reviews"
                                      />
                                    </td>
                                  </tr>
                                );
                              })}
                            </tbody>
                          </table>
                        </div>
                      </VacancyGroupCard>
                    );
                  })}
                </div>
              </div>
            )}
          </div>
        </div>

        {/* =================================================
            EVALUATION REVIEW MODAL
        ================================================= */}

        {selectedInterview && (
          <RecruitmentModal
            open
            onClose={closeReview}
            size="2xl"
            title={getCandidateName(selectedInterview)}
            subtitle={`${getVacancyName(selectedInterview)} · ${getRoundName(selectedInterview)}`}
            footer={
              <ModalButton onClick={closeReview} disabled={submittingDecision}>
                Close
              </ModalButton>
            }
          >
            <div className="space-y-6">
              {/* Modal content */}
              <div className="space-y-6">
                {/* Interview summary */}
                <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                  <div className="rounded-lg bg-slate-50 p-4">
                    <p className="text-xs text-slate-500">
                      Interview Round
                    </p>

                    <p className="mt-1 font-semibold text-slate-800">
                      {getRoundName(selectedInterview)}
                    </p>
                  </div>

                  <div className="rounded-lg bg-slate-50 p-4">
                    <p className="text-xs text-slate-500">
                      Interview Date
                    </p>

                    <p className="mt-1 font-semibold text-slate-800">
                      {formatDate(
                        getValue(
                          selectedInterview.interviewDateTime,
                          selectedInterview.scheduledAt,
                          selectedInterview.interviewDate,
                        ),
                      )}
                    </p>
                  </div>

                  <div className="rounded-lg bg-slate-50 p-4">
                    <p className="text-xs text-slate-500">
                      Submitted Evaluations
                    </p>

                    <p className="mt-1 font-semibold text-slate-800">
                      {evaluationCompletion.submittedCount} /{" "}
                      {evaluationCompletion.assignedCount}
                    </p>
                  </div>
                </div>

                {/* Interviewer evaluations */}
                <div>
                  <div className="mb-3 flex items-center justify-between">
                    <h3 className="font-bold text-slate-900">
                      Interviewer Evaluation Forms
                    </h3>

                    <span className="text-xs text-slate-500">
                      {selectedEvaluations.length} evaluation(s)
                    </span>
                  </div>

                  {selectedEvaluations.length === 0 ? (
                    <div className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
                      No evaluation records were returned for this
                      interview. Check the evaluation API response and
                      assigned interviewers.
                    </div>
                  ) : (
                    <div className="space-y-3">
                      {selectedEvaluations.map((evaluation, index) => {
                        const evaluationId =
                          evaluation.id ||
                          evaluation.evaluationId ||
                          index;

                        const submitted = isSubmitted(evaluation);

                        const expanded =
                          expandedEvaluations[evaluationId] ?? true;

                        // Get criteria loaded for this specific interview.
                        const roundCriteria = selectedCriteria;

                        return (
                          <div
                            key={evaluationId}
                            className="overflow-hidden rounded-xl border border-slate-200"
                          >
                            {/* Evaluation header */}
                            <button
                              type="button"
                              onClick={() =>
                                toggleEvaluation(evaluationId)
                              }
                              className="flex w-full items-center justify-between gap-3 bg-slate-50 p-4 text-left hover:bg-slate-100"
                            >
                              <div className="flex items-center gap-3">
                                <div className="flex h-10 w-10 items-center justify-center rounded-full bg-primary-100 text-primary-700">
                                  <UserRound size={19} />
                                </div>

                                <div>
                                  <p className="font-semibold text-slate-900">
                                    {getInterviewerName(evaluation)}
                                  </p>

                                  <div className="mt-1 flex items-center gap-2">
                                    <span
                                      className={`rounded-full px-2 py-0.5 text-xs font-semibold ${
                                        submitted
                                          ? "bg-green-100 text-green-700"
                                          : "bg-amber-100 text-amber-700"
                                      }`}
                                    >
                                      {submitted
                                        ? "Submitted"
                                        : "Not submitted"}
                                    </span>

                                    <span className="text-xs text-slate-500">
                                      {formatDate(
                                        evaluation.submittedAt ||
                                          evaluation.updatedAt,
                                      )}
                                    </span>
                                  </div>
                                </div>
                              </div>

                              {expanded ? (
                                <ChevronUp
                                  size={19}
                                  className="shrink-0 text-slate-500"
                                />
                              ) : (
                                <ChevronDown
                                  size={19}
                                  className="shrink-0 text-slate-500"
                                />
                              )}
                            </button>

                            {/* Evaluation details */}
                            {expanded && (
                              <div className="space-y-5 p-4 sm:p-5">
                                {/* Scores */}
                                <div>
                                  <h4 className="mb-3 text-sm font-semibold text-slate-800">
                                    Evaluation Scores
                                  </h4>

                                  {roundCriteria.length === 0 ? (
                                    <div className="rounded-lg border border-amber-200 bg-amber-50 p-4 text-sm text-amber-800">
                                      Could not load dynamic evaluation
                                      criteria for this interview round:
                                      {" "}
                                      {getRoundName(selectedInterview)}.
                                      Please check the browser console for
                                      template-loading errors.
                                    </div>
                                  ) : (
                                    <div className="space-y-3">
                                      {roundCriteria.map((criterion) => {
                                        const score = getScore(
                                          evaluation,
                                          criterion,
                                        );

                                        const numericScore = Number(score);

                                        const validScore =
                                          score !== "—" &&
                                          Number.isFinite(numericScore) &&
                                          numericScore >= 1 &&
                                          numericScore <= 5;

                                        return (
                                          <div
                                            key={criterion.key}
                                            className="flex flex-col gap-2 rounded-lg border border-slate-100 p-3 sm:flex-row sm:items-center sm:justify-between"
                                          >
                                            <div>
                                              <span className="text-sm font-medium text-slate-700">
                                                {criterion.label}
                                              </span>

                                              {criterion.description && (
                                                <p className="mt-1 text-xs text-slate-500">
                                                  {criterion.description}
                                                </p>
                                              )}
                                            </div>

                                            <div className="flex items-center gap-3">
                                              <div className="flex gap-1">
                                                {[1, 2, 3, 4, 5].map(
                                                  (star) => (
                                                    <Star
                                                      key={star}
                                                      size={18}
                                                      className={
                                                        validScore &&
                                                        star <= numericScore
                                                          ? "fill-amber-400 text-amber-400"
                                                          : "text-slate-200"
                                                      }
                                                    />
                                                  ),
                                                )}
                                              </div>

                                              <span className="w-10 text-right text-sm font-bold text-slate-800">
                                                {validScore
                                                  ? `${numericScore}/5`
                                                  : "—"}
                                              </span>
                                            </div>
                                          </div>
                                        );
                                      })}
                                    </div>
                                  )}
                                </div>

                                {/* Strengths and improvement areas */}
                                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                                  <div className="rounded-lg bg-green-50 p-4">
                                    <h4 className="text-xs font-bold uppercase text-green-800">
                                      Strengths
                                    </h4>

                                    <p className="mt-2 whitespace-pre-wrap text-sm text-green-900">
                                      {getEvaluationStrengths(evaluation)}
                                    </p>
                                  </div>

                                  <div className="rounded-lg bg-amber-50 p-4">
                                    <h4 className="text-xs font-bold uppercase text-amber-800">
                                      Areas for Improvement
                                    </h4>

                                    <p className="mt-2 whitespace-pre-wrap text-sm text-amber-900">
                                      {getEvaluationWeaknesses(evaluation)}
                                    </p>
                                  </div>
                                </div>

                                {/* Feedback */}
                                <div className="rounded-lg border border-slate-200 p-4">
                                  <div className="flex items-center gap-2">
                                    <MessageSquare
                                      size={16}
                                      className="text-slate-500"
                                    />

                                    <h4 className="text-sm font-semibold text-slate-800">
                                      Interviewer Feedback
                                    </h4>
                                  </div>

                                  <p className="mt-2 whitespace-pre-wrap text-sm leading-6 text-slate-600">
                                    {getEvaluationFeedback(evaluation)}
                                  </p>
                                </div>

                                {/* Interviewer recommendation */}
                                <div className="flex flex-wrap items-center gap-2">
                                  <span className="text-sm font-medium text-slate-600">
                                    Interviewer Recommendation:
                                  </span>

                                  <span className="rounded-full bg-primary-50 px-3 py-1 text-sm font-semibold text-primary-700">
                                    {getRecommendation(evaluation)}
                                  </span>
                                </div>
                              </div>
                            )}
                          </div>
                        );
                      })}
                    </div>
                  )}
                </div>

                {/* Manager decision */}
                <div className="rounded-xl border border-primary-200 bg-primary-50/50 p-4 sm:p-5">
                  <h3 className="font-bold text-slate-900">
                    Recruitment Manager Decision
                  </h3>

                  <p className="mt-1 text-sm text-slate-600">
                    Review all submitted evaluations before approving
                    or rejecting this interview round. The manager
                    decision is independent of interviewer recommendations.
                  </p>

                  {/* Decision loading error */}
                  {decisionLoadError && (
                    <div className="mt-4 rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
                      The existing manager decision could not be loaded:
                      {" "}
                      {decision.message} Refresh the page before making
                      a decision.
                    </div>
                  )}

                  {/* Approved decision */}
                  {decisionStatus === "APPROVED" && (
                    <div className="mt-4 flex items-start gap-3 rounded-lg border border-green-200 bg-green-50 p-4 text-sm text-green-800">
                      <CheckCircle2 size={19} className="shrink-0" />

                      <div>
                        <p className="font-semibold">
                          This round has been approved.
                        </p>

                        <p className="mt-1">
                          The candidate is allowed to proceed to the next
                          interview round.
                        </p>

                        {decision?.comments && (
                          <p className="mt-2">
                            Manager comments: {decision.comments}
                          </p>
                        )}
                      </div>
                    </div>
                  )}

                  {/* Rejected decision */}
                  {decisionStatus === "REJECTED" && (
                    <div className="mt-4 flex items-start gap-3 rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-800">
                      <XCircle size={19} className="shrink-0" />

                      <div>
                        <p className="font-semibold">
                          This candidate has been rejected.
                        </p>

                        <p className="mt-1">
                          {decision?.comments ||
                            decision?.reason ||
                            "No rejection reason was provided."}
                        </p>
                      </div>
                    </div>
                  )}

                  {/* Decision form */}
                  {!alreadyDecided && (
                    <>
                      {!allEvaluationsSubmitted && (
                        <div className="mt-4 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-800">
                          <AlertCircle
                            size={18}
                            className="mt-0.5 shrink-0"
                          />

                          <div>
                            <p className="font-semibold">
                              Waiting for all interviewer evaluations.
                            </p>

                            <p className="mt-1">
                              {evaluationCompletion.message} Approval
                              and rejection are disabled until all assigned
                              interviewers have submitted.
                            </p>
                          </div>
                        </div>
                      )}

                      <div className="mt-4">
                        <label className="mb-2 block text-sm font-medium text-slate-700">
                          Manager Comments
                        </label>

                        <textarea
                          rows={3}
                          value={decisionComments}
                          onChange={(event) =>
                            setDecisionComments(event.target.value)
                          }
                          placeholder="Add your review comments..."
                          className="w-full rounded-lg border border-slate-300 bg-white p-3 text-sm outline-none focus:border-primary-500 focus:ring-2 focus:ring-primary-100"
                        />
                      </div>

                      <div className="mt-4">
                        <label className="mb-2 block text-sm font-medium text-slate-700">
                          Rejection Reason
                        </label>

                        <textarea
                          rows={2}
                          value={decisionReason}
                          onChange={(event) =>
                            setDecisionReason(event.target.value)
                          }
                          placeholder="Required only if you reject the candidate..."
                          className="w-full rounded-lg border border-slate-300 bg-white p-3 text-sm outline-none focus:border-primary-500 focus:ring-2 focus:ring-primary-100"
                        />
                      </div>

                      <div className="mt-5 flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
                        <button
                          type="button"
                          onClick={() =>
                            submitManagerDecision("REJECTED")
                          }
                          disabled={
                            submittingDecision ||
                            decisionLoadError ||
                            !allEvaluationsSubmitted ||
                            !decisionReason.trim()
                          }
                          className="inline-flex items-center justify-center gap-2 rounded-lg border border-red-300 bg-white px-4 py-2.5 text-sm font-semibold text-red-700 hover:bg-red-50 disabled:cursor-not-allowed disabled:opacity-50"
                        >
                          <XCircle size={17} />
                          Reject Candidate
                        </button>

                        <button
                          type="button"
                          onClick={() =>
                            submitManagerDecision("APPROVED")
                          }
                          disabled={
                            submittingDecision ||
                            decisionLoadError ||
                            !allEvaluationsSubmitted
                          }
                          className="inline-flex items-center justify-center gap-2 rounded-lg bg-green-600 px-4 py-2.5 text-sm font-semibold text-white hover:bg-green-700 disabled:cursor-not-allowed disabled:opacity-50"
                        >
                          {submittingDecision ? (
                            <RefreshCw
                              size={17}
                              className="animate-spin"
                            />
                          ) : (
                            <CheckCircle2 size={17} />
                          )}

                          Approve & Proceed
                        </button>
                      </div>
                    </>
                  )}
                </div>
              </div>
            </div>
          </RecruitmentModal>
        )}
      </>
    </PageLayout>
  );
}
