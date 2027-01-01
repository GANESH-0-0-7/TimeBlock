export interface Account { id: string; username: string; email: string; emailVerified: boolean; roles: string[] }
export interface Session { accessToken: string; expiresIn: number; user: Account }
export interface Repository {
  id: string; ownerId: string; owner: string; name: string; description?: string; isPrivate: boolean; defaultBranch: string;
  cloneUrl: string; stars: number; forks: number; watchers: number; forkedFrom?: string; createdAt: string; updatedAt: string;
}
export interface RepoDetail { repository: Repository; permission: "READ" | "WRITE" | "ADMIN"; starred: boolean; watching: boolean }
export interface Page<T> { items: T[]; total: number; page: number }
export interface Commit { sha: string; message: string; authorName: string; authorEmail: string; date: string; parents: string[] }
export interface Entry { name: string; path: string; type: "dir" | "file" | "submodule"; size: number }
export interface Tree { empty: boolean; ref: string; entries: Entry[]; lastCommit?: Commit }
export interface Blob { path: string; size: number; binary: boolean; truncated: boolean; content?: string }
export interface FileDiff { path: string; oldPath: string; changeType: string; additions: number; deletions: number; patch?: string }
export interface Branch { name: string; sha: string; isDefault: boolean; isProtected: boolean; ahead: number; behind: number }
export interface Tag { name: string; sha: string; message?: string }
export interface Comparison { headSha: string; ahead: number; behind: number; mergeable: boolean; conflicts: string[]; commits: Commit[]; files: FileDiff[] }
export interface Pull {
  id: string; repositoryName: string; number: number; title: string; description?: string; authorId: string; authorName: string;
  baseBranch: string; headBranch: string; status: string; createdAt: string; mergedBy?: string;
}
export interface Review { id: string; reviewerName: string; state: string; body?: string; commitSha: string; createdAt: string }
export interface Comment { id: string; authorName: string; body: string; path?: string; line?: number; createdAt: string }
export interface PullDetail { pull: Pull; comparison?: Comparison; reviews: Review[]; comments: Comment[]; approvals: number; requiredApprovals: number; blockers: string[]; canMerge: boolean }
export interface Issue {
  issue: { id: string; repositoryName: string; number: number; title: string; body?: string; authorName: string; status: string; priority: string; createdAt: string };
  labels: string[]; assignees: string[];
}
export interface IssueDetail { issue: Issue; comments: Comment[]; canEdit: boolean; canTriage: boolean; canDelete: boolean }
export interface Discussion { id: string; title: string; body: string; authorName: string; createdAt: string }
export interface Profile {
  userId: string; username: string; displayName?: string; bio?: string; location?: string; website?: string; skills: string[];
  hasAvatar: boolean; followers: number; following: number; joinedAt: string;
}
export interface Contributions {
  year: number; total: number; days: Record<string, number>; totals: Record<string, number>;
  recent: { userName: string; repositoryName: string; type: string; summary: string; occurredAt: string }[];
}
export interface Notification { id: string; type: string; title: string; link: string; isRead: boolean; createdAt: string }
