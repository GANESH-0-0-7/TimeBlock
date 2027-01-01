import { useState } from "react";
import { useParams } from "react-router-dom";
import { del, get, http, post, put } from "../api/client";
import { ContributionPanel } from "../components/Contributions";
import { RepoList } from "../components/RepoList";
import { ActionButton, ActionForm, Loaded, PageTitle, Section, UserLink } from "../components/ui";
import { useLoad } from "../hooks/useLoad";
import { useAuth } from "../store/auth";
import type { Page, Profile, Repository } from "../types";
import { timeAgo } from "../utils/format";

export function ProfilePage() {
  const { owner = "" } = useParams();
  const me = useAuth((s) => s.user);
  const state = useLoad(() => get<{ profile: Profile; followedByMe: boolean }>(`/users/${owner}`), [owner, me?.id]);
  const repos = useLoad(() => get<Page<Repository>>("/repos", { owner }), [owner, me?.id]);
  const followers = useLoad(() => get<string[]>(`/users/${owner}/followers`), [owner]);
  return <Loaded state={state}>{({ profile: p, followedByMe }) => <div className="grid gap-6 lg:grid-cols-[18rem_1fr]">
    <aside className="space-y-3">
      {p.hasAvatar ? <img src={`/api/v1/users/${p.username}/avatar`} alt={`${p.username} avatar`} className="size-32 rounded-2xl border object-cover" />
        : <div className="grid size-32 place-items-center rounded-2xl bg-solid text-4xl font-semibold text-on-solid">{p.username[0].toUpperCase()}</div>}
      <div><h1 className="text-xl font-semibold">{p.displayName || p.username}</h1><p className="text-muted">@{p.username}</p></div>
      {p.bio && <p>{p.bio}</p>}
      {p.location && <p className="text-muted">{p.location}</p>}
      {p.website && /^https?:\/\//.test(p.website) && <a className="block break-all underline" href={p.website} rel="noreferrer nofollow" target="_blank">{p.website}</a>}
      <p className="text-muted"><b>{p.followers}</b> followers · <b>{p.following}</b> following · joined {timeAgo(p.joinedAt)}</p>
      <div className="flex flex-wrap gap-1">{p.skills.map((s) => <span className="badge" key={s}>{s}</span>)}</div>
      {me && me.username !== p.username && <ActionButton className={followedByMe ? "" : "btn-solid"} onClick={async () => {
        await (followedByMe ? del(`/users/${p.username}/follow`) : put(`/users/${p.username}/follow`)); state.reload(); followers.reload(); }}>{followedByMe ? "Unfollow" : "Follow"}</ActionButton>}
      {followers.data?.length ? <p className="text-muted">Followed by {followers.data.slice(0, 10).map((f) => <span key={f} className="mr-2"><UserLink name={f} /></span>)}</p> : null}
    </aside>
    <div className="min-w-0 space-y-6">
      <Section title="Repositories"><Loaded state={repos}>{(d) => <RepoList repos={d.items} />}</Loaded></Section>
      <ContributionPanel username={p.username} />
    </div>
  </div>}</Loaded>;
}

interface Token { id: string; name: string; prefix: string; scopes: string[]; expiresAt?: string; lastUsedAt?: string }
interface Team { id: string; name: string; ownerId: string; members: string[]; repositories: string[] }

export function Settings() {
  const user = useAuth((s) => s.user)!;
  const profile = useLoad(() => get<{ profile: Profile }>(`/users/${user.username}`), []);
  const tokens = useLoad(() => get<Token[]>("/auth/tokens"), []);
  const prefs = useLoad(() => get<Record<string, boolean>>("/notifications/preferences"), []);
  const teams = useLoad(() => get<Team[]>("/teams"), []);
  const [created, setCreated] = useState("");
  const [saved, setSaved] = useState("");
  return <>
    <PageTitle title="Account settings" sub={`${user.email}${user.emailVerified ? " · verified" : " · not verified"}`} />
    <div className="space-y-6">
      <Section title="Personal access tokens">
        <div className="p-4"><p className="mb-3 text-muted">Use a token as the password when Git asks. Your account password is never accepted over Git.</p>
          {created && <div className="mb-3 rounded-md border border-brown p-3"><p className="font-semibold">Copy this token now. It is not shown again.</p><code className="break-all font-mono">{created}</code></div>}
          <ActionForm submit="Generate token" className="flex flex-wrap items-center gap-3" onSubmit={async (v, f) => {
            const r = await post<{ token: string }>("/auth/tokens", { name: v.name, scopes: f.getAll("scope"), expiresInDays: Number(v.days) }); setCreated(r.token); tokens.reload(); }}>
            <input name="name" required className="field max-w-56" placeholder="Token name" aria-label="Token name" />
            <label className="flex gap-1.5"><input type="checkbox" name="scope" value="repo:read" defaultChecked />read</label>
            <label className="flex gap-1.5"><input type="checkbox" name="scope" value="repo:write" defaultChecked />write</label>
            <select name="days" className="field w-32" aria-label="Expiry" defaultValue="90"><option value="7">7 days</option><option value="30">30 days</option><option value="90">90 days</option><option value="365">1 year</option></select>
          </ActionForm></div>
        <Loaded state={tokens}>{(list) => <div className="border-t">{list.map((t) => <div key={t.id} className="row justify-between">
          <div><p className="font-medium">{t.name} <code className="text-muted">{t.prefix}…</code></p><p className="text-xs text-muted">{t.scopes.join(", ")} · {t.lastUsedAt ? `used ${timeAgo(t.lastUsedAt)}` : "never used"}{t.expiresAt && ` · expires ${timeAgo(t.expiresAt)}`}</p></div>
          <ActionButton confirm={`Revoke ${t.name}?`} onClick={async () => { await del(`/auth/tokens/${t.id}`); tokens.reload(); }}>Revoke</ActionButton></div>)}</div>}</Loaded>
      </Section>
      <Section title="Public profile"><div className="p-4"><Loaded state={profile}>{({ profile: p }) => <div className="grid gap-6 md:grid-cols-2">
        <ActionForm reset={false} submit="Save profile" onSubmit={async (v) => { await put("/users/me", { ...v, skills: v.skills.split(",").map((s) => s.trim()).filter(Boolean) }); setSaved("Profile saved"); }}>
          <input name="displayName" className="field" defaultValue={p.displayName} placeholder="Display name" aria-label="Display name" />
          <textarea name="bio" className="field" rows={3} defaultValue={p.bio} placeholder="Biography" aria-label="Biography" />
          <input name="location" className="field" defaultValue={p.location} placeholder="Location" aria-label="Location" />
          <input name="website" className="field" defaultValue={p.website} placeholder="https://your.site" aria-label="Website" />
          <input name="skills" className="field" defaultValue={p.skills.join(", ")} placeholder="Skills, comma separated" aria-label="Skills" />
          {saved && <p className="text-muted">{saved}</p>}
        </ActionForm>
        <ActionForm submit="Upload picture" onSubmit={async (_, form) => { await http.put("/users/me/avatar", form); setSaved("Picture updated"); }}>
          <label className="block font-medium" htmlFor="avatar">Profile picture (PNG or JPEG, up to 1 MB)</label>
          <input id="avatar" name="file" type="file" accept="image/png,image/jpeg" required />
        </ActionForm>
      </div>}</Loaded></div></Section>
      <Section title="Notifications"><Loaded state={prefs}>{(p) => <div className="flex flex-wrap gap-6 p-4">
        {[["pullRequests", "Pull requests"], ["issues", "Issues"], ["repositoryActivity", "Repository activity"], ["email", "Also send email"]].map(([key, label]) =>
          <label key={key} className="flex gap-2"><input type="checkbox" checked={p[key]} onChange={async (e) => { await put("/notifications/preferences", { ...p, [key]: e.target.checked }); prefs.reload(); }} />{label}</label>)}</div>}</Loaded></Section>
      <Section title="Teams"><div className="space-y-4 p-4">
        <ActionForm submit="Create team" className="flex flex-wrap gap-3" onSubmit={async (v) => { await post("/teams", v); teams.reload(); }}>
          <input name="name" required className="field max-w-64" placeholder="Team name" aria-label="Team name" /></ActionForm>
        <Loaded state={teams}>{(list) => <>{list.map((t) => <div key={t.id} className="rounded-lg border p-4">
          <div className="flex justify-between"><h3 className="font-semibold">{t.name}</h3>{t.ownerId === user.id && <ActionButton confirm="Delete this team and its access grants?" onClick={async () => { await del(`/teams/${t.id}`); teams.reload(); }}>Delete</ActionButton>}</div>
          <p className="my-2 text-muted">Repositories: {t.repositories.join(", ") || "none"}</p>
          <div className="mb-3 flex flex-wrap gap-2">{t.members.map((m) => <span key={m} className="badge">{m}{t.ownerId === user.id && <button className="cursor-pointer" aria-label={`Remove ${m}`} onClick={async () => { await del(`/teams/${t.id}/members/${m}`); teams.reload(); }}>×</button>}</span>)}</div>
          {t.ownerId === user.id && <div className="grid gap-3 md:grid-cols-2">
            <ActionForm submit="Add member" className="flex gap-2" onSubmit={async (v) => { await post(`/teams/${t.id}/members`, v); teams.reload(); }}><input name="username" required className="field" placeholder="Username" aria-label="Member username" /></ActionForm>
            <ActionForm submit="Grant" className="flex gap-2" onSubmit={async (v) => { const [owner, name] = v.repo.split("/"); await put(`/teams/${t.id}/repositories`, { owner, name, role: v.role }); teams.reload(); }}>
              <input name="repo" required pattern="[^/]+/[^/]+" className="field" placeholder="owner/repository" aria-label="Repository" />
              <select name="role" className="field w-28" aria-label="Role"><option>READ</option><option>WRITE</option><option>ADMIN</option></select></ActionForm>
          </div>}
        </div>)}</>}</Loaded>
      </div></Section>
    </div>
  </>;
}
