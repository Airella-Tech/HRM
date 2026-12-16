import { Routes, Route, Navigate } from "react-router-dom";
import Login from "./Pages/login.jsx";
import Hero from "./Pages/hero.jsx";
import About from "./Pages/about.jsx";
import Services from "./Pages/services.jsx";
import Blog from "./Pages/blog.jsx";
import Contact from "./Pages/contact.jsx";
import CreateAccount from "./Pages/createaccount.jsx";
import ForgotPassword from "./Pages/forgotpassword.jsx";
import ResetPassword from "./Pages/resetpassword.jsx";
import EmployeeDashboard from "./Pages/employee/Dashboard.jsx";
import HRDashboard from "./Pages/hr/Dashboard.jsx";
import AdminDashboard from "./Pages/admin/Dashboard.jsx";
import Attendance from "./Pages/employee/Attendance.jsx";
import Leave from "./Pages/employee/Leave.jsx";
import Payslip from "./Pages/employee/Payslip.jsx";
import Profile from "./Pages/employee/Profile.jsx";
import HRAttendance from "./Pages/hr/Attendance.jsx";
import HRLeave from "./Pages/hr/Leave.jsx";
import HRPayslip from "./Pages/hr/Payslip.jsx";
import HRSalaryAssign from "./Pages/hr/SalaryAssign.jsx";
import HRIndividualAllowance from "./Pages/hr/IndividualAllowance.jsx";
import HRAllowanceRequests from "./Pages/hr/AllowanceRequests.jsx";
import HRProfile from "./Pages/hr/Profile.jsx";
import HRDepartment from "./Pages/hr/Department.jsx";
import HREmployee from "./Pages/hr/Employee.jsx";
import HRReport from "./Pages/hr/Report.jsx";
import HRNotifications from "./Pages/hr/Notifications.jsx";
import HRLeaveTypes from "./Pages/hr/LeaveTypes.jsx";
import HRLeaveAssign from "./Pages/hr/LeaveAssign.jsx";
import HREmploymentTypes from "./Pages/hr/EmploymentTypes.jsx";
import AdminAttendance from "./Pages/admin/Attendance.jsx";
import AdminLeave from "./Pages/admin/Leave.jsx";
import AdminPayslip from "./Pages/admin/Payslip.jsx";
import AdminProfile from "./Pages/admin/Profile.jsx";
import Companies from "./Pages/admin/Companies.jsx";
import AdminSystemUsers from "./Pages/admin/SystemUser.jsx";
import AdminSystemConfig from "./Pages/admin/SystemConfig.jsx";
import Documents from "./Pages/shared/Documents.jsx";

import RecruitmentDashboard from "./Pages/recruitment/Dashboard.jsx";
import RecruitmentVacancies from "./Pages/recruitment/Vacancies.jsx";
import RecruitmentApplications from "./Pages/recruitment/Applications.jsx";
import RecruitmentApplicationsHistory from "./Pages/recruitment/ApplicationsHistory.jsx";
import RecruitmentApplicationReview from "./Pages/recruitment/ApplicationReview.jsx";
import RecruitmentApplicationReviewHistory from "./Pages/recruitment/ApplicationReviewHistory.jsx";
import RecruitmentCandidateShortlist from "./Pages/recruitment/CandidateShortlist.jsx";
import RecruitmentCandidateShortlistHistory from "./Pages/recruitment/CandidateShortlistHistory.jsx";
import RecruitmentCandidates from "./Pages/recruitment/Candidates.jsx";
import RecruitmentInterviews from "./Pages/recruitment/Interviews.jsx";
import RecruitmentEvaluations from "./Pages/recruitment/Evaluations.jsx";
import RecruitmentOffers from "./Pages/recruitment/Offers.jsx";
import RecruitmentReports from "./Pages/recruitment/Reports.jsx";
import RecruitmentAuditLog from "./Pages/recruitment/AuditLog.jsx";
import RecruitmentRolesPermissions from "./Pages/hr/RecruitmentRolesPermissions.jsx";
import Careers from "./Pages/careers/Careers.jsx";
import CareerJob from "./Pages/careers/CareerJob.jsx";
import CareerTrack from "./Pages/careers/CareerTrack.jsx";
import RecruitmentInterviewEmails from "./Pages/recruitment/InterviewEmails.jsx";
import RecruitmentInterviewProgress from "./Pages/recruitment/InterviewProgress.jsx";
import ShortlistedCandidates from "./Pages/recruitment/ShortlistedCandidates.jsx";
import RecruitmentRouteGuard from "./Pages/recruitment/RecruitmentRouteGuard";
import AssignInterviewers from "./Pages/recruitment/AssignInterviewers";
import InterviewEvaluationReview from "./Pages/recruitment/InterviewEvaluationReview";
import RecruitmentProfile from "./Pages/recruitment/Profile.jsx";
import PhysicalLocations from "./Pages/recruitment/PhysicalLocations.jsx";
import RecruitmentInterviewTemplates from "./Pages/recruitment/InterviewTemplates.jsx";

function App() {
  return (
    <Routes>
      <Route path="/" element={<Hero />} />
      <Route path="/about" element={<About />} />
      <Route path="/services" element={<Services />} />
      <Route path="/blog" element={<Blog />} />
      <Route path="/contact" element={<Contact />} />
      <Route path="/login" element={<Login />} />
      <Route path="/careers" element={<Careers />} />
      <Route path="/careers/jobs/:id" element={<CareerJob />} />
      <Route path="/careers/track" element={<CareerTrack />} />
      <Route path="/createaccount" element={<CreateAccount />} />
      <Route path="/forgot-password" element={<ForgotPassword />} />
      <Route path="/reset-password" element={<ResetPassword />} />
      <Route path="/employee/dashboard" element={<EmployeeDashboard />} />
      <Route path="/employee/attendance" element={<Attendance />} />
      <Route path="/employee/leave" element={<Leave />} />
      <Route path="/employee/payslip" element={<Payslip />} />
      <Route path="/employee/profile" element={<Profile />} />
      <Route path="/hr/dashboard" element={<HRDashboard />} />
      <Route path="/hr/departments" element={<HRDepartment />} />
      <Route path="/hr/department" element={<HRDepartment />} />
      <Route path="/hr/employees" element={<HREmployee />} />
      <Route path="/hr/employee" element={<HREmployee />} />
      <Route path="/hr/attendance" element={<HRAttendance />} />
      <Route path="/hr/leave" element={<HRLeave />} />
      <Route path="/hr/leave/types" element={<HRLeaveTypes />} />
      <Route path="/hr/leave/assign" element={<HRLeaveAssign />} />
      <Route path="/hr/leave/employment-types" element={<HREmploymentTypes />} />
      <Route path="/hr/payslip" element={<HRPayslip />} />
      <Route path="/hr/payroll/salaries" element={<HRSalaryAssign />} />
      <Route path="/hr/payroll/individual-allowance" element={<HRIndividualAllowance />} />
      <Route path="/hr/payroll/allowance-requests" element={<HRAllowanceRequests />} />
      <Route path="/hr/report" element={<HRReport />} />
      <Route path="/hr/reports" element={<HRReport />} />
      <Route path="/hr/notifications" element={<HRNotifications />} />
      <Route path="/hr/documents" element={<Documents role="hr" />} />
      <Route path="/hr/profile" element={<HRProfile />} />
      <Route path="/admin/dashboard" element={<AdminDashboard />} />
      <Route path="/admin/attendance" element={<AdminAttendance />} />
      <Route path="/admin/leave" element={<AdminLeave />} />
      <Route path="/admin/payslip" element={<AdminPayslip />} />
      <Route path="/admin/profile" element={<AdminProfile />} />
      <Route path="/admin/companies" element={<Companies />} />
      <Route path="/admin/system-users" element={<AdminSystemUsers />} />
      <Route path="/admin/system-config" element={<AdminSystemConfig />} />
      <Route path="/admin/documents" element={<Documents role="admin" />} />

      <Route path="/recruitment/dashboard" element={<RecruitmentRouteGuard><RecruitmentDashboard /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/vacancies" element={<Navigate to="/recruitment/vacancies/create" replace />} />
<Route path="/recruitment/vacancies/create" element={<RecruitmentRouteGuard requiredAny={["VACANCY_CREATE"]}><RecruitmentVacancies mode="create" /></RecruitmentRouteGuard>} />
<Route path="/recruitment/vacancies/approval" element={<RecruitmentRouteGuard requiredAny={["VACANCY_APPROVE"]}><RecruitmentVacancies mode="approval" /></RecruitmentRouteGuard>} />
<Route path="/recruitment/vacancies/publish" element={<RecruitmentRouteGuard requiredAny={["VACANCY_PUBLISH"]}><RecruitmentVacancies mode="publish" /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_VIEW", "RESUME_DOWNLOAD", "DOWNLOAD_RESUMES", "APPLICATION_SCREEN", "APPLICATION_SHORTLIST", "INTERVIEW_SCHEDULE"]}><RecruitmentApplications /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/history" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_VIEW", "RESUME_DOWNLOAD", "DOWNLOAD_RESUMES", "APPLICATION_SCREEN", "APPLICATION_SHORTLIST", "INTERVIEW_SCHEDULE"]}><RecruitmentApplicationsHistory /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/review" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SCREEN", "APPLICATION_VIEW"]}><RecruitmentApplicationReview /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/review/history" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SCREEN", "APPLICATION_VIEW"]}><RecruitmentApplicationReviewHistory /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/shortlist" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SHORTLIST", "APPLICATION_VIEW", "INTERVIEW_SCHEDULE"]}><RecruitmentCandidateShortlist /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/shortlist/history" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SHORTLIST", "APPLICATION_VIEW", "INTERVIEW_SCHEDULE"]}><RecruitmentCandidateShortlistHistory /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/applications/resumes" element={<Navigate to="/recruitment/applications" replace />} />
      <Route path="/recruitment/review-applications" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SCREEN", "APPLICATION_VIEW"]}><RecruitmentApplicationReview /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/review-applications/history" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SCREEN", "APPLICATION_VIEW"]}><RecruitmentApplicationReviewHistory /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/shortlist" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SHORTLIST", "APPLICATION_VIEW", "INTERVIEW_SCHEDULE"]}><RecruitmentCandidateShortlist /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/shortlist/history" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SHORTLIST", "APPLICATION_VIEW", "INTERVIEW_SCHEDULE"]}><RecruitmentCandidateShortlistHistory /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/resumes" element={<Navigate to="/recruitment/applications" replace />} />
      <Route path="/recruitment/candidates" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_VIEW", "APPLICATION_SCREEN", "APPLICATION_SHORTLIST", "INTERVIEW_SCHEDULE"]}><RecruitmentCandidates /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/interviews" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_SCHEDULE", "INTERVIEW_ASSIGN", "INTERVIEW_PROGRESS_VIEW", "INTERVIEW_EVALUATE", "INTERVIEW_DECIDE"]}><RecruitmentInterviews /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/evaluations" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_EVALUATE", "INTERVIEW_DECIDE"]}><RecruitmentEvaluations /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/reports" element={<RecruitmentRouteGuard requiredAny={["RECRUITMENT_REPORTS_VIEW", "REPORTS_VIEW"]}><RecruitmentReports /></RecruitmentRouteGuard>} />
      <Route path="/recruiter/interview-emails" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_SCHEDULE"]}><RecruitmentInterviewEmails /></RecruitmentRouteGuard>}/>
      <Route path="/recruitment/interview-progress" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_PROGRESS_VIEW"]}><RecruitmentInterviewProgress /></RecruitmentRouteGuard>}/>
      <Route path="/recruitment/shortlisted-candidates" element={<RecruitmentRouteGuard requiredAny={["APPLICATION_SHORTLIST", "APPLICATION_VIEW", "INTERVIEW_SCHEDULE"]}><ShortlistedCandidates /></RecruitmentRouteGuard>} />
      <Route path="/recruitment/offers" element={<RecruitmentRouteGuard requiredAny={["OFFER_MANAGE"]}><RecruitmentOffers /></RecruitmentRouteGuard>}/>
      <Route path="/recruitment/assign-interviewers" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_ASSIGN", "INTERVIEW_SCHEDULE"]}><AssignInterviewers /></RecruitmentRouteGuard>}/>
      <Route
        path="/recruitment/interviews/physical-locations"
        element={
        <RecruitmentRouteGuard
         requiredAny={["INTERVIEW_SCHEDULE", "INTERVIEW_ASSIGN"]}
          >
         <PhysicalLocations />
           </RecruitmentRouteGuard>
      }
       />
      <Route path="/recruitment/roles-permissions" element={<RecruitmentRolesPermissions />}/>
      <Route
        path="/recruitment/audit-log"
        element={
          <RecruitmentRouteGuard requiredAny={["AUDIT_VIEW"]}>
            <RecruitmentAuditLog />
          </RecruitmentRouteGuard>
        }
      />
      <Route
        path="/recruitment/interview-templates"
        element={
         <RecruitmentRouteGuard
         requiredAny={["INTERVIEW_TEMPLATE_VIEW"]}
         >
         <RecruitmentInterviewTemplates />
      </RecruitmentRouteGuard>
  }
/>
      <Route path="/hr/roles-permissions" element={<RecruitmentRolesPermissions />}/>
      <Route path="/recruitment/evaluation-review" element={<RecruitmentRouteGuard requiredAny={["INTERVIEW_DECIDE", "INTERVIEW_SCHEDULE"]}><InterviewEvaluationReview /></RecruitmentRouteGuard>}/>
      <Route path="/recruitment/profile" element={<RecruitmentRouteGuard><RecruitmentProfile /></RecruitmentRouteGuard>}/>


    </Routes>
  );
}

export default App;
