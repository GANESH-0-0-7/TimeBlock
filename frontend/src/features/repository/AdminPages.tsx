import { useNavigate } from "react-router-dom";
import { del, get, patch, post, put } from "../../api/client";
import { ActionButton, ActionForm, Empty, Loaded, Section } from "../../components/ui";
import { useLoad } from "../../hooks/useLoad";
import { BranchSelect } from "./CodePages";
import { useRepo } from "./RepoLayout";

interface Insights { statistics: { commits: number; pullRequests: number; issues: number; contributors: number }; weeklyCommits: { label: string; value: number }[]; contributors: { label: string; value: number }[] }
interface Rule { pattern: string; requirePullRequest: boolean; requiredApprovals: number; allowForcePush: boolean }
interface Collaborator { userId: string; username: string; role: string }

export function InsightsPage() {
  const { slug, permission } = useRepo();
  const state = useLoad(() => get<Insights>(`/analytics/repositories/${slug}`), [slug]);
  return <Loaded state={state}>{({ statistics: s, weeklyCommits, contributors }) => {
    const max = Math.max(1, ...weeklyCommits.map((w) => w.value));
    return <div className="space-y-6">
      <div className="grid grid-cols-2 gap-3 md:grid-cols-4">{([["Commits", s.commits], ["Pull requests", s.pullRequests], ["Issues", s.issues], ["Contributors", s.contributors]] as const).map(([k, v]) =>
        <div key={k} className="card p-4"><p className="text-2xl font-semibold">{v}</p><p className="text-muted">{k}</p></div>)}</div>
      <Section title="Commits per week">{weeklyCommits.length ? <div className="flex h-48 items-end gap-2 p-4">{weeklyCommits.map((w) =>
        <div key={w.label} title={`${w.value} in week of ${w.label}`} className="max-w-12 flex-1 rounded-t bg-solid" style={{ height: `${(w.value / max) * 100}%` }} />)}</div> : <Empty title="No recent commits" />}</Section>
      <Section title="Top contributors">{contributors.map((c) => <div key={c.label} className="row justify-between"><span>{c.label}</span><span className="text-muted">{c.value} commits</span></div>)}</Section>
      {permission === "ADMIN" && <ActionButton onClick={async () => { await post(`/analytics/repositories/${slug}/reindex`); state.reload(); }}>Rebuild commit index from Git</ActionButton>}
    </div>;
  }}</Loaded>;
}

export function RepoSettingsPage() {
  const { slug, repository, reload, permission } = useRepo();
  const navigate = useNavigate();
  const collaborators = useLoad(() => get<Collaborator[]>(`/collab/${slug}/collaborators`), [slug]);
  const rules = useLoad(() => get<Rule[]>(`/repos/${slug}/protections`), [slug]);
  if (permission !== "ADMIN") return <Empty title="Only administrators can change settings" />;
  return <div className="space-y-6">
    <Section title="General"><div className="space-y-4 p-4">
      <ActionForm reset={false} submit="Save" onSubmit={async (v) => { await patch(`/repos/${slug}`, { description: v.description, isPrivate: v.visibility === "private" }); reload(); }}>
        <input name="description" className="field" defaultValue={repository.description} placeholder="Description" aria-label="Description" />
        <select name="visibility" className="field w-40" defaultValue={repository.isPrivate ? "private" : "public"} aria-label="Visibility"><option value="public">Public</option><option value="private">Private</option></select>
      </ActionForm>
      <div className="flex items-center gap-2">Default branch <BranchSelect value={repository.defaultBranch} onChange={async (v) => { await patch(`/repos/${slug}`, { defaultBranch: v }); reload(); }} /></div>
    </div></Section>
    <Section title="Collaborators"><Loaded state={collaborators}>{(list) => <>{list.map((c) => <div key={c.userId} className="row justify-between"><span>{c.username} <span className="badge">{c.role.toLowerCase()}</span></span>
      <ActionButton confirm={`Remove ${c.username}?`} onClick={async () => { await del(`/collab/${slug}/collaborators/${c.userId}`); collaborators.reload(); }}>Remove</ActionButton></div>)}</>}</Loaded>
      <div className="border-t p-4"><ActionForm submit="Add or update" className="flex flex-wrap gap-2" onSubmit={async (v) => { await put(`/collab/${slug}/collaborators`, v); collaborators.reload(); }}>
        <input name="username" required className="field max-w-56" placeholder="Username" aria-label="Username" />
        <select name="role" className="field w-32" defaultValue="WRITE" aria-label="Role"><option>READ</option><option>WRITE</option><option>ADMIN</option></select></ActionForm></div></Section>
    <Section title="Branch protection"><Loaded state={rules}>{(list) => <>{list.map((r) => <div key={r.pattern} className="row justify-between">
      <span><code className="font-mono font-semibold">{r.pattern}</code> <span className="text-muted">{r.requirePullRequest ? "pull request required" : "direct pushes allowed"} · {r.requiredApprovals} approval(s) · {r.allowForcePush ? "force push allowed" : "no force push"}</span></span>
      <ActionButton onClick={async () => { await del(`/repos/${slug}/protections`, { pattern: r.pattern }); rules.reload(); }}>Remove</ActionButton></div>)}</>}</Loaded>
      <div className="border-t p-4"><ActionForm submit="Protect" onSubmit={async (v) => { await put(`/repos/${slug}/protections`, { pattern: v.pattern, requirePullRequest: v.pr === "on", requiredApprovals: Number(v.approvals), allowForcePush: v.force === "on" }); rules.reload(); }}>
        <div className="flex flex-wrap items-center gap-3"><input name="pattern" required className="field max-w-56" placeholder="main or release/*" aria-label="Branch pattern" />
          <label className="flex gap-1.5"><input type="checkbox" name="pr" defaultChecked />Require pull request</label>
          <label className="flex items-center gap-1.5">Approvals <input type="number" name="approvals" min={0} max={10} defaultValue={1} className="field w-20" /></label>
          <label className="flex gap-1.5"><input type="checkbox" name="force" />Allow force push</label></div></ActionForm></div></Section>
    <Section title="Delete repository"><div className="p-4"><p className="mb-3 text-accent">This permanently removes the Git data, pull requests and issues.</p>
      <ActionForm submit="Delete repository" onSubmit={async (v) => { if (v.confirm !== slug) throw new Error(`Type ${slug} to confirm`); await del(`/repos/${slug}`); navigate("/dashboard"); }}>
        <input name="confirm" required className="field max-w-80" placeholder={slug} aria-label="Type the repository name to confirm" /></ActionForm></div></Section>
  </div>;
}
