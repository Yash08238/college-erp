import {
  createContext,
  useCallback,
  useEffect,
  useMemo,
  useState,
} from "react";
import type { ReactNode } from "react";
import {
  UNAUTHORIZED_EVENT,
  clearToken,
  readToken,
  toApiRequestError,
  writeToken,
} from "../api/client";
import { fetchCurrentUser, login as loginRequest } from "../api/resources";
import type { User } from "../api/types";

export type AuthStatus = "loading" | "authenticated" | "anonymous";

export interface AuthContextValue {
  user: User | null;
  status: AuthStatus;
  /** Message explaining why a stored session could not be restored, if any. */
  bootError: string | null;
  login: (username: string, password: string) => Promise<void>;
  logout: () => void;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [status, setStatus] = useState<AuthStatus>("loading");
  const [bootError, setBootError] = useState<string | null>(null);

  // GET /auth/me is the source of truth on boot; the JWT payload is never trusted.
  useEffect(() => {
    if (readToken() === null) {
      setStatus("anonymous");
      return;
    }
    let cancelled = false;
    setStatus("loading");

    fetchCurrentUser()
      .then((current) => {
        if (cancelled) {
          return;
        }
        setUser(current);
        setStatus("authenticated");
      })
      .catch((cause: unknown) => {
        if (cancelled) {
          return;
        }
        clearToken();
        setUser(null);
        setStatus("anonymous");
        setBootError(toApiRequestError(cause).message);
      });

    return () => {
      cancelled = true;
    };
  }, []);

  // Any 401 from any call drops the session so the router falls back to /login.
  useEffect(() => {
    const handleUnauthorized = () => {
      setUser(null);
      setStatus("anonymous");
      setBootError(null);
    };
    window.addEventListener(UNAUTHORIZED_EVENT, handleUnauthorized);
    return () =>
      window.removeEventListener(UNAUTHORIZED_EVENT, handleUnauthorized);
  }, []);

  const login = useCallback(async (username: string, password: string) => {
    const result = await loginRequest({ username, password });
    writeToken(result.accessToken);
    setUser(result.user);
    setStatus("authenticated");
    setBootError(null);
  }, []);

  const logout = useCallback(() => {
    clearToken();
    setUser(null);
    setStatus("anonymous");
    setBootError(null);
  }, []);

  const value = useMemo<AuthContextValue>(
    () => ({ user, status, bootError, login, logout }),
    [user, status, bootError, login, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}
