
import React, { useCallback, useEffect, useState } from "react";
import {
  FileText,
  Upload,
  RefreshCw,
  Trash2,
  File,
  AlertCircle,
  CheckCircle,
  Clock,
  XCircle,
} from "lucide-react";
import { PageLayout } from "../../components/PageLayout";
import { chatbotApi } from "../../chatbot/services/chatbotApi";

const Documents = ({ role = "hr" }) => {
  const isAdmin = role === "admin";
  const activeArea = isAdmin ? "admin" : "hr";

  const [documents, setDocuments] = useState([]);
  const [file, setFile] = useState(null);
  const [title, setTitle] = useState("");
  const [accessScope, setAccessScope] = useState("ALL_EMPLOYEES");

  const [loading, setLoading] = useState(true);
  const [uploading, setUploading] = useState(false);
  const [deletingId, setDeletingId] = useState(null);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  // Load documents from the backend.
  const loadDocuments = useCallback(async () => {
    setLoading(true);
    setError("");

    try {
      const response = await chatbotApi.getDocuments(activeArea);

      const items = Array.isArray(response)
        ? response
        : response?.documents || response?.content || [];

      setDocuments(items);
    } catch (err) {
      setError(err.message || "Unable to load documents.");
    } finally {
      setLoading(false);
    }
  }, [activeArea]);

  // Load documents when the active role changes.
  useEffect(() => {
    loadDocuments();
  }, [loadDocuments]);

  // Upload a document.
  const handleUpload = async (event) => {
    event.preventDefault();

    if (!file) {
      setError("Please select a document to upload.");
      return;
    }

    setUploading(true);
    setError("");
    setSuccess("");

    try {
      await chatbotApi.uploadDocument(
        file,
        title,
        accessScope,
        activeArea
      );

      setSuccess("Document uploaded successfully.");
      setFile(null);
      setTitle("");
      event.target.reset();

      await loadDocuments();
    } catch (err) {
      setError(err.message || "Document upload failed.");
    } finally {
      setUploading(false);
    }
  };

  // Delete a document.
  const handleDelete = async (document) => {
    const confirmed = window.confirm(
      `Are you sure you want to delete "${document.title || document.fileName}"?`
    );

    if (!confirmed) return;

    setDeletingId(document.id);
    setError("");
    setSuccess("");

    try {
      await chatbotApi.deleteDocument(document.id, activeArea);

      setSuccess("Document deleted successfully.");
      await loadDocuments();
    } catch (err) {
      setError(err.message || "Unable to delete document.");
    } finally {
      setDeletingId(null);
    }
  };

  // Format file size.
  const formatSize = (bytes) => {
    if (!bytes) return "0 KB";

    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }

    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  };

  // Format upload date.
  const formatDate = (date) => {
    if (!date) return "—";

    return new Date(date).toLocaleString();
  };

  // Get status styling.
  const statusStyle = (status) => {
    switch (status?.toUpperCase()) {
      case "READY":
        return {
          className: "bg-green-100 text-green-700",
          icon: CheckCircle,
        };

      case "FAILED":
        return {
          className: "bg-red-100 text-red-700",
          icon: XCircle,
        };

      case "PROCESSING":
        return {
          className: "bg-amber-100 text-amber-700",
          icon: Clock,
        };

      default:
        return {
          className: "bg-slate-100 text-slate-600",
          icon: Clock,
        };
    }
  };

  return (
    <PageLayout
      role={role}
      activePage="Documents"
      title="Document Management"
      subtitle="Upload and manage documents used by the Airella HRM AI assistant."
    >
      <div className="space-y-6">

        {/* Error Message */}
        {error && (
          <div className="flex items-start gap-3 rounded-lg border border-red-200 bg-red-50 p-4 text-sm text-red-700">
            <AlertCircle size={19} className="mt-0.5 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {/* Success Message */}
        {success && (
          <div className="flex items-center gap-3 rounded-lg border border-green-200 bg-green-50 p-4 text-sm text-green-700">
            <CheckCircle size={19} />
            <span>{success}</span>
          </div>
        )}

        {/* Upload Section */}
        <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="mb-5 flex items-center gap-3">
            <div className="rounded-lg bg-sky-100 p-2">
              <Upload className="text-sky-700" size={21} />
            </div>

            <div>
              <h2 className="text-lg font-semibold text-slate-800">
                Upload a Document
              </h2>

              <p className="text-sm text-slate-500">
                Add company documents to the AI knowledge base.
              </p>
            </div>
          </div>

          <form onSubmit={handleUpload} className="space-y-4">
            {/* File Selection */}
            <div>
              <label className="mb-2 block text-sm font-medium text-slate-700">
                Select Document
              </label>

              <input
                type="file"
                accept=".pdf,.docx,.txt"
                onChange={(event) =>
                  setFile(event.target.files?.[0] || null)
                }
                className="block w-full rounded-lg border border-slate-300 bg-white p-2.5 text-sm text-slate-700 file:mr-4 file:rounded-md file:border-0 file:bg-sky-50 file:px-4 file:py-2 file:font-medium file:text-sky-700 hover:file:bg-sky-100"
              />

              <p className="mt-1 text-xs text-slate-500">
                Supported formats: PDF, DOCX and TXT. Old DOC files are not supported.
              </p>
            </div>

            {/* Document Title */}
            <div>
              <label className="mb-2 block text-sm font-medium text-slate-700">
                Document Title (Optional)
              </label>

              <input
                type="text"
                value={title}
                onChange={(event) => setTitle(event.target.value)}
                placeholder="Enter a document title"
                maxLength={255}
                className="w-full rounded-lg border border-slate-300 px-3 py-2.5 text-sm outline-none focus:border-sky-500 focus:ring-2 focus:ring-sky-100"
              />
            </div>

            {/* Access Scope */}
            <div>
              <label className="mb-2 block text-sm font-medium text-slate-700">
                Access Scope
              </label>

              <select
                value={accessScope}
                onChange={(event) => setAccessScope(event.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2.5 text-sm outline-none focus:border-sky-500 focus:ring-2 focus:ring-sky-100"
              >
                <option value="ALL_EMPLOYEES">
                  All Employees
                </option>

                <option value="HR_ONLY">
                  HR Only
                </option>

                {isAdmin && (
                  <option value="ADMIN_ONLY">
                    Admin Only
                  </option>
                )}
              </select>

              <p className="mt-1 text-xs text-slate-500">
                {accessScope === "ALL_EMPLOYEES"
                  ? "Accessible to employees, HR and Admin."
                  : accessScope === "HR_ONLY"
                    ? "Accessible to HR Managers and Admin."
                    : "Accessible to Admin only."}
              </p>
            </div>

            {/* Upload Button */}
            <button
              type="submit"
              disabled={uploading || !file}
              className="inline-flex items-center gap-2 rounded-lg bg-sky-600 px-5 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-sky-700 disabled:cursor-not-allowed disabled:opacity-50"
            >
              <Upload size={17} />

              {uploading ? "Uploading..." : "Upload Document"}
            </button>
          </form>
        </section>

        {/* Uploaded Documents Section */}
        <section className="rounded-xl border border-slate-200 bg-white shadow-sm">

          {/* Section Header */}
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 p-5">
            <div>
              <h2 className="text-lg font-semibold text-slate-800">
                Uploaded Documents
              </h2>

              <p className="text-sm text-slate-500">
                {documents.length} document(s) found
              </p>
            </div>

            <button
              type="button"
              onClick={loadDocuments}
              disabled={loading}
              className="inline-flex items-center gap-2 rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <RefreshCw
                size={16}
                className={loading ? "animate-spin" : ""}
              />

              Refresh
            </button>
          </div>

          {/* Loading State */}
          {loading ? (
            <div className="p-10 text-center text-sm text-slate-500">
              Loading documents...
            </div>

          ) : documents.length === 0 ? (

            /* Empty State */
            <div className="p-10 text-center">
              <FileText
                size={38}
                className="mx-auto mb-3 text-slate-300"
              />

              <p className="font-medium text-slate-700">
                No documents found
              </p>

              <p className="mt-1 text-sm text-slate-500">
                Upload a document to add it to the knowledge base.
              </p>
            </div>

          ) : (

            /* Document List */
            <div className="divide-y divide-slate-100">
              {documents.map((document) => {
                const status = statusStyle(document.status);
                const StatusIcon = status.icon;

                return (
                  <div
                    key={document.id}
                    className="flex flex-col gap-4 p-5 sm:flex-row sm:items-center sm:justify-between"
                  >
                    {/* Document Information */}
                    <div className="flex min-w-0 items-start gap-3">
                      <div className="rounded-lg bg-slate-100 p-3">
                        <File
                          size={21}
                          className="text-slate-600"
                        />
                      </div>

                      <div className="min-w-0">
                        <h3 className="break-words font-semibold text-slate-800">
                          {document.title || document.fileName}
                        </h3>

                        <p className="mt-1 break-all text-sm text-slate-500">
                          {document.fileName}
                        </p>

                        <div className="mt-2 flex flex-wrap gap-x-4 gap-y-1 text-xs text-slate-500">
                          <span>
                            {document.fileType || "FILE"}
                          </span>

                          <span>
                            {formatSize(document.fileSizeBytes)}
                          </span>

                          <span>
                            {document.accessScope || "—"}
                          </span>

                          <span>
                            {formatDate(document.createdAt)}
                          </span>
                        </div>

                        {/* Processing Error */}
                        {document.errorMessage && (
                          <p className="mt-2 text-xs text-red-600">
                            {document.errorMessage}
                          </p>
                        )}

                        {/* Processing Information */}
                        {document.status?.toUpperCase() === "READY" && (
                          <p className="mt-2 text-xs text-slate-500">
                            {document.pageCount ?? "—"} pages ·{" "}
                            {document.chunkCount ?? "—"} chunks
                          </p>
                        )}
                      </div>
                    </div>

                    {/* Status and Delete */}
                    <div className="flex shrink-0 items-center gap-3">
                      <span
                        className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1.5 text-xs font-semibold ${status.className}`}
                      >
                        <StatusIcon size={14} />

                        {document.status || "UNKNOWN"}
                      </span>

                      <button
                        type="button"
                        onClick={() => handleDelete(document)}
                        disabled={
                          deletingId === document.id ||
                          document.status?.toUpperCase() === "PROCESSING"
                        }
                        title={
                          document.status?.toUpperCase() === "PROCESSING"
                            ? "Cannot delete while processing"
                            : "Delete document"
                        }
                        className="rounded-lg p-2 text-red-600 transition-colors hover:bg-red-50 disabled:cursor-not-allowed disabled:opacity-40"
                      >
                        <Trash2 size={18} />
                      </button>
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </section>
      </div>
    </PageLayout>
  );
};

export default Documents;
