/**
 * PageLayout — Shared premium layout wrapper used by all sub-pages.
 * Provides the deep-navy sidebar + white topbar.
 *
 * Props:
 *   role        : 'employee' | 'hr' | 'admin'
 *   activePage  : string  — name of the current page (used to highlight nav item)
 *   title       : string  — page title shown in topbar
 *   subtitle    : string  — subtitle shown in topbar
 *   actions     : ReactNode — optional topbar right-side actions
 *   children    : ReactNode — page content
 */
import { useState, useEffect, useRef, useLayoutEffect, useMemo } from "react";
import {
  useRecruitmentAccess,
  fetchRecruitmentAccess,
} from "../utils/useRecruitmentAccess";
import { useNavigate, useLocation } from "react-router-dom";
import {
  ChevronLeft,
  ChevronRight,
  LogOut,
  Bell,
  // Employee icons
  LayoutDashboard,
  Clock,
  CalendarDays,
  DollarSign,
  User,
  // HR icons
  Users,
  Building2,
  CalendarCheck,
  FileText,
  BarChart3,
  Bell as BellIcon,
  // Admin icons
  Settings,
  Activity,
  // Recruitment icons
  BriefcaseBusiness,
  CalendarClock,
  ClipboardCheck,
  ChartNoAxesCombined,
  Handshake,
  ShieldCheck,
  FilePlus,
  FilePlus2,
  Send,
  CheckCircle2,
  Megaphone,
  UserCheck,
  FileDown,
  UserPlus,
  Award,
} from "lucide-react";
import logo from "../assets/logo.jpg";
import NotificationPopup from "./NotificationPopup";
import { UserMenu } from "./UserMenu";
import ChatWidget from "../chatbot/components/ChatWidget";

// ─── Nav configs per role ────────────────────────────────────────────────────
const NAV = {
  employee: [
    { name: "Overview", icon: LayoutDashboard, path: "/employee/dashboard" },
    { name: "Attendance", icon: Clock, path: "/employee/attendance" },
    { name: "Leave", icon: CalendarDays, path: "/employee/leave" },
    { name: "Payslip", icon: DollarSign, path: "/employee/payslip" },
    { name: "Profile", icon: User, path: "/employee/profile" },
  ],
  hr: [
    { name: "Overview", icon: LayoutDashboard, path: "/hr/dashboard" },
    { name: "Departments", icon: Building2, path: "/hr/departments" },
    { name: "Employees", icon: Users, path: "/hr/employees" },
    { name: "Attendance", icon: CalendarCheck, path: "/hr/attendance" },
    { name: "Leave Management", icon: FileText, path: "/hr/leave" },
    { name: "Payroll", icon: DollarSign, path: "/hr/payslip" },
    { name: "Reports", icon: BarChart3, path: "/hr/report" },
    { name: "Notifications", icon: BellIcon, path: "/hr/notifications" },
    { name: "Documents", icon: FileText, path: "/hr/documents" },
    // Manage recruitment roles from the HR dashboard
    {
      name: "Roles & Permissions",
      icon: ShieldCheck,
      path: "/hr/roles-permissions",
    },
    { name: "Profile", icon: User, path: "/hr/profile" },
  ],
  admin: [
    { name: "Overview", icon: LayoutDashboard, path: "/admin/dashboard" },
    { name: "Companies", icon: Building2, path: "/admin/companies" },
    { name: "System Users", icon: Users, path: "/admin/system-users" },
    // { name: "Attendance", icon: CalendarCheck, path: "/admin/attendance" },
    // { name: "Leave", icon: FileText, path: "/admin/leave" },
    // { name: "Payroll", icon: Activity, path: "/admin/payslip" },
    { name: "System Config", icon: Settings, path: "/admin/system-config" },
    { name: "Documents", icon: FileText, path: "/admin/documents" },
    { name: "Profile", icon: User, path: "/admin/profile" },
  ],

  recruiter: [
    {
      name: "Overview",
      icon: LayoutDashboard,
      path: "/recruitment/dashboard",
      requiresAny: [],
    },

    // Job Vacancies (split into three pages)
    {
      name: "Create Vacancies",
      icon: FilePlus2,
      path: "/recruitment/vacancies/create",
      requiresAny: ["VACANCY_CREATE", "CREATE_VACANCIES"],
    },
    {
      name: "Vacancy Approval",
      icon: ClipboardCheck,
      path: "/recruitment/vacancies/approval",
      requiresAny: ["VACANCY_APPROVE", "APPROVE_VACANCIES"],
    },
    {
      name: "Publish Vacancies",
      icon: Send,
      path: "/recruitment/vacancies/publish",
      requiresAny: ["VACANCY_PUBLISH", "PUBLISH_CLOSE_VACANCIES"],
    },

    // Candidate Applications
    {
      name: "View Applications",
      icon: FileText,
      path: "/recruitment/applications",
      requiresAny: [
        "APPLICATION_VIEW",
        "VIEW_APPLICATIONS",
        "RESUME_DOWNLOAD",
        "DOWNLOAD_RESUMES",
      ],
    },
    {
      name: "Review Applications",
      icon: ClipboardCheck,
      path: "/recruitment/applications/review",
      requiresAny: ["APPLICATION_SCREEN", "REVIEW_APPLICATIONS"],
    },
    {
      name: "Shortlist Candidates",
      icon: UserCheck,
      path: "/recruitment/applications/shortlist",
      requiresAny: ["APPLICATION_SHORTLIST", "SHORTLIST_CANDIDATES"],
    },

    // Interviews & Evaluations

    {
      name: "Interview Templates",
      icon: ClipboardCheck,
      path: "/recruitment/interview-templates",
      requiresAny: ["INTERVIEW_TEMPLATE_VIEW"],
    },
    {
      name: "Schedule Interviews",
      icon: CalendarClock,
      path: "/recruitment/interviews?view=schedule",
      requiresAny: ["INTERVIEW_SCHEDULE", "SCHEDULE_INTERVIEWS"],
    },
    {
      name: "Assign Interviewers",
      icon: UserPlus,
      path: "/recruitment/assign-interviewers",
      requiresAny: ["INTERVIEW_ASSIGN", "ASSIGN_INTERVIEWERS"],
    },

    {
      name: "Interview Progress",
      icon: ClipboardCheck,
      path: "/recruitment/interview-progress",
      requiresAny: ["INTERVIEW_PROGRESS_VIEW"],
    },
    {
      name: "Evaluate Interviews",
      icon: Award,
      path: "/recruitment/evaluations",
      requiresAny: ["INTERVIEW_EVALUATE", "EVALUATE_INTERVIEWS"],
    },

    {
      name: "Evaluation Review",
      icon: CheckCircle2,
      path: "/recruitment/evaluation-review",
      requiresAny: ["INTERVIEW_DECIDE"],
    },

    // Job Offers
    {
      name: "Manage Job Offers",
      icon: Handshake,
      path: "/recruitment/offers",
      requiresAny: ["OFFER_MANAGE", "MANAGE_JOB_OFFERS"],
    },

    // Role & Permission Management
    {
      name: "Roles & Permissions",
      icon: ShieldCheck,
      path: "/recruitment/roles-permissions",
      requiresAny: ["RECRUITMENT_ROLE_ADMIN", "MANAGE_ROLES_PERMISSIONS"],
    },
    // Audit trail (needs AUDIT_VIEW, or full access)
    {
      name: "Audit Log",
      icon: Activity,
      path: "/recruitment/audit-log",
      requiresAny: ["AUDIT_VIEW"],
    },
    // Recruiter Profile
   {
     name: "Profile",
     icon: User,
     path: "/recruitment/profile",
     requiresAny: [],
    },
  ],
};

// ─── Role accent colours ──────────────────────────────────────────────────────
const ACCENT = {
  employee: {
    from: "rgba(13,148,136,0.9)",
    to: "rgba(15,118,110,0.8)",
    shadow: "rgba(13,148,136,0.25)",
    avatarFrom: "from-teal-500",
    avatarTo: "to-teal-700",
    label: "Employee",
    surface: "bg-slate-50",
    sidebarBg: "linear-gradient(180deg, #102a2a 0%, #163b38 100%)",
    activeBg: "rgba(13, 148, 136, 0.28)",
    activeBorder: "border-teal-400",
    activeIcon: "text-teal-300",
    menuBg: "bg-[#102a2a]",
    ringClass: "ring-teal-900",
    sidebarBottomFade: "linear-gradient(to top, #163b38, transparent)",
    topbar: "border-slate-200",
    title: "text-slate-900",
    hover: "hover:bg-teal-50",
  },
hr: {
  from: "rgba(3,105,161,0.95)",
  to: "rgba(7,89,133,0.95)",
  shadow: "rgba(3,105,161,0.35)",
  avatarFrom: "from-sky-600",
  avatarTo: "to-sky-800",
  label: "HR Manager",
  surface: "bg-gray-50",

  sidebarBg: "linear-gradient(180deg, #082f49 0%, #0c4a6e 55%, #075985 100%)",

  activeBg: "rgba(2,132,199,0.35)",
  activeBorder: "border-sky-400",
  activeIcon: "text-sky-300",

  menuBg: "bg-sky-950",
  ringClass: "ring-sky-900",

  sidebarBottomFade: "linear-gradient(to top, #075985, transparent)",

  topbar: "border-gray-100",
  title: "text-gray-900",

  hover: "hover:bg-sky-50",
},
  admin: {
    from: "rgba(63,77,153,0.95)",
    to: "rgba(43,53,102,0.9)",
    shadow: "rgba(27,33,66,0.35)",
    avatarFrom: "from-primary-600",
    avatarTo: "to-primary-800",
    label: "Administrator",
    surface: "bg-slate-50",
    sidebarBg: "linear-gradient(180deg, #121731 0%, #1b2142 100%)",
    activeBg: "rgba(63,77,153,0.45)",
    activeBorder: "border-primary-300",
    activeIcon: "text-primary-300",
    menuBg: "bg-primary-900",
    ringClass: "ring-primary-900",
    topbar: "border-slate-200",
    title: "text-slate-900",
    hover: "hover:bg-primary-50",
  },
  recruiter: {
    from: "rgba(85,99,176,0.9)",
    to: "rgba(63,77,153,0.8)",
    shadow: "rgba(63,77,153,0.35)",
    avatarFrom: "from-primary-600",
    avatarTo: "to-primary-700",
    label: "Recruiter",
    surface: "bg-slate-50",
    sidebarBg: "linear-gradient(180deg, #151a35 0%, #1b2142 100%)",
    activeBg: "rgba(63,77,153,0.45)",
    activeBorder: "border-primary-300",
    menuBg: "bg-primary-800",
    ringClass: "ring-primary-900",
    topbar: "border-primary-100",
    title: "text-slate-900",
    hover: "hover:bg-primary-50",
  },
};
// Remembers sidebar scroll between page changes (each page remounts PageLayout)
let savedNavScroll = 0;

export const PageLayout = ({
  role = "employee",
  activePage,
  activeNav,
  title,
  subtitle,
  actions,
  children,
}) => {
  // Remember the collapsed/expanded sidebar between pages
  const [collapsed, setCollapsed] = useState(() => {
    try {
      return sessionStorage.getItem("sidebar_collapsed") === "1";
    } catch {
      return false;
    }
  });
  const toggleCollapsed = () =>
    setCollapsed((c) => {
      const next = !c;
      try {
        sessionStorage.setItem("sidebar_collapsed", next ? "1" : "0");
      } catch {
        // Ignore — the sidebar still toggles for this page
      }
      return next;
    });
  const [isNotificationsOpen, setIsNotificationsOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  const navigate = useNavigate();
  const location = useLocation();
  const accent = ACCENT[role];

  // Shared, cached access: the menu stays on screen while access refreshes in the background
  const sharedAccess = useRecruitmentAccess();

  useEffect(() => {
    if (role === "recruiter") fetchRecruitmentAccess(true);
  }, [role]);

  // Before the first answer arrives, HR Managers and Admins already know they have full access
  let storedRole;
  try {
    storedRole = JSON.parse(localStorage.getItem("user") || "{}")?.role;
  } catch {
    storedRole = undefined;
  }
  const recruitmentAccess = useMemo(() => {
    if (role !== "recruiter") return null;
    return (
      sharedAccess ||
      (storedRole === "ADMIN"
        ? { fullAccess: true, hasRecruitmentAccess: true, permissions: [] }
        : null)
    );
  }, [role, sharedAccess, storedRole]);
  const navListRef = useRef(null);

  useLayoutEffect(() => {
    if (navListRef.current) navListRef.current.scrollTop = savedNavScroll;
  }, [recruitmentAccess]);
  const navItems =
    role !== "recruiter"
      ? NAV[role] || []
      : (NAV.recruiter || []).filter((item) => {
          // Do not show Recruitment pages until access is confirmed.
          if (!recruitmentAccess?.hasRecruitmentAccess) {
            return false;
          }

          // Some pages require full access.
          if (item.requiresFullAccess) {
            return recruitmentAccess.fullAccess;
          }

          // Everyone with recruitment access can see Overview.
          if (item.name === "Overview") {
            return true;
          }

          // Full-access users can see all other Recruitment pages.
          if (recruitmentAccess.fullAccess) {
            return true;
          }

          // Show the page if no specific permission is required,
          // or if the user has at least one required permission.
          return (
            !item.requiresAny?.length ||
            item.requiresAny.some((permission) =>
              recruitmentAccess.permissions.includes(permission),
            )
          );
        });

  const storedUser = localStorage.getItem("user");

  let user = {};
  try {
    user = storedUser ? JSON.parse(storedUser) : {};
  } catch {
    user = {};
  }
  const initials =
    user?.fullName
      ?.split(" ")
      .map((n) => n[0])
      .slice(0, 2)
      .join("")
      .toUpperCase() || "U";

  const handleLogout = () => {
    localStorage.removeItem("user");
    localStorage.removeItem("token");
    navigate("/login");
  };

  return (
    <div className={`flex h-screen ${accent.surface} overflow-hidden`}>
      {/* ── Premium Navy Sidebar ── */}
      <nav
        className={`flex flex-col flex-shrink-0 shadow-2xl transition-all duration-300 ${collapsed ? "w-20" : "w-64"}`}
        style={{
          background:
            accent.sidebarBg ||
            "linear-gradient(180deg, #0a1120 0%, #0f172a 100%)",
        }}
      >
        {/* Logo row */}
        <div className="flex items-center gap-3 px-4 h-16 border-b border-white/10 flex-shrink-0">
          <img
            src={logo}
            alt="Logo"
            className="w-9 h-9 rounded-xl flex-shrink-0 shadow-md"
          />
          {!collapsed && (
            <span className="text-white text-base font-bold tracking-tight">
              HRM System
            </span>
          )}
          <button
            onClick={toggleCollapsed}
            className="ml-auto p-1.5 rounded-lg text-gray-500 hover:text-white hover:bg-white/10 transition-colors"
          >
            {collapsed ? <ChevronRight size={16} /> : <ChevronLeft size={16} />}
          </button>
        </div>

        {/* Nav items */}
        <ul
          ref={navListRef}
          onScroll={(e) => {
            savedNavScroll = e.currentTarget.scrollTop;
          }}
          className="flex-1 min-h-0 py-4 pb-8 space-y-1 px-3 overflow-y-auto overflow-x-hidden [scrollbar-width:thin] [scrollbar-color:rgba(255,255,255,0.18)_transparent] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-white/20 [&::-webkit-scrollbar-track]:bg-transparent"
        >
          {role === "recruiter" &&
            !recruitmentAccess &&
            [0, 1, 2, 3, 4].map((i) => (
              <li
                key={i}
                className="h-11 rounded-xl bg-white/5 animate-pulse"
              />
            ))}
          {navItems.map((item) => {
            const currentFullPath = location.pathname + location.search;
            const currentBase = location.pathname;
            const itemBase = item.path ? item.path.split("?")[0] : "";

            const nameMatches =
              activePage === item.name ||
              (activePage === "Roles & Permissions" &&
                item.name === "Manage Roles & Permissions") ||
              (activePage === "Manage Roles & Permissions" &&
                item.name === "Roles & Permissions") ||
              (activePage === "Applications" &&
                (item.name === "View Applications" ||
                  item.name === "Applications")) ||
              (activePage === "Interviews" &&
                (item.name === "Schedule Interviews" ||
                  item.name === "Interviews")) ||
              (activePage === "Interview Progress" &&
                item.name === "Interview Progress") ||
              (activePage === "Evaluations" &&
                (item.name === "Evaluate Interviews" ||
                  item.name === "Evaluations")) ||
              (activePage === "Evaluation Review" &&
                item.name === "Evaluation Review") ||
              ((activePage === "Evaluation Review" ||
                activePage === "Interview Evaluation Review") &&
                item.name === "Evaluation Review") ||
              (activePage === "Job Offers" &&
                (item.name === "Manage Job Offers" ||
                  item.name === "Job Offers"));

            const exactUrlMatches = Boolean(
              item.path && item.path === currentFullPath,
            );
            const baseUrlMatches = Boolean(
              item.path && !location.search && itemBase === currentBase,
            );

            const isActive = activeNav
              ? item.name === activeNav
              : exactUrlMatches ||
                (nameMatches &&
                  (location.search
                    ? exactUrlMatches
                    : baseUrlMatches || !item.path?.includes("?"))) ||
                (baseUrlMatches &&
                  !navItems.some((n) => n.name === activePage));
            return (
              <li key={item.name}>
                <button
                  onClick={() => (item.path ? navigate(item.path) : null)}
                  className={`relative flex items-center gap-3 w-full px-4 py-3 rounded-xl text-sm font-medium transition-all duration-200
                    ${
                      accent.activeBorder
                        ? `border-l-[3px] ${isActive ? accent.activeBorder : "border-transparent"}`
                        : ""
                    }
                    ${
                      isActive
                        ? "text-white"
                        : role === "hr"
                          ? "text-sky-200/70 hover:text-white hover:bg-sky-700/40"
                          : "text-gray-400 hover:text-white hover:bg-white/10"
                    }
                    ${collapsed ? "justify-center px-0" : ""}`}
                  style={
                    isActive
                      ? accent.activeBg
                        ? { backgroundColor: accent.activeBg }
                        : {
                            background: `linear-gradient(135deg, ${accent.from}, ${accent.to})`,
                            boxShadow: `0 2px 12px ${accent.shadow}`,
                          }
                      : {}
                  }
                  title={collapsed ? item.name : undefined}
                >
                  <item.icon
                    size={18}
                    className={`flex-shrink-0 ${isActive && accent.activeIcon ? accent.activeIcon : ""}`}
                  />
                  {!collapsed && <span>{item.name}</span>}
                </button>
              </li>
            );
          })}
        </ul>
        <div
          className="pointer-events-none h-6 -mt-6 shrink-0"
          style={{
            background:
              accent.sidebarBottomFade ||
              "linear-gradient(to top, #1b2142, transparent)",
          }}
        />

        {/* User + logout */}
        <div className="border-t border-white/10 p-3 space-y-2 flex-shrink-0">
          {role === "hr" || role === "employee" || role === "recruiter" ? (
            <UserMenu
              mode={
                role === "hr"
                  ? "hr"
                  : role === "employee"
                    ? "employee"
                    : "recruitment"
              }
              initials={initials}
              name={user?.fullName || "User"}
              roleLabel={accent.label}
              accent={accent}
              collapsed={collapsed}
            />
          ) : (
            !collapsed && (
              <div className="flex items-center gap-3 px-2 py-2">
                <div
                  className={`w-9 h-9 rounded-xl bg-gradient-to-br ${accent.avatarFrom} ${accent.avatarTo} flex items-center justify-center text-white text-sm font-bold flex-shrink-0 shadow-md`}
                >
                  {initials}
                </div>
                <div className="min-w-0">
                  <p className="text-white text-sm font-semibold truncate">
                    {user?.fullName || "User"}
                  </p>
                  <p className="text-gray-500 text-xs">{accent.label}</p>
                </div>
              </div>
            )
          )}
          <button
            onClick={handleLogout}
            className={`flex items-center gap-3 w-full p-2.5 rounded-xl text-gray-400 hover:text-white hover:bg-red-500/20 transition-all ${collapsed ? "justify-center" : ""}`}
          >
            <LogOut size={18} />
            {!collapsed && (
              <span className="text-sm font-medium">Sign Out</span>
            )}
          </button>
        </div>
      </nav>

      {/* ── Main Content ── */}
      <div className="flex-1 flex flex-col overflow-hidden">
        {/* Topbar */}
        <header
          className={`flex-shrink-0 h-16 bg-white border-b ${accent.topbar} flex items-center justify-between px-6 shadow-sm`}
        >
          <div>
            <h1 className={`text-lg font-bold ${accent.title}`}>{title}</h1>
            {subtitle && (
              <p className="text-xs text-gray-400 hidden md:block">
                {subtitle}
              </p>
            )}
          </div>
          <div className="flex items-center gap-3">
            {actions}
            <button
              onClick={() => setIsNotificationsOpen((v) => !v)}
              className={`relative p-2 rounded-xl text-gray-500 ${accent.hover} transition-colors`}
              title="Notifications"
            >
              <Bell size={20} />
              {unreadCount > 0 && (
                <span className="absolute top-1.5 right-1.5 min-w-[16px] h-[16px] px-1 bg-red-500 text-white font-bold text-[9px] rounded-full flex items-center justify-center shadow-xs animate-pulse">
                  {unreadCount}
                </span>
              )}
            </button>
            {role === "hr" || role === "employee" || role === "recruiter" || role === "admin" ? (
              <button
                type="button"
                onClick={() =>
                  navigate(
                    role === "hr"
                      ? "/hr/profile"
                      : role === "recruiter"
                        ? "/recruitment/profile"
                        : role === "admin"
                          ? "/admin/profile"
                          : "/employee/profile",
                  )
                }
                title="My Profile"
                aria-label="Open my profile"
                className={`w-8 h-8 rounded-lg bg-gradient-to-br ${accent.avatarFrom} ${accent.avatarTo} flex items-center justify-center text-white text-xs font-bold shadow cursor-pointer hover:shadow-md hover:scale-105 transition-all`}
              >
                {initials}
              </button>
            ) : (
              <div
                className={`w-8 h-8 rounded-lg bg-gradient-to-br ${accent.avatarFrom} ${accent.avatarTo} flex items-center justify-center text-white text-xs font-bold shadow`}
              >
                {initials}
              </div>
            )}
          </div>
        </header>

        {/* Page Content */}
        <main className="flex-1 overflow-auto p-6">{children}</main>
      </div>

      {/* Notification Popup Drawer */}
      <NotificationPopup
        isOpen={isNotificationsOpen}
        onClose={() => setIsNotificationsOpen(false)}
        onUnreadCountChange={setUnreadCount}
        role={role}
      />
       {/* HRM Chatbot Widget */}
      <ChatWidget role={role} />
    </div>
  );
};

export default PageLayout;
