import { GitFork, Lock, Star } from "lucide-react";
import { Link } from "react-router-dom";
import type { Repository } from "../types";
import { timeAgo } from "../utils/format";
import { Empty } from "./ui";

export function RepoList({ repos, empty = "No repositories yet" }: { repos: Repository[]; empty?: string }) {
  if (!repos.length) return <Empty title={empty} />;
  return <div>{repos.map((r) => <Link key={r.id} to={`/${r.owner}/${r.name}`} className="row justify-between transition hover:bg-panel">
    <div className="min-w-0">
      <p className="flex items-center gap-2 font-semibold"><span className="truncate">{r.owner}/{r.name}</span>
        <span className="badge text-muted">{r.isPrivate && <Lock className="size-3" />}{r.isPrivate ? "Private" : "Public"}</span></p>
      {r.description && <p className="truncate text-muted">{r.description}</p>}
      <p className="mt-1 text-xs text-muted">Updated {timeAgo(r.updatedAt)}</p>
    </div>
    <div className="flex shrink-0 gap-3 text-muted"><span className="flex items-center gap-1"><Star className="size-3.5" />{r.stars}</span><span className="flex items-center gap-1"><GitFork className="size-3.5" />{r.forks}</span></div>
  </Link>)}</div>;
}
