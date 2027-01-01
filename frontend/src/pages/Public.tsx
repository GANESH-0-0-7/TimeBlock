import { GitBranch, GitPullRequest, ShieldCheck } from "lucide-react";
import { useState } from "react";
import { Link, Navigate } from "react-router-dom";
import { get } from "../api/client";
import { RepoList } from "../components/RepoList";
import { Empty, Loaded, PageTitle } from "../components/ui";
import { useLoad } from "../hooks/useLoad";
import { useAuth } from "../store/auth";
import type { Page, Profile, Repository } from "../types";

const FEATURES = [
  { icon: GitBranch, title: "Real Git hosting", text: "Clone, push, pull and fetch over Git Smart HTTP, backed by bare repositories." },
  { icon: GitPullRequest, title: "Review together", text: "Pull requests, line comments, approvals and conflict detection before anything merges." },
  { icon: ShieldCheck, title: "Guard your branches", text: "Private repositories, roles, teams, scoped access tokens and protected branches." },
];

export function Landing() {
  const user = useAuth((s) => s.user);
  if (user) return <Navigate to="/dashboard" replace />;
  return <div className="py-8 md:py-16">
    <div className="grid items-center gap-10 lg:grid-cols-2">
      <div>
        <p className="badge mb-5 text-accent">Git-powered collaboration platform</p>
        <h1 className="text-4xl font-semibold leading-[1.08] tracking-tight md:text-5xl xl:text-[3.4rem]">Every Commit.<br />Every Collaboration.<br /><span className="text-accent">Every Moment.</span></h1>
        <p className="mt-5 max-w-md text-base text-muted">Host repositories on your own machine and work with your team using the Git you already know.</p>
        <div className="mt-7 flex gap-3"><Link to="/register" className="btn btn-solid">Create an account</Link><Link to="/explore" className="btn">Explore repositories</Link></div>
      </div>
      <div className="card overflow-hidden">
        <div className="border-b px-4 py-2 text-xs text-muted">PowerShell</div>
        <pre className="overflow-x-auto p-5 font-mono text-[13px] leading-7">{`git clone http://localhost:8080/ganesh/project.git
cd project
git checkout -b feature/login
git add .
git commit -m "Add login functionality"
git push origin feature/login`}</pre>
      </div>
    </div>
    <div className="mt-16 grid gap-4 md:grid-cols-3">
      {FEATURES.map(({ icon: Icon, title, text }) => <article key={title} className="card p-5 transition hover:border-fg">
        <Icon className="size-5 text-accent" /><h2 className="mt-4 font-semibold">{title}</h2><p className="mt-1.5 text-muted">{text}</p></article>)}
    </div>
  </div>;
}

function Pager({ page, total, size, set }: { page: number; total: number; size: number; set: (p: number) => void }) {
  if (total <= size) return null;
  return <div className="mt-4 flex justify-between"><button className="btn" disabled={page === 0} onClick={() => set(page - 1)}>Previous</button>
    <button className="btn" disabled={(page + 1) * size >= total} onClick={() => set(page + 1)}>Next</button></div>;
}

export function Explore() {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const state = useLoad(() => get<Page<Repository>>("/repos", { q, page }), [q, page]);
  return <>
    <PageTitle title="Explore repositories" sub="Public projects, plus private ones you can access." />
    <input className="field mb-4 max-w-md" placeholder="Search repositories" aria-label="Search repositories" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
    <Loaded state={state}>{(data) => <><div className="card overflow-hidden"><RepoList repos={data.items} empty="No repositories found" /></div>
      <Pager page={page} total={data.total} size={20} set={setPage} /></>}</Loaded>
  </>;
}

export function Developers() {
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const state = useLoad(() => get<Page<Profile>>("/users", { q, page }), [q, page]);
  return <>
    <PageTitle title="Developer directory" />
    <input className="field mb-4 max-w-md" placeholder="Search developers" aria-label="Search developers" value={q} onChange={(e) => { setQ(e.target.value); setPage(0); }} />
    <Loaded state={state}>{(data) => data.items.length === 0 ? <Empty title="No developers found" /> : <>
      <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">{data.items.map((p) => <Link key={p.userId} to={`/${p.username}`} className="card p-4 transition hover:border-fg">
        <p className="font-semibold">{p.displayName || p.username}</p><p className="text-muted">@{p.username}</p>
        <p className="mt-2 line-clamp-2 text-muted">{p.bio}</p>
        <div className="mt-3 flex flex-wrap gap-1">{p.skills.slice(0, 4).map((s) => <span key={s} className="badge">{s}</span>)}</div></Link>)}</div>
      <Pager page={page} total={data.total} size={24} set={setPage} /></>}</Loaded>
  </>;
}
