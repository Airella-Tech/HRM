import React, { useCallback, useEffect, useState } from "react";
import {
  Plus,
  Trash2,
  Edit,
  Eye,
  X,
  Save,
  ClipboardList,
  Clock,
  Layers,
  RefreshCw,
  Power,
  ChevronDown,
  ChevronUp,
  AlertCircle,
  CheckCircle,
} from "lucide-react";

import { PageLayout } from "../../components/PageLayout";
import { recruitmentApi } from "../../services/api";
import StatCard from "../../components/StatCard";

const createEmptyCriteria = (displayOrder = 1) => ({
  criteriaKey: "",
  criteriaName: "",
  description: "",
  required: true,
  displayOrder,
});

const createEmptyRound = (roundOrder = 1) => ({
  roundName: "",
  roundOrder,
  durationMinutes: 60,
  criteria: [createEmptyCriteria()],
});

const createEmptyTemplate = () => ({
  name: "",
  description: "",
  rounds: [createEmptyRound()],
});

const getErrorMessage = (error) => {
  if (typeof error === "string") return error;

  return (
    error?.response?.data?.message ||
    error?.message ||
    "Something went wrong. Please try again."
  );
};

const normalizeList = (response) => {
  if (Array.isArray(response)) return response;
  if (Array.isArray(response?.content)) return response.content;
  if (Array.isArray(response?.data)) return response.data;
  if (Array.isArray(response?.data?.content)) return response.data.content;

  return [];
};

const normalizeTemplateForForm = (template) => ({
  name: template.name || "",
  description: template.description || "",
  rounds: (template.rounds || [])
    .sort((a, b) => a.roundOrder - b.roundOrder)
    .map((round, index) => ({
      roundName: round.roundName || "",
      roundOrder: index + 1,
      durationMinutes: round.durationMinutes || 60,
      criteria: (round.criteria || [])
        .sort((a, b) => a.displayOrder - b.displayOrder)
        .map((criteria, criteriaIndex) => ({
          criteriaKey: criteria.criteriaKey || "",
          criteriaName: criteria.criteriaName || "",
          description: criteria.description || "",
          required: criteria.required ?? true,
          displayOrder: criteriaIndex + 1,
        })),
    })),
});

const InterviewTemplates = () => {
  const [templates, setTemplates] = useState([]);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const [showForm, setShowForm] = useState(false);
  const [editingTemplateId, setEditingTemplateId] = useState(null);
  const [formData, setFormData] = useState(createEmptyTemplate());

  const [viewingTemplate, setViewingTemplate] = useState(null);
  const [expandedRounds, setExpandedRounds] = useState({});

  const loadTemplates = useCallback(async () => {
    try {
      setLoading(true);
      setError("");

      const response = await recruitmentApi.getInterviewTemplates();
      setTemplates(normalizeList(response));
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadTemplates();
  }, [loadTemplates]);

  const resetForm = () => {
    setFormData(createEmptyTemplate());
    setEditingTemplateId(null);
    setShowForm(false);
    setError("");
  };

  const openCreateForm = () => {
    setFormData(createEmptyTemplate());
    setEditingTemplateId(null);
    setError("");
    setShowForm(true);
  };

  const openEditForm = (template) => {
    setFormData(normalizeTemplateForForm(template));
    setEditingTemplateId(template.templateId);
    setError("");
    setShowForm(true);
  };

  const updateTemplateField = (field, value) => {
    setFormData((previous) => ({
      ...previous,
      [field]: value,
    }));
  };

  const updateRoundField = (roundIndex, field, value) => {
    setFormData((previous) => ({
      ...previous,
      rounds: previous.rounds.map((round, index) =>
        index === roundIndex ? { ...round, [field]: value } : round,
      ),
    }));
  };

  const addRound = () => {
    setFormData((previous) => ({
      ...previous,
      rounds: [
        ...previous.rounds,
        createEmptyRound(previous.rounds.length + 1),
      ],
    }));
  };

  const removeRound = (roundIndex) => {
    setFormData((previous) => {
      const updatedRounds = previous.rounds
        .filter((_, index) => index !== roundIndex)
        .map((round, index) => ({
          ...round,
          roundOrder: index + 1,
        }));

      return {
        ...previous,
        rounds: updatedRounds,
      };
    });
  };

  const updateCriteriaField = (roundIndex, criteriaIndex, field, value) => {
    setFormData((previous) => ({
      ...previous,
      rounds: previous.rounds.map((round, index) => {
        if (index !== roundIndex) return round;

        return {
          ...round,
          criteria: round.criteria.map((criteria, cIndex) =>
            cIndex === criteriaIndex
              ? { ...criteria, [field]: value }
              : criteria,
          ),
        };
      }),
    }));
  };

  const addCriteria = (roundIndex) => {
    setFormData((previous) => ({
      ...previous,
      rounds: previous.rounds.map((round, index) => {
        if (index !== roundIndex) return round;

        return {
          ...round,
          criteria: [
            ...round.criteria,
            createEmptyCriteria(round.criteria.length + 1),
          ],
        };
      }),
    }));
  };

  const removeCriteria = (roundIndex, criteriaIndex) => {
    setFormData((previous) => ({
      ...previous,
      rounds: previous.rounds.map((round, index) => {
        if (index !== roundIndex) return round;

        return {
          ...round,
          criteria: round.criteria
            .filter((_, cIndex) => cIndex !== criteriaIndex)
            .map((criteria, cIndex) => ({
              ...criteria,
              displayOrder: cIndex + 1,
            })),
        };
      }),
    }));
  };

  const validateForm = () => {
    if (!formData.name.trim()) {
      return "Please enter a template name.";
    }

    if (formData.name.length > 150) {
      return "Template name cannot exceed 150 characters.";
    }

    if (formData.description.length > 1000) {
      return "Description cannot exceed 1000 characters.";
    }

    if (!formData.rounds.length) {
      return "Add at least one interview round.";
    }

    for (let i = 0; i < formData.rounds.length; i++) {
      const round = formData.rounds[i];

      if (!round.roundName.trim()) {
        return `Please enter a name for Round ${i + 1}.`;
      }

      if (round.roundName.length > 150) {
        return `Round ${i + 1} name cannot exceed 150 characters.`;
      }

      if (
        !Number.isInteger(Number(round.durationMinutes)) ||
        Number(round.durationMinutes) < 1 ||
        Number(round.durationMinutes) > 480
      ) {
        return `Round ${i + 1} duration must be between 1 and 480 minutes.`;
      }

      if (!round.criteria.length) {
        return `Add at least one criterion to Round ${i + 1}.`;
      }

      for (let j = 0; j < round.criteria.length; j++) {
        const criteria = round.criteria[j];

        if (!criteria.criteriaKey.trim()) {
          return `Enter a criteria key in Round ${i + 1}.`;
        }

        if (!/^[a-z][a-zA-Z0-9]*$/.test(criteria.criteriaKey)) {
          return `Criteria key "${criteria.criteriaKey}" must start with a lowercase letter and contain only letters and numbers.`;
        }

        if (criteria.criteriaKey.length > 100) {
          return "Criteria key cannot exceed 100 characters.";
        }

        if (!criteria.criteriaName.trim()) {
          return `Enter a criteria name in Round ${i + 1}.`;
        }

        if (criteria.criteriaName.length > 150) {
          return "Criteria name cannot exceed 150 characters.";
        }

        if (criteria.description.length > 500) {
          return "Criteria description cannot exceed 500 characters.";
        }
      }
    }

    return "";
  };

  const handleSubmit = async (event) => {
    event.preventDefault();

    const validationError = validateForm();

    if (validationError) {
      setError(validationError);
      return;
    }

    const payload = {
      name: formData.name.trim(),
      description: formData.description.trim(),
      rounds: formData.rounds.map((round, roundIndex) => ({
        roundName: round.roundName.trim(),
        roundOrder: roundIndex + 1,
        durationMinutes: Number(round.durationMinutes),
        criteria: round.criteria.map((criteria, criteriaIndex) => ({
          criteriaKey: criteria.criteriaKey.trim(),
          criteriaName: criteria.criteriaName.trim(),
          description: criteria.description.trim(),
          required: Boolean(criteria.required),
          displayOrder: criteriaIndex + 1,
        })),
      })),
    };

    try {
      setSaving(true);
      setError("");
      setSuccess("");

      if (editingTemplateId) {
        await recruitmentApi.updateInterviewTemplate(
          editingTemplateId,
          payload,
        );
        setSuccess("Interview template updated successfully.");
      } else {
        await recruitmentApi.createInterviewTemplate(payload);
        setSuccess("Interview template created successfully.");
      }

      resetForm();
      await loadTemplates();
    } catch (err) {
      setError(getErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  const handleDeactivate = async (template) => {
    const confirmed = window.confirm(
      `Are you sure you want to deactivate "${template.name}"?`,
    );

    if (!confirmed) return;

    try {
      setError("");
      setSuccess("");

      await recruitmentApi.deactivateInterviewTemplate(template.templateId);

      setSuccess("Interview template deactivated successfully.");
      await loadTemplates();
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const handleView = async (template) => {
    try {
      setError("");

      const response = await recruitmentApi.getInterviewTemplate(
        template.templateId,
      );

      setViewingTemplate(response?.data || response);
    } catch (err) {
      setError(getErrorMessage(err));
    }
  };

  const toggleRound = (roundIndex) => {
    setExpandedRounds((previous) => ({
      ...previous,
      [roundIndex]: !previous[roundIndex],
    }));
  };

  return (
    <PageLayout
      role="recruiter"
      activePage="Interview Templates"
      title="Interview Templates"
      subtitle="Create and manage reusable interview processes and evaluation criteria."
      actions={
        <button
          type="button"
          onClick={openCreateForm}
          className="inline-flex items-center gap-2 rounded-xl bg-primary-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm transition-colors hover:bg-primary-700"
        >
          <Plus size={18} />
          Create Template
        </button>
      }
    >
      <div className="space-y-6">
        {error && (
          <div className="flex items-start gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-700">
            <AlertCircle size={19} className="mt-0.5 shrink-0" />
            <span>{error}</span>
            <button
              type="button"
              onClick={() => setError("")}
              className="ml-auto"
            >
              <X size={17} />
            </button>
          </div>
        )}

        {success && (
          <div className="flex items-start gap-3 rounded-xl border border-green-200 bg-green-50 p-4 text-sm text-green-700">
            <CheckCircle size={19} className="mt-0.5 shrink-0" />
            <span>{success}</span>
            <button
              type="button"
              onClick={() => setSuccess("")}
              className="ml-auto"
            >
              <X size={17} />
            </button>
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
          <StatCard
            label="Total Templates"
            value={loading ? "-" : templates.length}
            caption="All interview templates"
            icon={ClipboardList}
            tone="primary"
          />

          <StatCard
            label="Active Templates"
            value={
              loading ? "-" : templates.filter((item) => item.active).length
            }
            caption="Available for vacancies"
            icon={CheckCircle}
            tone="green"
          />

          <StatCard
            label="Inactive Templates"
            value={
              loading ? "-" : templates.filter((item) => !item.active).length
            }
            caption="Deactivated templates"
            icon={Power}
            tone="slate"
          />
        </div>

        <div className="rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="flex flex-col gap-3 border-b border-slate-200 p-5 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-lg font-semibold text-slate-800">
                Interview Template List
              </h2>
              <p className="mt-1 text-sm text-slate-500">
                Manage your organization's interview templates.
              </p>
            </div>

            <button
              type="button"
              onClick={loadTemplates}
              disabled={loading}
              className="inline-flex items-center justify-center gap-2 rounded-lg border border-slate-200 px-4 py-2 text-sm font-medium text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50"
            >
              <RefreshCw size={16} className={loading ? "animate-spin" : ""} />
              Refresh
            </button>
          </div>

          {loading ? (
            <div className="flex items-center justify-center gap-3 p-12 text-sm text-slate-500">
              <RefreshCw size={19} className="animate-spin" />
              Loading interview templates...
            </div>
          ) : templates.length === 0 ? (
            <div className="p-12 text-center">
              <ClipboardList size={42} className="mx-auto text-slate-300" />
              <h3 className="mt-4 font-semibold text-slate-700">
                No interview templates yet
              </h3>
              <p className="mt-2 text-sm text-slate-500">
                Create your first template to configure interview rounds and
                evaluation criteria.
              </p>
              <button
                type="button"
                onClick={openCreateForm}
                className="mt-5 inline-flex items-center gap-2 rounded-xl bg-primary-600 px-5 py-2.5 text-sm font-semibold text-white hover:bg-primary-700"
              >
                <Plus size={17} />
                Create First Template
              </button>
            </div>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full min-w-[750px] text-left">
                <thead className="bg-slate-50 text-xs uppercase text-slate-500">
                  <tr>
                    <th className="px-5 py-4 font-semibold">Template</th>
                    <th className="px-5 py-4 font-semibold">Rounds</th>
                    <th className="px-5 py-4 font-semibold">Version</th>
                    <th className="px-5 py-4 font-semibold">Status</th>
                    <th className="px-5 py-4 text-right font-semibold">
                      Actions
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {templates.map((template) => (
                    <tr
                      key={template.templateId}
                      className="transition-colors hover:bg-slate-50"
                    >
                      <td className="px-5 py-4">
                        <p className="font-semibold text-slate-800">
                          {template.name}
                        </p>
                        <p className="mt-1 max-w-sm truncate text-sm text-slate-500">
                          {template.description || "No description"}
                        </p>
                      </td>

                      <td className="px-5 py-4 text-sm text-slate-600">
                        <span className="inline-flex items-center gap-2">
                          <Layers size={16} className="text-slate-400" />
                          {template.rounds?.length || 0} rounds
                        </span>
                      </td>

                      <td className="px-5 py-4 text-sm text-slate-600">
                        v{template.versionNumber ?? "-"}
                      </td>

                      <td className="px-5 py-4">
                        <span
                          className={`inline-flex rounded-full px-3 py-1 text-xs font-semibold ${
                            template.active
                              ? "bg-green-50 text-green-700"
                              : "bg-slate-100 text-slate-500"
                          }`}
                        >
                          {template.active ? "Active" : "Inactive"}
                        </span>
                      </td>

                      <td className="px-5 py-4">
                        <div className="flex items-center justify-end gap-2">
                          <button
                            type="button"
                            onClick={() => handleView(template)}
                            title="View template"
                            className="rounded-lg border border-slate-200 p-2 text-slate-600 transition-colors hover:bg-slate-100"
                          >
                            <Eye size={16} />
                          </button>

                          {template.active && (
                            <>
                              <button
                                type="button"
                                onClick={() => openEditForm(template)}
                                title="Edit template"
                                className="rounded-lg border border-slate-200 p-2 text-primary-600 transition-colors hover:bg-primary-50"
                              >
                                <Edit size={16} />
                              </button>

                              <button
                                type="button"
                                onClick={() => handleDeactivate(template)}
                                title="Deactivate template"
                                className="rounded-lg border border-slate-200 p-2 text-red-600 transition-colors hover:bg-red-50"
                              >
                                <Power size={16} />
                              </button>
                            </>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>

        {showForm && (
          <div className="fixed inset-0 z-50 flex items-start justify-center overflow-y-auto bg-slate-900/50 p-4 sm:p-6">
            <div className="my-auto w-full max-w-4xl rounded-2xl bg-white shadow-xl">
              <div className="sticky top-0 z-10 flex items-center justify-between rounded-t-2xl border-b border-slate-200 bg-white p-5">
                <div>
                  <h2 className="text-xl font-bold text-slate-800">
                    {editingTemplateId
                      ? "Edit Interview Template"
                      : "Create Interview Template"}
                  </h2>
                  <p className="mt-1 text-sm text-slate-500">
                    Configure the interview rounds and their evaluation
                    criteria.
                  </p>
                </div>

                <button
                  type="button"
                  onClick={resetForm}
                  className="rounded-lg p-2 text-slate-500 hover:bg-slate-100"
                >
                  <X size={21} />
                </button>
              </div>

              <form onSubmit={handleSubmit}>
                <div className="space-y-6 p-5">
                  <div className="grid grid-cols-1 gap-5">
                    <div>
                      <label className="mb-2 block text-sm font-semibold text-slate-700">
                        Template Name <span className="text-red-500">*</span>
                      </label>
                      <input
                        type="text"
                        maxLength={150}
                        value={formData.name}
                        onChange={(event) =>
                          updateTemplateField("name", event.target.value)
                        }
                        placeholder="e.g. Software Engineer Interview Process"
                        className="w-full rounded-xl border border-slate-200 px-4 py-3 text-sm outline-none transition focus:border-primary-500 focus:ring-2 focus:ring-primary-100"
                        required
                      />
                      <p className="mt-1 text-right text-xs text-slate-400">
                        {formData.name.length}/150
                      </p>
                    </div>

                    <div>
                      <label className="mb-2 block text-sm font-semibold text-slate-700">
                        Description
                      </label>
                      <textarea
                        rows={3}
                        maxLength={1000}
                        value={formData.description}
                        onChange={(event) =>
                          updateTemplateField("description", event.target.value)
                        }
                        placeholder="Describe when this interview template should be used..."
                        className="w-full resize-y rounded-xl border border-slate-200 px-4 py-3 text-sm outline-none transition focus:border-primary-500 focus:ring-2 focus:ring-primary-100"
                      />
                      <p className="mt-1 text-right text-xs text-slate-400">
                        {formData.description.length}/1000
                      </p>
                    </div>
                  </div>

                  <div className="flex items-center justify-between border-b border-slate-200 pb-3">
                    <div>
                      <h3 className="font-semibold text-slate-800">
                        Interview Rounds
                      </h3>
                      <p className="mt-1 text-sm text-slate-500">
                        Add the stages candidates must complete.
                      </p>
                    </div>

                    <button
                      type="button"
                      onClick={addRound}
                      className="inline-flex items-center gap-2 rounded-lg bg-primary-50 px-3 py-2 text-sm font-semibold text-primary-700 hover:bg-primary-100"
                    >
                      <Plus size={16} />
                      Add Round
                    </button>
                  </div>

                  {formData.rounds.map((round, roundIndex) => (
                    <div
                      key={roundIndex}
                      className="overflow-hidden rounded-xl border border-slate-200"
                    >
                      <div className="flex items-center justify-between bg-slate-50 p-4">
                        <button
                          type="button"
                          onClick={() => toggleRound(roundIndex)}
                          className="flex flex-1 items-center gap-3 text-left"
                        >
                          <span className="flex h-8 w-8 items-center justify-center rounded-lg bg-primary-100 text-sm font-bold text-primary-700">
                            {roundIndex + 1}
                          </span>
                          <div>
                            <p className="font-semibold text-slate-800">
                              {round.roundName || `Round ${roundIndex + 1}`}
                            </p>
                            <p className="text-xs text-slate-500">
                              {round.durationMinutes} minutes ·{" "}
                              {round.criteria.length} criteria
                            </p>
                          </div>
                        </button>

                        <div className="flex items-center gap-2">
                          {formData.rounds.length > 1 && (
                            <button
                              type="button"
                              onClick={() => removeRound(roundIndex)}
                              title="Remove round"
                              className="rounded-lg p-2 text-red-500 hover:bg-red-50"
                            >
                              <Trash2 size={17} />
                            </button>
                          )}

                          <button
                            type="button"
                            onClick={() => toggleRound(roundIndex)}
                            className="rounded-lg p-2 text-slate-500 hover:bg-slate-200"
                          >
                            {expandedRounds[roundIndex] === false ? (
                              <ChevronDown size={18} />
                            ) : (
                              <ChevronUp size={18} />
                            )}
                          </button>
                        </div>
                      </div>

                      {expandedRounds[roundIndex] !== false && (
                        <div className="space-y-5 p-4">
                          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                            <div>
                              <label className="mb-2 block text-sm font-medium text-slate-700">
                                Round Name *
                              </label>
                              <input
                                type="text"
                                maxLength={150}
                                value={round.roundName}
                                onChange={(event) =>
                                  updateRoundField(
                                    roundIndex,
                                    "roundName",
                                    event.target.value,
                                  )
                                }
                                placeholder="e.g. Technical Interview"
                                className="w-full rounded-lg border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-primary-500"
                                required
                              />
                            </div>

                            <div>
                              <label className="mb-2 block text-sm font-medium text-slate-700">
                                Duration (minutes) *
                              </label>
                              <div className="relative">
                                <Clock
                                  size={16}
                                  className="absolute left-3 top-3 text-slate-400"
                                />
                                <input
                                  type="number"
                                  min="1"
                                  max="480"
                                  value={round.durationMinutes}
                                  onChange={(event) =>
                                    updateRoundField(
                                      roundIndex,
                                      "durationMinutes",
                                      event.target.value,
                                    )
                                  }
                                  className="w-full rounded-lg border border-slate-200 py-2.5 pl-9 pr-3 text-sm outline-none focus:border-primary-500"
                                  required
                                />
                              </div>
                            </div>
                          </div>

                          <div className="flex items-center justify-between border-b border-slate-100 pb-3">
                            <div>
                              <h4 className="text-sm font-semibold text-slate-800">
                                Evaluation Criteria
                              </h4>
                              <p className="mt-1 text-xs text-slate-500">
                                Define what interviewers should evaluate.
                              </p>
                            </div>

                            <button
                              type="button"
                              onClick={() => addCriteria(roundIndex)}
                              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-3 py-2 text-xs font-semibold text-primary-700 hover:bg-primary-50"
                            >
                              <Plus size={14} />
                              Add Criteria
                            </button>
                          </div>

                          {round.criteria.map((criteria, criteriaIndex) => (
                            <div
                              key={criteriaIndex}
                              className="rounded-xl border border-slate-200 bg-slate-50/50 p-4"
                            >
                              <div className="mb-3 flex items-center justify-between">
                                <p className="text-sm font-semibold text-slate-700">
                                  Criteria {criteriaIndex + 1}
                                </p>

                                {round.criteria.length > 1 && (
                                  <button
                                    type="button"
                                    onClick={() =>
                                      removeCriteria(roundIndex, criteriaIndex)
                                    }
                                    className="rounded-lg p-1.5 text-red-500 hover:bg-red-50"
                                    title="Remove criteria"
                                  >
                                    <Trash2 size={16} />
                                  </button>
                                )}
                              </div>

                              <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                                <div>
                                  <label className="mb-1.5 block text-xs font-medium text-slate-600">
                                    Criteria Key *
                                  </label>
                                  <input
                                    type="text"
                                    maxLength={100}
                                    value={criteria.criteriaKey}
                                    onChange={(event) =>
                                      updateCriteriaField(
                                        roundIndex,
                                        criteriaIndex,
                                        "criteriaKey",
                                        event.target.value,
                                      )
                                    }
                                    placeholder="technicalKnowledge"
                                    className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none focus:border-primary-500"
                                    required
                                  />
                                  <p className="mt-1 text-xs text-slate-400">
                                    Start with a lowercase letter. Use letters
                                    and numbers only.
                                  </p>
                                </div>

                                <div>
                                  <label className="mb-1.5 block text-xs font-medium text-slate-600">
                                    Criteria Name *
                                  </label>
                                  <input
                                    type="text"
                                    maxLength={150}
                                    value={criteria.criteriaName}
                                    onChange={(event) =>
                                      updateCriteriaField(
                                        roundIndex,
                                        criteriaIndex,
                                        "criteriaName",
                                        event.target.value,
                                      )
                                    }
                                    placeholder="Technical Knowledge"
                                    className="w-full rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none focus:border-primary-500"
                                    required
                                  />
                                </div>

                                <div className="sm:col-span-2">
                                  <label className="mb-1.5 block text-xs font-medium text-slate-600">
                                    Description
                                  </label>
                                  <textarea
                                    rows={2}
                                    maxLength={500}
                                    value={criteria.description}
                                    onChange={(event) =>
                                      updateCriteriaField(
                                        roundIndex,
                                        criteriaIndex,
                                        "description",
                                        event.target.value,
                                      )
                                    }
                                    placeholder="Describe what the interviewer should assess..."
                                    className="w-full resize-y rounded-lg border border-slate-200 bg-white px-3 py-2.5 text-sm outline-none focus:border-primary-500"
                                  />
                                </div>

                                <div className="flex items-center">
                                  <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-slate-700">
                                    <input
                                      type="checkbox"
                                      checked={criteria.required}
                                      onChange={(event) =>
                                        updateCriteriaField(
                                          roundIndex,
                                          criteriaIndex,
                                          "required",
                                          event.target.checked,
                                        )
                                      }
                                      className="h-4 w-4 rounded border-slate-300 text-primary-600 focus:ring-primary-500"
                                    />
                                    Required evaluation criterion
                                  </label>
                                </div>
                              </div>
                            </div>
                          ))}
                        </div>
                      )}
                    </div>
                  ))}
                </div>

                <div className="sticky bottom-0 flex flex-col-reverse gap-3 rounded-b-2xl border-t border-slate-200 bg-white p-5 sm:flex-row sm:justify-end">
                  <button
                    type="button"
                    onClick={resetForm}
                    disabled={saving}
                    className="rounded-xl border border-slate-200 px-5 py-2.5 text-sm font-semibold text-slate-600 transition-colors hover:bg-slate-50 disabled:opacity-50"
                  >
                    Cancel
                  </button>

                  <button
                    type="submit"
                    disabled={saving}
                    className="inline-flex items-center justify-center gap-2 rounded-xl bg-primary-600 px-5 py-2.5 text-sm font-semibold text-white shadow-sm transition-colors hover:bg-primary-700 disabled:cursor-not-allowed disabled:opacity-60"
                  >
                    {saving ? (
                      <RefreshCw size={17} className="animate-spin" />
                    ) : (
                      <Save size={17} />
                    )}
                    {saving
                      ? "Saving..."
                      : editingTemplateId
                        ? "Update Template"
                        : "Create Template"}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}

        {viewingTemplate && (
          <div className="fixed inset-0 z-[60] flex items-start justify-center overflow-y-auto bg-slate-900/50 p-4 sm:p-6">
            <div className="my-auto w-full max-w-3xl rounded-2xl bg-white shadow-xl">
              <div className="flex items-center justify-between border-b border-slate-200 p-5">
                <div>
                  <h2 className="text-xl font-bold text-slate-800">
                    {viewingTemplate.name}
                  </h2>
                  <p className="mt-1 text-sm text-slate-500">
                    Template version {viewingTemplate.versionNumber ?? "-"}
                  </p>
                </div>
                <button
                  type="button"
                  onClick={() => setViewingTemplate(null)}
                  className="rounded-lg p-2 text-slate-500 hover:bg-slate-100"
                >
                  <X size={20} />
                </button>
              </div>

              <div className="max-h-[70vh] space-y-5 overflow-y-auto p-5">
                <p className="text-sm text-slate-600">
                  {viewingTemplate.description || "No description provided."}
                </p>

                {(viewingTemplate.rounds || [])
                  .slice()
                  .sort((a, b) => a.roundOrder - b.roundOrder)
                  .map((round, index) => (
                    <div
                      key={round.roundId || index}
                      className="rounded-xl border border-slate-200 p-4"
                    >
                      <div className="flex flex-wrap items-center justify-between gap-2">
                        <h3 className="font-semibold text-slate-800">
                          {round.roundOrder}. {round.roundName}
                        </h3>
                        <span className="inline-flex items-center gap-1.5 text-xs text-slate-500">
                          <Clock size={14} />
                          {round.durationMinutes} minutes
                        </span>
                      </div>

                      <div className="mt-4 space-y-3">
                        {(round.criteria || [])
                          .slice()
                          .sort((a, b) => a.displayOrder - b.displayOrder)
                          .map((criteria, criteriaIndex) => (
                            <div
                              key={criteria.criteriaId || criteriaIndex}
                              className="rounded-lg bg-slate-50 p-3"
                            >
                              <div className="flex flex-wrap items-center justify-between gap-2">
                                <p className="text-sm font-semibold text-slate-700">
                                  {criteria.criteriaName}
                                </p>
                                <span
                                  className={`rounded-full px-2.5 py-1 text-xs font-medium ${
                                    criteria.required
                                      ? "bg-primary-50 text-primary-700"
                                      : "bg-slate-200 text-slate-600"
                                  }`}
                                >
                                  {criteria.required ? "Required" : "Optional"}
                                </span>
                              </div>

                              <p className="mt-1 text-xs text-slate-500">
                                Key: {criteria.criteriaKey}
                              </p>
                              {criteria.description && (
                                <p className="mt-2 text-sm text-slate-600">
                                  {criteria.description}
                                </p>
                              )}
                            </div>
                          ))}
                      </div>
                    </div>
                  ))}
              </div>

              <div className="flex justify-end border-t border-slate-200 p-5">
                <button
                  type="button"
                  onClick={() => setViewingTemplate(null)}
                  className="rounded-xl border border-slate-200 px-5 py-2.5 text-sm font-semibold text-slate-600 hover:bg-slate-50"
                >
                  Close
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    </PageLayout>
  );
};

export default InterviewTemplates;
