// End-to-end test against a running stack using the real `git` CLI. Cross-platform: node e2e.mjs
import { execFile } from "node:child_process";
import { mkdtempSync, writeFileSync, readFileSync, rmSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { randomBytes } from "node:crypto";

const BASE = process.env.TIMEBLOCK_URL ?? "http://localhost:8080";
const root = mkdtempSync(join(tmpdir(), "tb-e2e-"));
const tag = randomBytes(3).toString("hex");
let passed = 0;
const failures = [];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
async function check(name, fn) {
  try { await fn(); passed++; console.log(`  PASS  ${name}`); }
  catch (e) { failures.push(name); console.log(`  FAIL  ${name}\n        ${String(e.message).split("\n").slice(0, 6).join("\n        ")}`); }
}
const assert = (cond, msg) => { if (!cond) throw new Error(msg ?? "assertion failed"); };

function git(cwd, ...args) {
  const env = { ...process.env, GIT_TERMINAL_PROMPT: "0", GCM_INTERACTIVE: "never", GIT_CONFIG_NOSYSTEM: "1", HOME: root, USERPROFILE: root };
  return new Promise((resolve) => execFile("git", ["-c", "credential.helper=", ...args], { cwd, env, maxBuffer: 1 << 26 },
    (err, stdout, stderr) => resolve({ ok: !err, out: stdout.trim(), all: stdout + stderr })));
}
async function ok(cwd, ...args) { const r = await git(cwd, ...args); assert(r.ok, `git ${args.join(" ")}\n${r.all}`); return r; }
async function refused(cwd, pattern, ...args) {
  const r = await git(cwd, ...args);
  assert(!r.ok, `git ${args.join(" ")} should have failed`);
  assert(pattern.test(r.all), `unexpected error:\n${r.all}`);
}

async function api(user, method, path, body, expect) {
  const headers = { ...(user ? { Authorization: `Bearer ${user.jwt}` } : {}), ...(body ? { "Content-Type": "application/json" } : {}) };
  const res = await fetch(BASE + "/api/v1" + path, { method, headers, body: body && JSON.stringify(body) });
  const text = await res.text();
  if (expect ? res.status !== expect : !res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text.slice(0, 300)}`);
  try { return JSON.parse(text); } catch { return text; }
}
async function eventually(fn, seconds = 40) {
  for (let i = 0; ; i++) {
    try { return await fn(); } catch (e) { if (i >= seconds) throw e; await sleep(1000); }
  }
}

async function developer(name) {
  const username = `${name}-${tag}`;
  const session = await eventually(() => api(null, "POST", "/auth/register", { username, email: `${username}@example.test`, password: "correct-horse-battery" }), 60);
  const user = { username, jwt: session.accessToken };
  user.token = (await api(user, "POST", "/auth/tokens", { name: "e2e", scopes: ["repo:read", "repo:write"] })).token;
  return user;
}
const remote = (user, path) => BASE.replace("://", `://${user.username}:${user.token}@`) + `/${path}.git`;
async function clone(user, repo, dir) {
  const target = join(root, dir);
  await ok(root, "clone", remote(user, repo), target);
  await ok(target, "config", "user.name", user.username);
  await ok(target, "config", "user.email", `${user.username}@example.test`);
  return target;
}
async function commit(dir, file, content, message) {
  writeFileSync(join(dir, file), content);
  await ok(dir, "add", file);
  await ok(dir, "commit", "-m", message);
}

const alice = await developer("alice");
const bob = await developer("bob");
const carol = await developer("carol");
const repo = `${alice.username}/project`;
let a, b, pr;

console.log("Authentication and repository protection");
await check("weak credentials and duplicate accounts are rejected", async () => {
  await api(null, "POST", "/auth/login", { login: alice.username, password: "wrong-password" }, 401);
  await api(null, "POST", "/auth/register", { username: alice.username, email: "x@example.test", password: "correct-horse-battery" }, 409);
});
await check("create private repository with README", async () => {
  const r = await api(alice, "POST", "/repos", { name: "project", isPrivate: true, initReadme: true, description: "e2e" });
  assert(r.cloneUrl.endsWith(`/${repo}.git`), r.cloneUrl);
});
await check("private repository is invisible to anonymous and other users (API)", async () => {
  await api(null, "GET", `/repos/${repo}`, null, 404);
  await api(bob, "GET", `/repos/${repo}`, null, 404);
  await api(bob, "GET", `/git/${repo}/tree`, null, 404);
});
await check("private clone: anonymous, bad token, account password and non-member all fail", async () => {
  await refused(root, /Authentication failed|could not read Username|terminal prompts disabled/i, "clone", `${BASE}/${repo}.git`, join(root, "x1"));
  await refused(root, /Authentication failed/i, "clone", remote({ username: alice.username, token: "tbp_wrong" }, repo), join(root, "x2"));
  await refused(root, /Authentication failed/i, "clone", remote({ username: alice.username, token: "correct-horse-battery" }, repo), join(root, "x3"));
  await refused(root, /not found/i, "clone", remote(bob, repo), join(root, "x4"));
});
await check("internal endpoints and traversal are not reachable", async () => {
  for (const path of ["/internal/repositories/by-name/a/b", "/..%2f..%2fetc/passwd.git/info/refs?service=git-upload-pack", `/${repo}.git/HEAD`, `/${repo}.git/objects/info/packs`]) {
    const res = await fetch(BASE + path);
    assert(res.status >= 400, `${path} -> ${res.status}`);
  }
});

console.log("Multi-developer Git workflow");
await check("owner adds collaborator; both developers clone", async () => {
  await api(alice, "PUT", `/collab/${repo}/collaborators`, { username: bob.username, role: "WRITE" });
  a = await clone(alice, repo, "alice");
  b = await clone(bob, repo, "bob");
  assert(readFileSync(join(a, "README.md"), "utf8").startsWith("# project"));
});
await check("independent branches are committed, pushed and fetched", async () => {
  await ok(a, "checkout", "-b", "feature/login");
  await commit(a, "login.txt", "login\n", "Add login functionality");
  await ok(b, "checkout", "-b", "feature/search");
  await commit(b, "search.txt", "search\n", "Add search");
  await Promise.all([ok(a, "push", "origin", "feature/login"), ok(b, "push", "origin", "feature/search")]);
  await ok(a, "fetch", "origin"); await ok(b, "fetch", "origin");
  await ok(a, "show", "origin/feature/search:search.txt");
  await ok(b, "show", "origin/feature/login:login.txt");
  const branches = await api(alice, "GET", `/git/${repo}/branches`);
  assert(branches.length === 3, JSON.stringify(branches));
});
await check("concurrent pushes to one branch: exactly one wins, loser can pull and push", async () => {
  await ok(a, "checkout", "-b", "shared"); await ok(a, "push", "origin", "shared");
  await ok(b, "fetch"); await ok(b, "checkout", "shared");
  await commit(a, "a.txt", "a\n", "from alice");
  await commit(b, "b.txt", "b\n", "from bob");
  const [x, y] = await Promise.all([git(a, "push", "origin", "shared"), git(b, "push", "origin", "shared")]);
  assert(x.ok !== y.ok, `expected one winner: ${x.all} ${y.all}`);
  const loser = x.ok ? b : a;
  await ok(loser, "pull", "--no-rebase", "--no-edit", "origin", "shared");
  await ok(loser, "push", "origin", "shared");
});
await check("branch protection rejects direct and force pushes to main", async () => {
  await api(alice, "PUT", `/repos/${repo}/protections`, { pattern: "main", requirePullRequest: true, requiredApprovals: 1, allowForcePush: false });
  await ok(b, "checkout", "main");
  await commit(b, "direct.txt", "nope\n", "direct to main");
  await refused(b, /protected branch requires a pull request/, "push", "origin", "main");
  await ok(b, "reset", "--hard", "origin/main");
  await refused(b, /protected|default branch/, "push", "origin", "--delete", "main");
});
await check("pull request needs an approval; author cannot self-approve", async () => {
  pr = await api(alice, "POST", `/collab/${repo}/pulls`, { title: "Login", base: "main", head: "feature/login" });
  const d = await api(alice, "GET", `/collab/${repo}/pulls/${pr.number}`);
  assert(d.comparison.commits.length === 1 && d.blockers.length === 1, JSON.stringify(d.blockers));
  await api(alice, "POST", `/collab/${repo}/pulls/${pr.number}/reviews`, { state: "APPROVED", commitSha: d.comparison.headSha }, 403);
  await api(alice, "POST", `/collab/${repo}/pulls/${pr.number}/merge`, { expectedHead: d.comparison.headSha }, 409);
});
await check("request changes, new commit, comment, approve, merge, pull", async () => {
  const path = `/collab/${repo}/pulls/${pr.number}`;
  let d = await api(bob, "GET", path);
  await api(bob, "POST", `${path}/reviews`, { state: "CHANGES_REQUESTED", body: "more", commitSha: d.comparison.headSha });
  await api(bob, "POST", `${path}/comments`, { body: "line note", path: "login.txt", line: 1 });
  await ok(a, "checkout", "feature/login");
  await commit(a, "login.txt", "login v2\n", "Address review");
  await ok(a, "push", "origin", "feature/login");
  await api(bob, "POST", `${path}/reviews`, { state: "APPROVED", commitSha: d.comparison.headSha }, 409); // stale head
  d = await api(bob, "GET", path);
  await api(bob, "POST", `${path}/reviews`, { state: "APPROVED", commitSha: d.comparison.headSha });
  d = await api(alice, "GET", path);
  assert(d.canMerge, JSON.stringify(d.blockers));
  await api(alice, "POST", `${path}/merge`, { expectedHead: d.comparison.headSha, strategy: "merge" });
  await ok(b, "pull", "origin", "main");
  assert(readFileSync(join(b, "login.txt"), "utf8") === "login v2\n");
});
await check("merge conflict is detected, resolved locally, then merged", async () => {
  await ok(a, "checkout", "main"); await ok(a, "pull", "origin", "main");
  await ok(a, "checkout", "-b", "conflict-a"); await commit(a, "login.txt", "alice version\n", "alice edit"); await ok(a, "push", "origin", "conflict-a");
  await ok(b, "checkout", "-b", "conflict-b", "origin/main"); await commit(b, "login.txt", "bob version\n", "bob edit"); await ok(b, "push", "origin", "conflict-b");
  async function approveAndMerge(head, author, reviewer) {
    const p = await api(author, "POST", `/collab/${repo}/pulls`, { title: head, base: "main", head });
    const path = `/collab/${repo}/pulls/${p.number}`;
    const d = await api(reviewer, "GET", path);
    await api(reviewer, "POST", `${path}/reviews`, { state: "APPROVED", commitSha: d.comparison.headSha });
    return { path, d: await api(author, "GET", path) };
  }
  const first = await approveAndMerge("conflict-a", alice, bob);
  await api(alice, "POST", `${first.path}/merge`, { expectedHead: first.d.comparison.headSha });
  const second = await approveAndMerge("conflict-b", bob, alice);
  assert(!second.d.comparison.mergeable && second.d.comparison.conflicts.includes("login.txt"), JSON.stringify(second.d.blockers));
  await api(bob, "POST", `${second.path}/merge`, { expectedHead: second.d.comparison.headSha }, 409);
  await ok(b, "fetch", "origin");
  const merge = await git(b, "merge", "origin/main");
  assert(!merge.ok && /CONFLICT/.test(merge.all), merge.all);
  writeFileSync(join(b, "login.txt"), "resolved\n");
  await ok(b, "commit", "-am", "Resolve conflict"); await ok(b, "push", "origin", "conflict-b");
  let d = await api(alice, "GET", second.path);
  assert(d.approvals === 0, "stale approval must not count");
  await api(alice, "POST", `${second.path}/reviews`, { state: "APPROVED", commitSha: d.comparison.headSha });
  await api(bob, "POST", `${second.path}/merge`, { expectedHead: d.comparison.headSha, strategy: "squash" });
});
await check("tags, branch deletion and history", async () => {
  await ok(a, "checkout", "main"); await ok(a, "pull", "origin", "main");
  await ok(a, "tag", "-a", "v1.0", "-m", "first"); await ok(a, "push", "origin", "v1.0");
  assert((await api(alice, "GET", `/git/${repo}/tags`))[0].name === "v1.0");
  await ok(a, "push", "origin", "--delete", "feature/search");
  const log = await api(alice, "GET", `/git/${repo}/commits?path=login.txt`);
  assert(log.length >= 3, "file history");
  const detail = await api(alice, "GET", `/git/${repo}/commits/${log[0].sha}`);
  assert(detail.files[0].patch.includes("+resolved"), "diff");
});
await check("web README commit respects protection and is pullable", async () => {
  await api(alice, "PUT", `/git/${repo}/contents`, { branch: "main", path: "README.md", content: "x", message: "no" }, 403);
  await api(alice, "PUT", `/git/${repo}/contents`, { branch: "shared", path: "docs/notes.md", content: "from web\n", message: "web edit" });
  await api(alice, "PUT", `/git/${repo}/contents`, { branch: "shared", path: "../evil", content: "x", message: "no" }, 400);
  await ok(a, "fetch"); await ok(a, "show", "origin/shared:docs/notes.md");
});
await check("large files: 5 MB accepted, over the 50 MB object limit rejected", async () => {
  await ok(a, "checkout", "-b", "big");
  await commit(a, "medium.bin", randomBytes(5 * 1024 * 1024), "5MB");
  await ok(a, "push", "origin", "big");
  await commit(a, "huge.bin", randomBytes(51 * 1024 * 1024), "51MB");
  await refused(a, /too large|exceeds|limit|rejected|unpack/i, "push", "origin", "big");
});

console.log("Permissions");
await check("read collaborator can clone but cannot push", async () => {
  await api(alice, "PUT", `/collab/${repo}/collaborators`, { username: carol.username, role: "READ" });
  const c = await clone(carol, repo, "carol");
  await ok(c, "checkout", "-b", "carol");
  await commit(c, "c.txt", "c\n", "carol");
  await refused(c, /403|permission/i, "push", "origin", "carol");
  await api(carol, "PUT", `/git/${repo}/contents`, { branch: "shared", path: "c", content: "c", message: "c" }, 403);
});
await check("read-only token cannot push", async () => {
  const token = (await api(alice, "POST", "/auth/tokens", { name: "ro", scopes: ["repo:read"] })).token;
  await ok(a, "checkout", "shared");
  await refused(a, /403|permission/i, "push", remote({ username: alice.username, token }, repo), "HEAD:refs/heads/ro-attempt");
});
await check("team grants and revocation apply to Git access", async () => {
  const team = await api(alice, "POST", "/teams", { name: `core-${tag}` });
  await api(alice, "DELETE", `/collab/${repo}/collaborators/${(await api(alice, "GET", `/collab/${repo}/collaborators`)).find((c) => c.username === carol.username).userId}`);
  await refused(root, /not found/i, "ls-remote", remote(carol, repo));
  await api(alice, "POST", `/teams/${team}/members`, { username: carol.username });
  await api(alice, "PUT", `/teams/${team}/repositories`, { owner: alice.username, name: "project", role: "READ" });
  await ok(root, "ls-remote", remote(carol, repo));
  await api(alice, "DELETE", `/teams/${team}/members/${carol.username}`);
  await refused(root, /not found/i, "ls-remote", remote(carol, repo));
});

console.log("Issues, discussions, social, events");
await check("issue lifecycle", async () => {
  const path = `/issues/${repo}`;
  const i = await api(alice, "POST", path, { title: "Bug", body: "broken", priority: "HIGH", labels: ["bug"], assignees: [bob.username] });
  assert((await api(bob, "GET", "/issues/assigned")).length === 1);
  await api(bob, "POST", `${path}/${i.issue.number}/comments`, { body: "on it" });
  await api(bob, "PATCH", `${path}/${i.issue.number}`, { status: "CLOSED" });
  await api(bob, "PATCH", `${path}/${i.issue.number}`, { status: "OPEN" });
  await api(bob, "DELETE", `${path}/${i.issue.number}`, null, 403);
  await api(carol, "GET", path, null, 404);
});
await check("discussions", async () => {
  const id = await api(alice, "POST", `/collab/${repo}/discussions`, { title: "Roadmap", body: "Ideas?" });
  await api(bob, "POST", `/collab/${repo}/discussions/${id}/comments`, { body: "Yes" });
  assert((await api(bob, "GET", `/collab/${repo}/discussions/${id}`)).comments.length === 1);
});
await check("star, fork, follow and profile", async () => {
  await api(alice, "PATCH", `/repos/${repo}`, { isPrivate: false });
  await api(carol, "PUT", `/repos/${repo}/star`);
  const fork = await api(carol, "POST", `/repos/${repo}/fork`, {});
  assert(fork.owner === carol.username);
  const c = await clone(carol, `${carol.username}/project`, "fork");
  assert(readFileSync(join(c, "login.txt"), "utf8") === "resolved\n");
  await ok(root, "clone", `${BASE}/${repo}.git`, join(root, "anon"));
  await refused(join(root, "anon"), /Authentication failed|could not read Username|terminal prompts/i, "push", "origin", "HEAD:refs/heads/anon");
  await api(carol, "PUT", `/users/${alice.username}/follow`);
  await api(alice, "PUT", "/users/me", { displayName: "Alice", bio: "dev", skills: ["java"], website: "https://example.test" });
  const p = await api(carol, "GET", `/users/${alice.username}`);
  assert(p.followedByMe && p.profile.followers === 1 && p.profile.displayName === "Alice", JSON.stringify(p));
  await api(alice, "PATCH", `/repos/${repo}`, { isPrivate: true });
  // Once the source is private, someone else's fork of it may not be (re)published.
  await api(carol, "PATCH", `/repos/${carol.username}/project`, { isPrivate: true });
  await api(carol, "PATCH", `/repos/${carol.username}/project`, { isPrivate: false }, 403);
});
await check("RabbitMQ events produce notifications", async () => eventually(async () => {
  const mine = await api(alice, "GET", "/notifications");
  const theirs = await api(bob, "GET", "/notifications");
  assert(mine.items.some((n) => n.type === "PullRequestReviewed"), "review notification");
  assert(theirs.items.some((n) => n.type.startsWith("Issue")), "issue notification");
}));
await check("contribution analytics and reindex from Git", async () => eventually(async () => {
  const c = await api(alice, "GET", `/analytics/users/${alice.username}/contributions`);
  assert(c.totals.COMMIT > 0 && c.totals.PULL_REQUEST > 0, JSON.stringify(c.totals));
  const hidden = await api(null, "GET", `/analytics/users/${bob.username}/contributions`);
  assert(!hidden.recent.some((r) => r.repositoryName === repo), "private activity leaked");
  const before = (await api(alice, "GET", `/analytics/repositories/${repo}`)).statistics.commits;
  const { commits } = await api(alice, "POST", `/analytics/repositories/${repo}/reindex`);
  assert(commits > 5 && before > 5, `${before} ${commits}`);
}));
await check("deleting the repository removes Git access", async () => {
  await api(bob, "DELETE", `/repos/${repo}`, null, 403);
  await api(alice, "DELETE", `/repos/${repo}`);
  await refused(root, /not found/i, "ls-remote", remote(alice, repo));
});

rmSync(root, { recursive: true, force: true });
console.log(`\n${passed} passed, ${failures.length} failed`);
process.exit(failures.length ? 1 : 0);
