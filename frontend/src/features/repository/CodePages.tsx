import { Copy, File, Folder, History } from "lucide-react";
import { useState } from "react";
import { Link, useNavigate, useParams, useSearchParams } from "react-router-dom";
import { del, get, post, put } from "../../api/client";
import { CodeView, DiffViewer } from "../../components/Code";
import { ActionButton, ActionForm, Empty, Loaded, Section } from "../../components/ui";
import { useLoad } from "../../hooks/useLoad";
import type { Blob, Branch, Commit, FileDiff, Tag, Tree } from "../../types";
import { bytes, timeAgo } from "../../utils/format";
import { useRepo } from "./RepoLayout";

const enc = encodeURIComponent;

export function BranchSelect({ value, onChange, label = "Branch" }: { value: string; onChange: (v: string) => void; label?: string }) {
  const { slug } = useRepo();
  const { data } = useLoad(() => get<Branch[]>(`/git/${slug}/branches`), [slug]);
  const names = data?.map((b) => b.name) ?? [];
  return <select aria-label={label} className="field w-auto max-w-60" value={value} onChange={(e) => onChange(e.target.value)}>
    {!names.includes(value) && <option value={value}>{value}</option>}
    {names.map((n) => <option key={n}>{n}</option>)}
  </select>;
}

function CommitRows({ commits }: { commits: Commit[] }) {
  const { base } = useRepo();
  if (!commits.length) return <Empty title="No commits" />;
  return <>{commits.map((c) => <div key={c.sha} className="row justify-between">
    <div className="min-w-0"><Link to={`${base}/commit/${c.sha}`} className="block truncate font-medium hover:underline">{c.message.split("\n")[0]}</Link>
      <p className="text-xs text-muted">{c.authorName} committed {timeAgo(c.date)}</p></div>
    <Link to={`${base}/commit/${c.sha}`} className="badge font-mono">{c.sha.slice(0, 7)}</Link>
  </div>)}</>;
}

export function CodePage({ view }: { view: "tree" | "blob" }) {
  const { slug, base, repository, canWrite } = useRepo();
  const path = useParams()["*"] ?? "";
  const [params, setParams] = useSearchParams();
  const navigate = useNavigate();
  const ref = params.get("ref") ?? repository.defaultBranch;
  const q = `?ref=${enc(ref)}`;
  const url = (kind: string, p: string) => `${base}/${kind}/${p.split("/").map(enc).join("/")}${q}`;
  const parts = path ? path.split("/") : [];
  return <div className="space-y-4">
    <div className="flex flex-wrap items-center gap-3">
      <BranchSelect value={ref} onChange={(v) => setParams({ ref: v })} />
      <p className="min-w-0 break-all font-medium"><Link className="underline" to={base + q}>{repository.name}</Link>
        {parts.map((part, i) => <span key={i}> / {i === parts.length - 1 ? part : <Link className="underline" to={url("tree", parts.slice(0, i + 1).join("/"))}>{part}</Link>}</span>)}</p>
      <Link className="btn ml-auto" to={`${base}/commits?ref=${enc(ref)}&path=${enc(path)}`}><History className="size-4" />History</Link>
    </div>
    {!path && <CloneBox />}
    {view === "tree" ? <TreeView key={`${ref}:${path}`} refName={ref} path={path} url={url} canWrite={canWrite} />
      : <BlobView refName={ref} path={path} canWrite={canWrite} onSaved={() => navigate(url("blob", path), { replace: true })} slug={slug} />}
  </div>;
}

function CloneBox() {
  const { repository } = useRepo();
  const [copied, setCopied] = useState(false);
  return <div className="card flex items-center gap-2 p-2 pl-4"><span className="shrink-0 text-muted">Clone</span>
    <code className="min-w-0 flex-1 truncate font-mono">git clone {repository.cloneUrl}</code>
    <button className="btn" onClick={() => navigator.clipboard.writeText(`git clone ${repository.cloneUrl}`).then(() => setCopied(true))}><Copy className="size-4" />{copied ? "Copied" : "Copy"}</button></div>;
}

function TreeView({ refName, path, url, canWrite }: { refName: string; path: string; url: (k: string, p: string) => string; canWrite: boolean }) {
  const { slug, repository } = useRepo();
  const state = useLoad(() => get<Tree>(`/git/${slug}/tree`, { ref: refName, path }), [slug, refName, path]);
  return <Loaded state={state}>{(tree) => {
    if (tree.empty) return <div className="card p-6"><h2 className="font-semibold">This repository is empty</h2>
      <pre className="mt-3 overflow-x-auto font-mono leading-6">{`git clone ${repository.cloneUrl}\ncd ${repository.name}\ngit add .\ngit commit -m "Initial commit"\ngit push origin ${repository.defaultBranch}`}</pre></div>;
    const readme = tree.entries.find((e) => e.type === "file" && /^readme(\.md|\.txt)?$/i.test(e.name));
    return <>
      <div className="card overflow-hidden">
        {tree.lastCommit && <div className="row justify-between border-b bg-panel"><span className="truncate"><b>{tree.lastCommit.authorName}</b> {tree.lastCommit.message.split("\n")[0]}</span><span className="shrink-0 text-muted">{timeAgo(tree.lastCommit.date)}</span></div>}
        {tree.entries.map((e) => <div key={e.path} className="row justify-between !py-2">
          <Link to={url(e.type === "dir" ? "tree" : "blob", e.path)} className="flex items-center gap-2 hover:underline">{e.type === "dir" ? <Folder className="size-4 text-accent" /> : <File className="size-4 text-muted" />}{e.name}</Link>
          <span className="text-xs text-muted">{e.type === "file" ? bytes(e.size) : ""}</span></div>)}
      </div>
      {readme && <Readme refName={refName} path={readme.path} />}
      {canWrite && <details className="card p-4"><summary className="cursor-pointer font-medium">Create or replace a file</summary>
        <div className="mt-3"><ActionForm submit="Commit file" onSubmit={async (v) => { await put(`/git/${slug}/contents`, { branch: refName, path: path ? `${path}/${v.name}` : v.name, content: v.content, message: v.message }); state.reload(); }}>
          <input name="name" required className="field" placeholder="File name, e.g. README.md" aria-label="File name" />
          <textarea name="content" rows={6} className="field font-mono" placeholder="Content" aria-label="Content" />
          <input name="message" required className="field" placeholder="Commit message" aria-label="Commit message" />
        </ActionForm></div></details>}
    </>;
  }}</Loaded>;
}

/** README is shown as plain text: rendering repository-supplied HTML would be an injection risk. */
function Readme({ refName, path }: { refName: string; path: string }) {
  const { slug } = useRepo();
  const state = useLoad(() => get<Blob>(`/git/${slug}/blob`, { ref: refName, path }), [slug, refName, path]);
  return <Section title={path}><Loaded state={state}>{(b) => <pre className="whitespace-pre-wrap break-words p-5 font-sans leading-6">{b.content ?? "Cannot preview this file."}</pre>}</Loaded></Section>;
}

function BlobView({ slug, refName, path, canWrite, onSaved }: { slug: string; refName: string; path: string; canWrite: boolean; onSaved: () => void }) {
  const state = useLoad(() => get<Blob>(`/git/${slug}/blob`, { ref: refName, path }), [slug, refName, path]);
  const [editing, setEditing] = useState(false);
  return <Loaded state={state}>{(b) => <Section title={<span className="font-mono text-sm">{b.path} · {bytes(b.size)}</span>}
    action={canWrite && b.content !== undefined && b.content !== null && <button className="btn" onClick={() => setEditing(!editing)}>{editing ? "Cancel" : "Edit"}</button>}>
    {b.binary ? <Empty title="Binary file" /> : b.truncated ? <Empty title="File is too large to display">Clone the repository to view it.</Empty>
      : editing ? <div className="p-4"><ActionForm reset={false} submit="Commit changes" onSubmit={async (v) => { await put(`/git/${slug}/contents`, { branch: refName, path, content: v.content, message: v.message }); setEditing(false); state.reload(); onSaved(); }}>
        <textarea name="content" rows={18} className="field font-mono" defaultValue={b.content} aria-label="Content" />
        <input name="message" required className="field" defaultValue={`Update ${path}`} aria-label="Commit message" /></ActionForm></div>
        : <CodeView path={b.path} content={b.content ?? ""} />}
  </Section>}</Loaded>;
}

export function CommitsPage() {
  const { slug, repository } = useRepo();
  const [params, setParams] = useSearchParams();
  const ref = params.get("ref") ?? repository.defaultBranch;
  const path = params.get("path") ?? "";
  const page = Number(params.get("page") ?? 0);
  const state = useLoad(() => get<Commit[]>(`/git/${slug}/commits`, { ref, path, page }), [slug, ref, path, page]);
  const go = (next: Record<string, string>) => setParams({ ref, path, ...next });
  return <div className="space-y-4">
    <div className="flex items-center gap-3"><BranchSelect value={ref} onChange={(v) => go({ ref: v })} />{path && <span>History of <code className="font-mono">{path}</code></span>}</div>
    <Loaded state={state}>{(commits) => <><div className="card overflow-hidden"><CommitRows commits={commits} /></div>
      <div className="flex justify-between"><button className="btn" disabled={page === 0} onClick={() => go({ page: String(page - 1) })}>Newer</button>
        <button className="btn" disabled={commits.length < 30} onClick={() => go({ page: String(page + 1) })}>Older</button></div></>}</Loaded>
  </div>;
}

export function CommitPage() {
  const { slug } = useRepo();
  const { sha = "" } = useParams();
  const state = useLoad(() => get<{ commit: Commit; files: FileDiff[] }>(`/git/${slug}/commits/${sha}`), [slug, sha]);
  return <Loaded state={state}>{({ commit, files }) => <div className="space-y-4">
    <div className="card p-4"><h2 className="whitespace-pre-wrap font-semibold">{commit.message}</h2>
      <p className="mt-2 text-muted">{commit.authorName} &lt;{commit.authorEmail}&gt; · {new Date(commit.date).toLocaleString()}</p>
      <p className="break-all font-mono text-xs text-muted">{commit.sha}{commit.parents.length > 1 && " · merge commit"}</p></div>
    <DiffViewer files={files} />
  </div>}</Loaded>;
}

export { CommitRows };

export function BranchesPage() {
  const { slug, base, repository, canWrite } = useRepo();
  const branches = useLoad(() => get<Branch[]>(`/git/${slug}/branches`), [slug]);
  const tags = useLoad(() => get<Tag[]>(`/git/${slug}/tags`), [slug]);
  return <div className="space-y-6">
    <Section title="Branches"><Loaded state={branches}>{(list) => <>{list.map((b) => <div key={b.name} className="row flex-wrap justify-between">
      <div><Link to={`${base}?ref=${enc(b.name)}`} className="font-medium hover:underline">{b.name}</Link>{b.isDefault && <span className="badge badge-solid ml-2">default</span>}{b.isProtected && <span className="badge badge-brown ml-2">protected</span>}
        <p className="text-xs text-muted">{b.ahead} ahead · {b.behind} behind {repository.defaultBranch}</p></div>
      {!b.isDefault && <div className="flex gap-2"><Link className="btn" to={`${base}/pulls/new?head=${enc(b.name)}`}>Compare</Link>
        {canWrite && !b.isProtected && <ActionButton confirm={`Delete branch ${b.name}?`} onClick={async () => { await del(`/git/${slug}/branches`, { branch: b.name }); branches.reload(); }}>Delete</ActionButton>}</div>}
    </div>)}</>}</Loaded></Section>
    <Section title="Tags"><Loaded state={tags}>{(list) => list.length ? <>{list.map((t) => <div key={t.name} className="row justify-between">
      <span className="font-medium">{t.name} <span className="text-muted">{t.message}</span></span>
      <span className="flex items-center gap-2"><Link className="badge font-mono" to={`${base}/commit/${t.sha}`}>{t.sha.slice(0, 7)}</Link>
        {canWrite && <ActionButton confirm={`Delete tag ${t.name}?`} onClick={async () => { await del(`/git/${slug}/tags`, { tag: t.name }); tags.reload(); }}>Delete</ActionButton>}</span></div>)}</> : <Empty title="No tags" />}</Loaded></Section>
    {canWrite && <div className="grid gap-6 md:grid-cols-2">
      <Section title="New branch"><div className="p-4"><ActionForm submit="Create branch" onSubmit={async (v) => { await post(`/git/${slug}/branches`, v); branches.reload(); }}>
        <input name="name" required className="field" placeholder="feature/name" aria-label="Branch name" />
        <input name="from" required className="field" defaultValue={repository.defaultBranch} aria-label="Source" /></ActionForm></div></Section>
      <Section title="New tag"><div className="p-4"><ActionForm submit="Create tag" onSubmit={async (v) => { await post(`/git/${slug}/tags`, v); tags.reload(); }}>
        <input name="name" required className="field" placeholder="v1.0.0" aria-label="Tag name" />
        <input name="ref" required className="field" defaultValue={repository.defaultBranch} aria-label="Target" />
        <input name="message" className="field" placeholder="Message" aria-label="Message" /></ActionForm></div></Section>
    </div>}
  </div>;
}
