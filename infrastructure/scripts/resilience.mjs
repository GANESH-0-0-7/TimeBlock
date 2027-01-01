// Proves persistence across a restart and recovery from a broker outage.
//   node resilience.mjs before   -> push while RabbitMQ is STOPPED, remember state
//   node resilience.mjs after    -> after restarting RabbitMQ and all services
import { execFileSync } from "node:child_process";
import { mkdtempSync, writeFileSync, readFileSync } from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";

const BASE = process.env.TIMEBLOCK_URL ?? "http://localhost:8080";
const stateFile = join(tmpdir(), "tb-resilience.json");
const git = (cwd, ...args) => execFileSync("git", ["-c", "credential.helper=", ...args], { cwd, stdio: "pipe" }).toString();
const call = async (jwt, method, path, body) => {
  const res = await fetch(`${BASE}/api/v1${path}`, { method, headers: { "Content-Type": "application/json", ...(jwt && { Authorization: `Bearer ${jwt}` }) }, body: body && JSON.stringify(body) });
  const text = await res.text();
  if (!res.ok) throw new Error(`${method} ${path} -> ${res.status} ${text}`);
  return text ? JSON.parse(text) : null;
};

if (process.argv[2] === "before") {
  const username = `persist-${Date.now().toString(36)}`;
  const password = "correct-horse-battery";
  const { accessToken: jwt } = await call(null, "POST", "/auth/register", { username, email: `${username}@example.test`, password });
  const { token } = await call(jwt, "POST", "/auth/tokens", { name: "r", scopes: ["repo:write"] });
  await call(jwt, "POST", "/repos", { name: "durable", isPrivate: true, initReadme: true });
  const dir = join(mkdtempSync(join(tmpdir(), "tb-res-")), "clone");
  const url = `${BASE.replace("://", `://${username}:${token}@`)}/${username}/durable.git`;
  git(tmpdir(), "clone", url, dir);
  writeFileSync(join(dir, "kept.txt"), "survives restart\n");
  git(dir, "add", "kept.txt");
  git(dir, "-c", "user.name=p", "-c", "user.email=p@example.test", "commit", "-m", "pushed while broker was down");
  git(dir, "push", "origin", "main");
  writeFileSync(stateFile, JSON.stringify({ username, password, url }));
  console.log("PASS  push succeeded with RabbitMQ stopped");
} else {
  const { username, password, url } = JSON.parse(readFileSync(stateFile, "utf8"));
  const { accessToken: jwt } = await call(null, "POST", "/auth/login", { login: username, password });
  const dir = join(mkdtempSync(join(tmpdir(), "tb-res-")), "clone");
  git(tmpdir(), "clone", url, dir);
  if (readFileSync(join(dir, "kept.txt"), "utf8") !== "survives restart\n") throw new Error("content lost");
  console.log("PASS  account, token, private repository and commits persisted across restart");
  for (let i = 0; ; i++) {
    const c = await call(jwt, "GET", `/analytics/users/${username}/contributions`);
    if (c.recent.some((r) => r.summary === "pushed while broker was down")) break;
    if (i > 40) throw new Error("spooled event was never delivered");
    await new Promise((r) => setTimeout(r, 1000));
  }
  console.log("PASS  events raised during the outage were delivered afterwards");
}
