import { Bell, Blocks, Moon, Plus, Sun } from "lucide-react";
import { useEffect, useState } from "react";
import { Link, NavLink, Outlet, useNavigate } from "react-router-dom";
import { get, post } from "../api/client";
import { openNotificationStream } from "../services/notificationStream";
import { useAuth } from "../store/auth";

export const Logo = () => <Link to="/" className="flex items-center gap-2 font-semibold tracking-tight">
  <span className="grid size-7 place-items-center rounded-md bg-solid text-on-solid"><Blocks className="size-4" /></span>TimeBlock</Link>;

export function AppLayout() {
  const { user, offline, setSession } = useAuth();
  const navigate = useNavigate();
  const [dark, setDark] = useState(() => document.documentElement.classList.contains("dark"));
  const [unread, setUnread] = useState(0);

  useEffect(() => {
    document.documentElement.classList.toggle("dark", dark);
    localStorage.setItem("tb-theme", dark ? "dark" : "light");
  }, [dark]);

  useEffect(() => {
    if (!user) return;
    const load = () => get<{ unread: number }>("/notifications").then((r) => setUnread(r.unread), () => {});
    load();
    window.addEventListener("tb:notifications", load);
    const close = openNotificationStream(() => window.dispatchEvent(new Event("tb:notifications")));
    return () => { close(); window.removeEventListener("tb:notifications", load); };
  }, [user]);

  const link = ({ isActive }: { isActive: boolean }) => `rounded-md px-2.5 py-1.5 transition hover:bg-panel ${isActive ? "bg-panel font-semibold" : "text-muted"}`;

  return <div className="flex min-h-screen flex-col">
    <header className="sticky top-0 z-10 border-b bg-bg">
      <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-x-4 gap-y-2 px-4 py-2.5">
        <Logo />
        <nav className="order-last flex w-full gap-1 overflow-x-auto md:order-none md:w-auto">
          {user && <NavLink to="/dashboard" className={link}>Dashboard</NavLink>}
          <NavLink to="/explore" className={link}>Explore</NavLink>
          <NavLink to="/developers" className={link}>Developers</NavLink>
          {user && <><NavLink to="/analytics" className={link}>Analytics</NavLink><NavLink to="/settings" className={link}>Settings</NavLink></>}
        </nav>
        <div className="ml-auto flex items-center gap-2">
          <button className="btn w-9 !px-0" onClick={() => setDark(!dark)} aria-label="Toggle colour theme">{dark ? <Sun className="size-4" /> : <Moon className="size-4" />}</button>
          {user ? <>
            <Link to="/new" className="btn w-9 !px-0" aria-label="New repository"><Plus className="size-4" /></Link>
            <Link to="/notifications" className="btn relative w-9 !px-0" aria-label={`Notifications, ${unread} unread`}><Bell className="size-4" />
              {unread > 0 && <span className="badge-brown absolute -right-1.5 -top-1.5 rounded-full px-1.5 text-[10px]">{unread}</span>}</Link>
            <Link to={`/${user.username}`} className="btn">{user.username}</Link>
            <button className="btn" onClick={async () => { await post("/auth/logout").catch(() => {}); setSession(null); navigate("/"); }}>Sign out</button>
          </> : <><Link to="/login" className="btn">Sign in</Link><Link to="/register" className="btn btn-solid">Register</Link></>}
        </div>
      </div>
    </header>
    {offline && <div role="status" className="border-b bg-brown px-4 py-2 text-center text-cream">
      The TimeBlock API is not reachable from here. Start the Java services locally (see README) to sign in and use repositories.</div>}
    <main className="mx-auto w-full max-w-6xl flex-1 px-4 py-8"><Outlet /></main>
    <footer className="border-t px-4 py-6 text-center text-xs text-muted">TimeBlock · Every Commit. Every Collaboration. Every Moment.</footer>
  </div>;
}
