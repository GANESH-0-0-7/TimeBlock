import { create } from "zustand";
import type { Account, Session } from "../types";

/** The access token lives only in memory; the refresh token is an HttpOnly cookie the page cannot read. */
interface AuthState {
  token: string | null;
  user: Account | null;
  ready: boolean;
  offline: boolean;
  setSession: (session: Session | null) => void;
}

export const useAuth = create<AuthState>((set) => ({
  token: null,
  user: null,
  ready: false,
  offline: false,
  setSession: (session) => set({ token: session?.accessToken ?? null, user: session?.user ?? null, ready: true }),
}));
