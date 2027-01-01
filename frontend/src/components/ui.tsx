import { Loader2 } from "lucide-react";
import { useState, type FormEvent, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { errorMessage } from "../api/client";

export const Spinner = () => <div className="flex justify-center p-10" role="status" aria-label="Loading"><Loader2 className="size-5 animate-spin text-muted" /></div>;

export const Alert = ({ children }: { children: ReactNode }) =>
  <div role="alert" className="rounded-md border border-brown bg-panel px-4 py-3 text-sm text-accent">{children}</div>;

export const Empty = ({ title, children }: { title: string; children?: ReactNode }) =>
  <div className="px-6 py-12 text-center"><p className="font-semibold">{title}</p>{children && <div className="mt-2 text-muted">{children}</div>}</div>;

/** Standard loading / error / content switch. */
export function Loaded<T>({ state, children }: { state: { data?: T; error?: string; loading: boolean }; children: (data: T) => ReactNode }) {
  if (state.error) return <Alert>{state.error}</Alert>;
  if (state.data === undefined) return <Spinner />;
  return <>{children(state.data)}</>;
}

export const PageTitle = ({ title, sub, action }: { title: ReactNode; sub?: ReactNode; action?: ReactNode }) =>
  <div className="mb-6 flex flex-wrap items-end justify-between gap-3">
    <div><h1 className="text-2xl font-semibold tracking-tight">{title}</h1>{sub && <p className="mt-1 text-muted">{sub}</p>}</div>
    {action}
  </div>;

export const Section = ({ title, action, children }: { title: ReactNode; action?: ReactNode; children: ReactNode }) =>
  <section className="card overflow-hidden">
    <header className="flex items-center justify-between gap-2 border-b px-4 py-3"><h2 className="font-semibold">{title}</h2>{action}</header>
    {children}
  </section>;

export const Status = ({ value }: { value: string }) =>
  <span className={`badge ${value === "OPEN" ? "badge-solid" : value === "MERGED" ? "badge-brown" : "text-muted"}`}>{value.toLowerCase()}</span>;

export const UserLink = ({ name }: { name: string }) => <Link className="font-medium hover:underline" to={`/${name}`}>{name}</Link>;

/** A form whose submit shows progress and errors. Fields are read by name and reset on success. */
export function ActionForm({ onSubmit, submit, children, className = "space-y-3", reset = true }: {
  onSubmit: (values: Record<string, string>, form: FormData) => Promise<unknown>; submit: string; children: ReactNode; className?: string; reset?: boolean;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  async function handle(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const data = new FormData(form);
    setBusy(true);
    setError("");
    try {
      await onSubmit(Object.fromEntries(data) as Record<string, string>, data);
      if (reset) form.reset();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }
  return <form onSubmit={handle} className={className}>
    {children}
    {error && <Alert>{error}</Alert>}
    <button className="btn btn-solid" disabled={busy}>{busy && <Loader2 className="size-4 animate-spin" />}{submit}</button>
  </form>;
}

/** Button running an async action, surfacing failures. */
export function ActionButton({ onClick, children, className = "", confirm }: { onClick: () => Promise<unknown>; children: ReactNode; className?: string; confirm?: string }) {
  const [busy, setBusy] = useState(false);
  return <button type="button" className={`btn ${className}`} disabled={busy} onClick={async () => {
    if (confirm && !window.confirm(confirm)) return;
    setBusy(true);
    try { await onClick(); } catch (e) { window.alert(errorMessage(e)); } finally { setBusy(false); }
  }}>{children}</button>;
}
