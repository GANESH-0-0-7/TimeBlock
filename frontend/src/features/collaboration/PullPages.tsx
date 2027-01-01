import { useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { get, patch, post } from "../../api/client";
import { DiffViewer } from "../../components/Code";
import { ActionButton, ActionForm, Alert, Empty, Loaded, Section, Status, UserLink } from "../../components/ui";
import { useLoad } from "../../hooks/useLoad";
import { useAuth } from "../../store/auth";
import type { Comparison, Pull, PullDetail } from "../../types";
import { timeAgo } from "../../utils/format";
import { BranchSelect, CommitRows } from "../repository/CodePages";
import { useRepo } from "../repository/RepoLayout";

export function PullsPage() {
  const { slug, base } = useRepo();
  const user = useAuth((s) => s.user);
  const [status, setStatus] = useState("OPEN");
  const state = useLoad(() => get<Pull[]>(`/collab/${slug}/pulls`, { status }), [slug, status]);
  return <div className="space-y-4">
    <div className="flex justify-between"><div className="flex gap-2">{["OPEN", "MERGED", "CLOSED"].map((s) =>
      <button key={s} className={`btn ${s === status ? "btn-solid" : ""}`} onClick={() => setStatus(s)}>{s.toLowerCase()}</button>)}</div>
      {user && <Link className="btn btn-brown" to={`${base}/pulls/new`}>New pull request</Link>}</div>
    <Loaded state={state}>{(list) => <div className="card overflow-hidden">{list.length === 0 ? <Empty title={`No ${status.toLowerCase()} pull requests`} /> : list.map((p) =>
      <Link key={p.id} to={`${base}/pulls/${p.number}`} className="row justify-between hover:bg-panel">
        <div><p className="font-semibold">{p.title}</p><p className="text-xs text-muted">#{p.number} by {p.authorName} · {p.headBranch} → {p.baseBranch} · {timeAgo(p.createdAt)}</p></div><Status value={p.status} /></Link>)}</div>}</Loaded>
  </div>;
}

export function NewPullPage() {
  const { slug, base, repository } = useRepo();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const into = params.get("base") ?? repository.defaultBranch;
  const head = params.get("head") ?? repository.defaultBranch;
  const compare = useLoad(() => (into === head ? Promise.resolve(null) : get<Comparison>(`/git/${slug}/compare`, { base: into, head })), [slug, into, head]);
  return <div className="space-y-4">
    <h2 className="text-lg font-semibold">Compare branches</h2>
    <div className="flex flex-wrap items-center gap-2">base <BranchSelect label="Base branch" value={into} onChange={(v) => setParams({ base: v, head })} />
      ← compare <BranchSelect label="Compare branch" value={head} onChange={(v) => setParams({ base: into, head: v })} /></div>
    <Loaded state={compare}>{(c) => !c ? <Empty title="Choose two different branches" /> : c.ahead === 0 ? <Empty title="There is nothing to compare" /> : <>
      {!c.mergeable && <Alert>These branches conflict in {c.conflicts.join(", ")}. You can still open the pull request and resolve it.</Alert>}
      <div className="card p-4"><ActionForm submit="Create pull request" onSubmit={async (v) => { const p = await post<Pull>(`/collab/${slug}/pulls`, { ...v, base: into, head }); navigate(`${base}/pulls/${p.number}`); }}>
        <input name="title" required maxLength={200} className="field" defaultValue={c.commits[0]?.message.split("\n")[0]} key={head} aria-label="Title" />
        <textarea name="description" rows={4} className="field" placeholder="Describe your change" aria-label="Description" /></ActionForm></div>
      <Section title={`${c.ahead} commit(s)`}><CommitRows commits={c.commits} /></Section>
      <DiffViewer files={c.files} /></>}</Loaded>
  </div>;
}

export function PullPage() {
  const { slug, base, canWrite } = useRepo();
  const { number } = useParams();
  const user = useAuth((s) => s.user);
  const url = `/collab/${slug}/pulls/${number}`;
  const state = useLoad(() => get<PullDetail>(url), [url]);
  const [strategy, setStrategy] = useState("merge");
  return <Loaded state={state}>{({ pull: p, comparison: c, reviews, comments, blockers, canMerge, approvals, requiredApprovals }) => {
    const own = user?.id === p.authorId;
    const timeline = [...reviews.map((r) => ({ ...r, who: r.reviewerName, label: r.state.toLowerCase().replace("_", " "), text: r.body, where: "" })),
      ...comments.map((m) => ({ ...m, who: m.authorName, label: "commented", text: m.body, where: m.path ? `${m.path}${m.line ? `:${m.line}` : ""}` : "" }))]
      .sort((a, b) => a.createdAt.localeCompare(b.createdAt));
    return <div className="space-y-5">
      <div><h2 className="text-xl font-semibold">{p.title} <span className="font-normal text-muted">#{p.number}</span></h2>
        <p className="mt-1 text-muted"><Status value={p.status} /> <UserLink name={p.authorName} /> wants to merge <code className="font-mono">{p.headBranch}</code> into <code className="font-mono">{p.baseBranch}</code>{p.mergedBy && ` · merged by ${p.mergedBy}`}</p></div>
      {p.description && <p className="card whitespace-pre-wrap p-4">{p.description}</p>}
      {timeline.length > 0 && <Section title="Conversation">{timeline.map((t) => <div key={t.id} className="border-b p-4 last:border-b-0">
        <p className="text-muted"><b>{t.who}</b> {t.label} · {timeAgo(t.createdAt)}{t.where && <code className="ml-2 font-mono">{t.where}</code>}</p>
        {t.text && <p className="mt-1 whitespace-pre-wrap">{t.text}</p>}</div>)}</Section>}
      {p.status === "OPEN" && <div className="card space-y-3 p-4">
        <p className="font-semibold">{approvals} approval(s){requiredApprovals > 0 && ` of ${requiredApprovals} required`}</p>
        {blockers.length ? blockers.map((b) => <Alert key={b}>{b}</Alert>) : <p>This branch has no conflicts and can be merged.</p>}
        {c && !c.mergeable && <pre className="overflow-x-auto rounded-md border p-3 font-mono text-xs leading-5">{`git fetch origin\ngit checkout ${p.headBranch}\ngit merge origin/${p.baseBranch}\n# resolve conflicts, then\ngit commit\ngit push origin ${p.headBranch}`}</pre>}
        <div className="flex flex-wrap gap-2">
          {canWrite && c && <><select className="field w-44" aria-label="Merge strategy" value={strategy} onChange={(e) => setStrategy(e.target.value)}><option value="merge">Merge commit</option><option value="squash">Squash and merge</option></select>
            <ActionButton className={`btn-solid ${canMerge ? "" : "pointer-events-none opacity-50"}`} onClick={async () => { await post(`${url}/merge`, { strategy, expectedHead: c.headSha }); state.reload(); }}>Merge pull request</ActionButton></>}
          {(own || canWrite) && <ActionButton onClick={async () => { await patch(url, { status: "CLOSED" }); state.reload(); }}>Close</ActionButton>}
        </div></div>}
      {p.status === "CLOSED" && (own || canWrite) && <ActionButton onClick={async () => { await patch(url, { status: "OPEN" }); state.reload(); }}>Reopen</ActionButton>}
      {user && <div className="grid gap-4 md:grid-cols-2">
        {p.status === "OPEN" && c && <Section title="Review"><div className="p-4"><ActionForm submit="Submit review" onSubmit={async (v) => { await post(`${url}/reviews`, { ...v, commitSha: c.headSha }); state.reload(); }}>
          <select name="state" className="field" aria-label="Verdict"><option value="COMMENTED">Comment</option>{!own && <><option value="APPROVED">Approve</option><option value="CHANGES_REQUESTED">Request changes</option></>}</select>
          <textarea name="body" rows={3} className="field" placeholder="Review summary" aria-label="Review summary" /></ActionForm></div></Section>}
        <Section title="Comment"><div className="p-4"><ActionForm submit="Add comment" onSubmit={async (v) => { await post(`${url}/comments`, { body: v.body, path: v.path || null, line: v.line ? Number(v.line) : null }); state.reload(); }}>
          <textarea name="body" required rows={3} className="field" placeholder="Leave a comment" aria-label="Comment" />
          <div className="flex gap-2"><select name="path" className="field" aria-label="File"><option value="">General comment</option>{c?.files.map((f) => <option key={f.path}>{f.path}</option>)}</select>
            <input name="line" type="number" min={1} className="field w-24" placeholder="Line" aria-label="Line" /></div></ActionForm></div></Section>
      </div>}
      {c && <><Section title={`${c.commits.length} commit(s)`}><CommitRows commits={c.commits} /></Section><DiffViewer files={c.files} /></>}
      <Link className="underline" to={`${base}/pulls`}>Back to pull requests</Link>
    </div>;
  }}</Loaded>;
}
