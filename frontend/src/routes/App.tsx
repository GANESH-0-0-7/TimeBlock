import { useEffect } from "react";
import { BrowserRouter, Navigate, Outlet, Route, Routes } from "react-router-dom";
import { refreshSession } from "../api/client";
import { Empty, Spinner } from "../components/ui";
import { ForgotPassword, Login, Register, ResetPassword, TokenLanding } from "../features/auth/AuthPages";
import { DiscussionPage, DiscussionsPage, IssuePage, IssuesPage } from "../features/collaboration/IssuePages";
import { NewPullPage, PullPage, PullsPage } from "../features/collaboration/PullPages";
import { InsightsPage, RepoSettingsPage } from "../features/repository/AdminPages";
import { BranchesPage, CodePage, CommitPage, CommitsPage } from "../features/repository/CodePages";
import { RepoLayout } from "../features/repository/RepoLayout";
import { AppLayout } from "../layouts/AppLayout";
import { ProfilePage, Settings } from "../pages/Account";
import { Analytics, Dashboard, NewRepository, Notifications } from "../pages/Home";
import { Developers, Explore, Landing } from "../pages/Public";
import { useAuth } from "../store/auth";

function RequireAuth() {
  const user = useAuth((s) => s.user);
  return user ? <Outlet /> : <Navigate to="/login" replace />;
}

export function App() {
  const ready = useAuth((s) => s.ready);
  useEffect(() => { void refreshSession(); }, []);
  if (!ready) return <Spinner />;
  return <BrowserRouter>
    <Routes>
      <Route element={<AppLayout />}>
        <Route index element={<Landing />} />
        <Route path="explore" element={<Explore />} />
        <Route path="developers" element={<Developers />} />
        <Route path="login" element={<Login />} />
        <Route path="register" element={<Register />} />
        <Route path="forgot-password" element={<ForgotPassword />} />
        <Route path="reset-password" element={<ResetPassword />} />
        <Route path="verify-email" element={<TokenLanding kind="verify" />} />
        <Route path="oauth" element={<TokenLanding kind="oauth" />} />
        <Route element={<RequireAuth />}>
          <Route path="dashboard" element={<Dashboard />} />
          <Route path="new" element={<NewRepository />} />
          <Route path="notifications" element={<Notifications />} />
          <Route path="analytics" element={<Analytics />} />
          <Route path="settings" element={<Settings />} />
        </Route>
        <Route path=":owner" element={<ProfilePage />} />
        <Route path=":owner/:repo" element={<RepoLayout />}>
          <Route index element={<CodePage view="tree" />} />
          <Route path="tree/*" element={<CodePage view="tree" />} />
          <Route path="blob/*" element={<CodePage view="blob" />} />
          <Route path="commits" element={<CommitsPage />} />
          <Route path="commit/:sha" element={<CommitPage />} />
          <Route path="branches" element={<BranchesPage />} />
          <Route path="pulls" element={<PullsPage />} />
          <Route path="pulls/new" element={<NewPullPage />} />
          <Route path="pulls/:number" element={<PullPage />} />
          <Route path="issues" element={<IssuesPage />} />
          <Route path="issues/:number" element={<IssuePage />} />
          <Route path="discussions" element={<DiscussionsPage />} />
          <Route path="discussions/:id" element={<DiscussionPage />} />
          <Route path="insights" element={<InsightsPage />} />
          <Route path="settings" element={<RepoSettingsPage />} />
        </Route>
        <Route path="*" element={<Empty title="Page not found" />} />
      </Route>
    </Routes>
  </BrowserRouter>;
}
