import axios, { AxiosError, type AxiosRequestConfig } from "axios";
import { useAuth } from "../store/auth";
import type { Session } from "../types";

export const http = axios.create({ baseURL: "/api/v1" });

http.interceptors.request.use((config) => {
  const token = useAuth.getState().token;
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

let refreshing: Promise<boolean> | null = null;

/** Single-flight: rotating the same refresh token twice would revoke the session. */
export function refreshSession(): Promise<boolean> {
  refreshing ??= axios
    .post<Session>("/api/v1/auth/refresh", null, { timeout: 10_000 })
    .then((r) => {
      if (!r.data?.accessToken) throw new Error("no gateway");
      useAuth.setState({ offline: false });
      useAuth.getState().setSession(r.data);
      return true;
    })
    .catch((e: AxiosError) => {
      // 401 means signed out; anything else means the API itself is unreachable.
      useAuth.setState({ offline: e.response?.status !== 401 });
      useAuth.getState().setSession(null);
      return false;
    })
    .finally(() => { refreshing = null; });
  return refreshing;
}

http.interceptors.response.use(undefined, async (error: AxiosError) => {
  const config = error.config as (AxiosRequestConfig & { retried?: boolean }) | undefined;
  if (error.response?.status === 401 && config && !config.retried && !config.url?.startsWith("/auth/") && useAuth.getState().token) {
    config.retried = true;
    if (await refreshSession()) return http(config);
  }
  throw error;
});

export function errorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const message = (error.response?.data as { message?: string } | undefined)?.message;
    if (message) return message;
    if (error.response?.status === 429) return "Too many requests. Please wait a moment.";
    return "The TimeBlock API could not be reached.";
  }
  return error instanceof Error ? error.message : "Something went wrong";
}

export const get = <T>(url: string, params?: object) => http.get<T>(url, { params }).then((r) => r.data);
export const post = <T = void>(url: string, body?: unknown) => http.post<T>(url, body).then((r) => r.data);
export const put = <T = void>(url: string, body?: unknown) => http.put<T>(url, body).then((r) => r.data);
export const patch = <T = void>(url: string, body?: unknown) => http.patch<T>(url, body).then((r) => r.data);
export const del = (url: string, params?: object) => http.delete(url, { params }).then(() => undefined);
