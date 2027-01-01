import { zodResolver } from "@hookform/resolvers/zod";
import { useEffect, useRef, useState, type ReactNode } from "react";
import { useForm } from "react-hook-form";
import { Link, useNavigate, useSearchParams } from "react-router-dom";
import { errorMessage, post } from "../../api/client";
import { ActionForm, Alert } from "../../components/ui";
import { useAuth } from "../../store/auth";
import type { Session } from "../../types";
import { loginSchema, registerSchema } from "./schemas";

const Shell = ({ title, children }: { title: string; children: ReactNode }) =>
  <div className="mx-auto max-w-sm py-8"><h1 className="mb-6 text-center text-2xl font-semibold">{title}</h1><div className="card space-y-4 p-6">{children}</div></div>;

type Values = { username?: string; email?: string; login?: string; password: string };

function Credentials({ mode }: { mode: "login" | "register" }) {
  const register_ = mode === "register";
  const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<Values>({ resolver: zodResolver(register_ ? registerSchema : loginSchema) as never });
  const [error, setError] = useState("");
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const setSession = useAuth((s) => s.setSession);
  const submit = handleSubmit(async (values) => {
    setError("");
    try {
      setSession(await post<Session>(`/auth/${mode}`, values));
      navigate("/dashboard");
    } catch (e) { setError(errorMessage(e)); }
  });
  const field = (name: keyof Values, label: string, type = "text", autoComplete = "off") =>
    <label className="block"><span className="mb-1 block font-medium">{label}</span>
      <input className="field" type={type} autoComplete={autoComplete} {...register(name)} />
      {errors[name] && <span className="mt-1 block text-xs text-accent">{errors[name]?.message}</span>}</label>;
  return <Shell title={register_ ? "Create your account" : "Sign in to TimeBlock"}>
    {params.get("error") && <Alert>Sign-in with that provider was not possible for this email address.</Alert>}
    <form onSubmit={submit} className="space-y-4" noValidate>
      {register_ ? <>{field("username", "Username", "text", "username")}{field("email", "Email", "email", "email")}</> : field("login", "Username or email", "text", "username")}
      {field("password", "Password", "password", register_ ? "new-password" : "current-password")}
      {error && <Alert>{error}</Alert>}
      <button className="btn btn-solid w-full" disabled={isSubmitting}>{register_ ? "Register" : "Sign in"}</button>
    </form>
    <p className="text-center text-muted">{register_ ? <>Have an account? <Link className="font-semibold underline" to="/login">Sign in</Link></>
      : <><Link className="underline" to="/forgot-password">Forgot password?</Link> · <Link className="font-semibold underline" to="/register">Register</Link></>}</p>
  </Shell>;
}

export const Login = () => <Credentials key="login" mode="login" />;
export const Register = () => <Credentials key="register" mode="register" />;

export function ForgotPassword() {
  const [sent, setSent] = useState(false);
  return <Shell title="Reset your password">
    {sent ? <p>If that address has an account, a reset link is on its way. Without SMTP configured, the link is printed in the auth-service log.</p>
      : <ActionForm submit="Send reset link" onSubmit={async (v) => { await post("/auth/password/forgot", v); setSent(true); }}>
        <input className="field" name="email" type="email" required placeholder="Email" aria-label="Email" /></ActionForm>}
  </Shell>;
}

export function ResetPassword() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  return <Shell title="Choose a new password">
    <ActionForm submit="Update password" onSubmit={async (v) => { await post("/auth/password/reset", { token: params.get("token"), password: v.password }); navigate("/login"); }}>
      <input className="field" name="password" type="password" minLength={10} required placeholder="New password (10+ characters)" aria-label="New password" /></ActionForm>
  </Shell>;
}

/** Handles one-time links: email verification and the OAuth hand-off. */
export function TokenLanding({ kind }: { kind: "verify" | "oauth" }) {
  const [params] = useSearchParams();
  const [message, setMessage] = useState("Working…");
  const navigate = useNavigate();
  const done = useRef(false);
  useEffect(() => {
    if (done.current) return;
    done.current = true;
    const run = kind === "verify"
      ? post("/auth/verify-email", { token: params.get("token") }).then(() => setMessage("Your email is verified."))
      : post<Session>("/auth/oauth/exchange", { token: params.get("code") }).then((s) => { useAuth.getState().setSession(s); navigate("/dashboard"); });
    run.catch((e) => setMessage(errorMessage(e)));
  }, [kind, params, navigate]);
  return <Shell title={kind === "verify" ? "Email verification" : "Signing you in"}><p>{message}</p></Shell>;
}
