import { useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { del, get, patch, post } from "../../api/client";
import { ActionButton, ActionForm, Empty, Loaded, Section, Status, UserLink } from "../../components/ui";
import { useLoad } from "../../hooks/useLoad";
import { useAuth } from "../../store/auth";
import type { Comment, Discussion, Issue, IssueDetail } from "../../types";
import { timeAgo } from "../../utils/format";
import { useRepo } from "../repository/RepoLayout";

const PRIORITIES = ["LOW", "MEDIUM", "HIGH", "CRITICAL"];
const list = (s = "") => s.split(",").map((x) => x.trim()).filter(Boolean);

const Priority = ({ value }: { value: string }) => <span className={`badge ${value === "CRITICAL" ? "badge-brown" : value === "HIGH" ? "border-brown text-accent" : "text-muted"}`}>{value.toLowerCase()}</span>;

const Thread = ({ comments }: { comments: Comment[] }) => <>{comments.map((c) => <div key={c.id} className="card p-4">
  <p className="text-muted"><UserLink name={c.authorName} /> · {timeAgo(c.createdAt)}</p><p className="mt-1 whitespace-pre-wrap">{c.body}</p></div>)}</>;

export function IssuesPage() {
  const { slug, base, canWrite } = useRepo();
  const user = useAuth((s) => s.user);
  const [filter, setFilter] = useState({ status: "OPEN", q: "", label: "" });
  const [creating, setCreating] = useState(false);
  const state = useLoad(() => get<Issue[]>(`/issues/${slug}`, filter), [slug, filter]);
  return <div className="space-y-4">
    <div className="flex flex-wrap gap-2">
      {["OPEN", "CLOSED"].map((s) => <button key={s} className={`btn ${filter.status === s ? "btn-solid" : ""}`} onClick={() => setFilter({ ...filter, status: s })}>{s.toLowerCase()}</button>)}
      <input className="field w-48" placeholder="Search titles" aria-label="Search titles" value={filter.q} onChange={(e) => setFilter({ ...filter, q: e.target.value })} />
      <input className="field w-36" placeholder="Label" aria-label="Filter by label" value={filter.label} onChange={(e) => setFilter({ ...filter, label: e.target.value })} />
      {user && <button className="btn btn-brown ml-auto" onClick={() => setCreating(!creating)}>New issue</button>}
    </div>
    {creating && <div className="card p-4"><ActionForm submit="Create issue" onSubmit={async (v) => {
      await post(`/issues/${slug}`, { title: v.title, body: v.body, priority: v.priority, labels: list(v.labels), assignees: list(v.assignees) }); setCreating(false); state.reload(); }}>
      <input name="title" required maxLength={200} className="field" placeholder="Title" aria-label="Title" />
      <textarea name="body" rows={4} className="field" placeholder="Describe the issue" aria-label="Description" />
      {canWrite && <div className="grid gap-3 md:grid-cols-3">
        <select name="priority" className="field" defaultValue="MEDIUM" aria-label="Priority">{PRIORITIES.map((p) => <option key={p}>{p}</option>)}</select>
        <input name="labels" className="field" placeholder="Labels, comma separated" aria-label="Labels" />
        <input name="assignees" className="field" placeholder="Assignees, comma separated" aria-label="Assignees" /></div>}
    </ActionForm></div>}
    <Loaded state={state}>{(items) => <div className="card overflow-hidden">{items.length === 0 ? <Empty title="No matching issues" /> : items.map(({ issue: i, labels, assignees }) =>
      <Link key={i.id} to={`${base}/issues/${i.number}`} className="row justify-between hover:bg-panel">
        <div><p className="font-semibold">{i.title} {labels.map((l) => <span key={l} className="badge ml-1">{l}</span>)}</p>
          <p className="text-xs text-muted">#{i.number} by {i.authorName} · {timeAgo(i.createdAt)}{assignees.length > 0 && ` · assigned to ${assignees.join(", ")}`}</p></div>
        <Priority value={i.priority} /></Link>)}</div>}</Loaded>
  </div>;
}

export function IssuePage() {
  const { slug, base } = useRepo();
  const { number } = useParams();
  const user = useAuth((s) => s.user);
  const navigate = useNavigate();
  const url = `/issues/${slug}/${number}`;
  const state = useLoad(() => get<IssueDetail>(url), [url]);
  return <Loaded state={state}>{({ issue: { issue: i, labels, assignees }, comments, canEdit, canTriage, canDelete }) => <div className="grid gap-6 lg:grid-cols-[1fr_17rem]">
    <div className="space-y-4">
      <h2 className="text-xl font-semibold">{i.title} <span className="font-normal text-muted">#{i.number}</span></h2>
      <p><Status value={i.status} /> <span className="text-muted">opened by {i.authorName} {timeAgo(i.createdAt)}</span></p>
      <p className="card whitespace-pre-wrap p-4">{i.body || "No description."}</p>
      <Thread comments={comments} />
      {user && <ActionForm submit="Comment" onSubmit={async (v) => { await post(`${url}/comments`, v); state.reload(); }}>
        <textarea name="body" required rows={3} className="field" placeholder="Leave a comment" aria-label="Comment" /></ActionForm>}
      <div className="flex gap-2">
        {canEdit && <ActionButton onClick={async () => { await patch(url, { status: i.status === "OPEN" ? "CLOSED" : "OPEN" }); state.reload(); }}>{i.status === "OPEN" ? "Close issue" : "Reopen issue"}</ActionButton>}
        {canDelete && <ActionButton confirm="Delete this issue permanently?" onClick={async () => { await del(url); navigate(`${base}/issues`); }}>Delete</ActionButton>}
      </div>
    </div>
    <aside className="space-y-4">
      <div className="card space-y-2 p-4"><p>Priority <Priority value={i.priority} /></p><p>Labels: {labels.join(", ") || "none"}</p><p>Assignees: {assignees.join(", ") || "nobody"}</p></div>
      {canEdit && <details className="card p-4"><summary className="cursor-pointer font-medium">Edit</summary><div className="mt-3"><ActionForm reset={false} submit="Save" onSubmit={async (v) => {
        await patch(url, { title: v.title, body: v.body, ...(canTriage ? { priority: v.priority, labels: list(v.labels), assignees: list(v.assignees) } : {}) }); state.reload(); }}>
        <input name="title" required className="field" defaultValue={i.title} aria-label="Title" />
        <textarea name="body" rows={4} className="field" defaultValue={i.body} aria-label="Description" />
        {canTriage && <><select name="priority" className="field" defaultValue={i.priority} aria-label="Priority">{PRIORITIES.map((p) => <option key={p}>{p}</option>)}</select>
          <input name="labels" className="field" defaultValue={labels.join(", ")} placeholder="Labels" aria-label="Labels" />
          <input name="assignees" className="field" defaultValue={assignees.join(", ")} placeholder="Assignees" aria-label="Assignees" /></>}
      </ActionForm></div></details>}
    </aside>
  </div>}</Loaded>;
}

export function DiscussionsPage() {
  const { slug, base } = useRepo();
  const user = useAuth((s) => s.user);
  const state = useLoad(() => get<Discussion[]>(`/collab/${slug}/discussions`), [slug]);
  return <div className="space-y-6">
    <Loaded state={state}>{(items) => <div className="card overflow-hidden">{items.length === 0 ? <Empty title="No discussions yet" /> : items.map((d) =>
      <Link key={d.id} to={`${base}/discussions/${d.id}`} className="row hover:bg-panel"><div><p className="font-semibold">{d.title}</p><p className="text-xs text-muted">{d.authorName} · {timeAgo(d.createdAt)}</p></div></Link>)}</div>}</Loaded>
    {user && <Section title="Start a discussion"><div className="p-4"><ActionForm submit="Post" onSubmit={async (v) => { await post(`/collab/${slug}/discussions`, v); state.reload(); }}>
      <input name="title" required className="field" placeholder="Title" aria-label="Title" />
      <textarea name="body" required rows={4} className="field" placeholder="What is on your mind?" aria-label="Body" /></ActionForm></div></Section>}
  </div>;
}

export function DiscussionPage() {
  const { slug } = useRepo();
  const { id } = useParams();
  const user = useAuth((s) => s.user);
  const url = `/collab/${slug}/discussions/${id}`;
  const state = useLoad(() => get<{ discussion: Discussion; comments: Comment[] }>(url), [url]);
  return <Loaded state={state}>{({ discussion: d, comments }) => <div className="space-y-4">
    <h2 className="text-xl font-semibold">{d.title}</h2>
    <div className="card p-4"><p className="text-muted"><UserLink name={d.authorName} /> · {timeAgo(d.createdAt)}</p><p className="mt-1 whitespace-pre-wrap">{d.body}</p></div>
    <Thread comments={comments} />
    {user && <ActionForm submit="Reply" onSubmit={async (v) => { await post(`${url}/comments`, v); state.reload(); }}><textarea name="body" required rows={3} className="field" placeholder="Reply" aria-label="Reply" /></ActionForm>}
  </div>}</Loaded>;
}
