import { zodResolver } from "@hookform/resolvers/zod";
import { useState } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate } from "react-router-dom";
import type { z } from "zod";
import { errorMessage, get, post } from "../api/client";
import { Calendar, ContributionPanel } from "../components/Contributions";
import { RepoList } from "../components/RepoList";
import { Alert, Empty, Loaded, PageTitle, Section } from "../components/ui";
import { repositorySchema } from "../features/auth/schemas";
import { useLoad } from "../hooks/useLoad";
import { useAuth } from "../store/auth";
import type { Contributions, Issue, Notification, Page, Pull, Repository } from "../types";
import { timeAgo } from "../utils/format";

export function Dashboard() {
  const user = useAuth((s) => s.user)!;
  const repos = useLoad(() => get<Page<Repository>>("/repos", { mine: true }), []);
  const pulls = useLoad(() => get<Pull[]>("/collab/pulls/mine"), []);
  const issues = useLoad(() => get<Issue[]>("/issues/assigned"), []);
  const recent: string[] = JSON.parse(localStorage.getItem("tb-recent") ?? "[]");
  return <>
    <PageTitle title={`Welcome back, ${user.username}`} action={<Link to="/new" className="btn btn-solid">New repository</Link>} />
    <div className="grid gap-6 lg:grid-cols-[1fr_20rem]">
      <div className="min-w-0 space-y-6">
        <Section title="Your repositories"><Loaded state={repos}>{(d) => <RepoList repos={d.items} empty="Create your first repository" />}</Loaded></Section>
        <ContributionPanel username={user.username} />
      </div>
      <aside className="space-y-6">
        <Section title="Recently visited">{recent.length ? recent.map((r) => <Link key={r} to={`/${r}`} className="row hover:bg-panel">{r}</Link>) : <Empty title="Nothing yet" />}</Section>
        <Section title="Your open pull requests"><Loaded state={pulls}>{(d) => d.length ? <>{d.map((p) =>
          <Link key={p.id} to={`/${p.repositoryName}/pulls/${p.number}`} className="row hover:bg-panel"><div><p>{p.title}</p><p className="text-xs text-muted">{p.repositoryName} #{p.number}</p></div></Link>)}</> : <Empty title="None open" />}</Loaded></Section>
        <Section title="Assigned issues"><Loaded state={issues}>{(d) => d.length ? <>{d.map(({ issue: i }) =>
          <Link key={i.id} to={`/${i.repositoryName}/issues/${i.number}`} className="row hover:bg-panel"><div><p>{i.title}</p><p className="text-xs text-muted">{i.repositoryName} #{i.number}</p></div></Link>)}</> : <Empty title="Nothing assigned" />}</Loaded></Section>
      </aside>
    </div>
  </>;
}

export function NewRepository() {
  const navigate = useNavigate();
  const [error, setError] = useState("");
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<z.infer<typeof repositorySchema>>({
    resolver: zodResolver(repositorySchema), defaultValues: { name: "", description: "", isPrivate: false, initReadme: true },
  });
  return <div className="mx-auto max-w-xl">
    <PageTitle title="Create a repository" />
    <form className="card space-y-4 p-6" onSubmit={handleSubmit(async (values) => {
      try { const r = await post<Repository>("/repos", values); navigate(`/${r.owner}/${r.name}`); } catch (e) { setError(errorMessage(e)); }
    })}>
      <label className="block"><span className="mb-1 block font-medium">Name</span><input className="field" {...register("name")} />
        {errors.name && <span className="text-xs text-accent">{errors.name.message}</span>}</label>
      <label className="block"><span className="mb-1 block font-medium">Description</span><input className="field" {...register("description")} /></label>
      <label className="flex items-center gap-2"><input type="checkbox" {...register("isPrivate")} /> Private — only you and collaborators</label>
      <label className="flex items-center gap-2"><input type="checkbox" {...register("initReadme")} /> Initialise with a README</label>
      {error && <Alert>{error}</Alert>}
      <button className="btn btn-solid" disabled={isSubmitting}>Create repository</button>
    </form>
  </div>;
}

export function Notifications() {
  const state = useLoad(() => get<{ items: Notification[]; unread: number }>("/notifications"), []);
  const navigate = useNavigate();
  const changed = () => { window.dispatchEvent(new Event("tb:notifications")); state.reload(); };
  return <>
    <PageTitle title="Notifications" action={<button className="btn" onClick={() => post("/notifications/read-all").then(changed)}>Mark all read</button>} />
    <Loaded state={state}>{(d) => <div className="card overflow-hidden">{d.items.length === 0 ? <Empty title="You're all caught up" /> : d.items.map((n) =>
      <button key={n.id} className="row w-full cursor-pointer justify-between text-left hover:bg-panel" onClick={() => post(`/notifications/${n.id}/read`).then(() => { changed(); navigate(n.link); })}>
        <span className={n.isRead ? "text-muted" : "font-semibold"}>{!n.isRead && <span className="mr-2 inline-block size-2 rounded-full bg-brown" />}{n.title}</span>
        <time className="shrink-0 text-xs text-muted">{timeAgo(n.createdAt)}</time></button>)}</div>}</Loaded>
  </>;
}

export function Analytics() {
  const user = useAuth((s) => s.user)!;
  const [year, setYear] = useState(new Date().getFullYear());
  const state = useLoad(() => get<Contributions>(`/analytics/users/${user.username}/contributions`, { year }), [year]);
  return <>
    <PageTitle title="Developer analytics" action={<select className="field w-32" aria-label="Year" value={year} onChange={(e) => setYear(Number(e.target.value))}>
      {[0, 1, 2, 3].map((n) => <option key={n}>{new Date().getFullYear() - n}</option>)}</select>} />
    <Loaded state={state}>{(data) => {
      const months = Array.from({ length: 12 }, (_, m) => Object.entries(data.days).filter(([d]) => Number(d.slice(5, 7)) === m + 1).reduce((s, [, n]) => s + n, 0));
      const max = Math.max(1, ...months);
      return <div className="space-y-6">
        <Section title="Contribution calendar"><Calendar data={data} /></Section>
        <Section title="Monthly activity"><div className="flex h-52 items-end gap-2 p-4">{months.map((n, m) =>
          <div key={m} className="flex h-full flex-1 flex-col items-center justify-end gap-1"><span className="text-xs text-muted">{n || ""}</span>
            <div className="w-full rounded-t bg-solid" style={{ height: `${(n / max) * 80}%` }} />
            <span className="text-xs text-muted">{"JFMAMJJASOND"[m]}</span></div>)}</div></Section>
      </div>;
    }}</Loaded>
  </>;
}

