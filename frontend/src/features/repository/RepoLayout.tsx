import { Eye, GitFork, Lock, Star } from "lucide-react";
import { useEffect } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate, useOutletContext, useParams } from "react-router-dom";
import { del, get, post, put } from "../../api/client";
import { ActionButton, Loaded } from "../../components/ui";
import { useLoad } from "../../hooks/useLoad";
import { useAuth } from "../../store/auth";
import type { RepoDetail, Repository } from "../../types";

export interface RepoContext extends RepoDetail { slug: string; base: string; canWrite: boolean; reload: () => void }
export const useRepo = () => useOutletContext<RepoContext>();

export function RepoLayout() {
  const { owner, repo } = useParams();
  const slug = `${owner}/${repo}`;
  const user = useAuth((s) => s.user);
  const navigate = useNavigate();
  const { pathname } = useLocation();
  const state = useLoad(() => get<RepoDetail>(`/repos/${slug}`), [slug, user?.id]);

  useEffect(() => {
    if (!state.data) return;
    const recent: string[] = JSON.parse(localStorage.getItem("tb-recent") ?? "[]");
    localStorage.setItem("tb-recent", JSON.stringify([slug, ...recent.filter((r) => r !== slug)].slice(0, 5)));
  }, [slug, state.data]);

  return <Loaded state={state}>{(d) => {
    const r = d.repository;
    const base = `/${r.owner}/${r.name}`;
    const toggle = async (what: "star" | "watch", on: boolean) => { await (on ? put(`/repos/${slug}/${what}`) : del(`/repos/${slug}/${what}`)); state.reload(); };
    const tabs = [["", "Code"], ["commits", "Commits"], ["branches", "Branches"], ["pulls", "Pull requests"], ["issues", "Issues"], ["discussions", "Discussions"], ["insights", "Insights"], ...(d.permission === "ADMIN" ? [["settings", "Settings"]] : [])];
    const browsingFiles = /^\/[^/]+\/[^/]+\/(tree|blob)(\/|$)/.test(pathname);
    const context: RepoContext = { ...d, slug, base, canWrite: d.permission !== "READ", reload: state.reload };
    return <>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-xl font-semibold"><Link to={`/${r.owner}`} className="hover:underline">{r.owner}</Link> <span className="text-muted">/</span> <Link to={base} className="hover:underline">{r.name}</Link>
            <span className="badge ml-2 align-middle text-muted">{r.isPrivate && <Lock className="size-3" />}{r.isPrivate ? "Private" : "Public"}</span></h1>
          {r.forkedFrom && <p className="text-xs text-muted">forked from <Link className="underline" to={`/${r.forkedFrom}`}>{r.forkedFrom}</Link></p>}
          {r.description && <p className="mt-1 text-muted">{r.description}</p>}
        </div>
        <div className="flex flex-wrap gap-2">
          {user ? <>
            <ActionButton onClick={() => toggle("watch", !d.watching)}><Eye className="size-4" />{d.watching ? "Unwatch" : "Watch"} <b>{r.watchers}</b></ActionButton>
            <ActionButton onClick={() => toggle("star", !d.starred)}><Star className={`size-4 ${d.starred ? "fill-current" : ""}`} />{d.starred ? "Starred" : "Star"} <b>{r.stars}</b></ActionButton>
            <ActionButton onClick={async () => { const f = await post<Repository>(`/repos/${slug}/fork`, {}); navigate(`/${f.owner}/${f.name}`); }}><GitFork className="size-4" />Fork <b>{r.forks}</b></ActionButton>
          </> : <span className="text-muted">★ {r.stars} · ⑂ {r.forks}</span>}
        </div>
      </div>
      <nav className="my-5 flex gap-1 overflow-x-auto border-b">
        {tabs.map(([path, label]) => <NavLink key={label} end={path === ""} to={path ? `${base}/${path}` : base}
          className={({ isActive }) => `whitespace-nowrap border-b-2 px-3 py-2 transition ${isActive || (path === "" && browsingFiles) ? "border-b-brown font-semibold" : "border-b-transparent text-muted hover:text-fg"}`}>{label}</NavLink>)}
      </nav>
      <Outlet context={context} />
    </>;
  }}</Loaded>;
}
