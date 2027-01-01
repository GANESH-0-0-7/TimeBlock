import hljs from "highlight.js/lib/common";
import { useMemo } from "react";
import type { FileDiff } from "../types";

const LANGUAGES: Record<string, string> = { ts: "typescript", tsx: "typescript", js: "javascript", jsx: "javascript", java: "java", py: "python",
  rb: "ruby", go: "go", rs: "rust", c: "c", h: "c", cpp: "cpp", cs: "csharp", sh: "bash", ps1: "bash", json: "json", yml: "yaml", yaml: "yaml",
  xml: "xml", html: "xml", css: "css", sql: "sql", md: "markdown", kt: "kotlin", php: "php", properties: "ini", toml: "ini" };

export function CodeView({ path, content }: { path: string; content: string }) {
  // highlight.js escapes the source, so its output is safe to inject.
  const html = useMemo(() => {
    const language = LANGUAGES[path.split(".").pop()?.toLowerCase() ?? ""];
    return language && content.length < 300_000 ? hljs.highlight(content, { language }).value : null;
  }, [path, content]);
  const lines = content.replace(/\n$/, "").split("\n").length;
  return <div className="flex overflow-x-auto font-mono text-[12.5px] leading-5">
    <pre aria-hidden className="select-none border-r px-3 py-3 text-right text-muted opacity-70">{Array.from({ length: lines }, (_, i) => i + 1).join("\n")}</pre>
    <pre className="flex-1 px-4 py-3">{html === null ? <code>{content}</code> : <code dangerouslySetInnerHTML={{ __html: html }} />}</pre>
  </div>;
}

export function DiffViewer({ files }: { files: FileDiff[] }) {
  if (!files.length) return <p className="text-muted">No file changes.</p>;
  return <div className="space-y-4">
    <p className="text-muted">{files.length} changed file(s) · +{files.reduce((n, f) => n + f.additions, 0)} −{files.reduce((n, f) => n + f.deletions, 0)}</p>
    {files.map((f) => <div key={f.path} className="card overflow-hidden">
      <div className="flex justify-between gap-2 border-b px-4 py-2 font-mono text-xs">
        <span className="break-all">{f.changeType === "RENAME" ? `${f.oldPath} → ${f.path}` : f.path}</span>
        <span className="shrink-0">+{f.additions} <span className="text-accent">−{f.deletions}</span></span>
      </div>
      {f.patch ? <pre className="overflow-x-auto py-2 font-mono text-[12.5px] leading-5">
        {f.patch.split("\n").filter((l) => !/^(diff --git|index |--- |\+\+\+ )/.test(l)).map((line, i) =>
          <div key={i} className={`px-4 ${line.startsWith("+") ? "border-l-2 border-l-fg bg-panel font-medium"
            : line.startsWith("-") ? "border-l-2 border-l-brown bg-brown/15 line-through decoration-brown/40" : line.startsWith("@@") ? "text-muted" : ""}`}>{line || " "}</div>)}
      </pre> : <p className="p-4 text-muted">Diff is too large to display.</p>}
    </div>)}
  </div>;
}
