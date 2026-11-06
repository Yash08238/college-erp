/**
 * Thin fetch wrapper around the single backend response envelope.
 *
 * Every call returns the envelope's `data` payload and throws `ApiRequestError`
 * otherwise, so pages never branch on HTTP status codes themselves.
 */

import type { ApiErrorPayload } from "./types";

const DEFAULT_BASE_URL = "http://localhost:8080";
const API_PREFIX = "/api/v1";

export const TOKEN_STORAGE_KEY = "erp.token";
export const UNAUTHORIZED_EVENT = "erp:unauthorized";

const BASE_URL = (
  import.meta.env.VITE_API_BASE_URL ?? DEFAULT_BASE_URL
).replace(/\/+$/, "");

export type HttpMethod = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

export interface RequestOptions {
  method?: HttpMethod;
  body?: unknown;
  /** Attach the bearer token (default true). Login must opt out. */
  authenticated?: boolean;
  /** Clear the token and broadcast `erp:unauthorized` on a 401 (default true). */
  broadcastUnauthorized?: boolean;
}

/** Error thrown for every failed call, including network and envelope failures. */
export class ApiRequestError extends Error {
  readonly code: string;
  readonly status: number;
  readonly details: Record<string, string>;

  constructor(
    message: string,
    options: { code: string; status: number; details?: Record<string, string> },
  ) {
    super(message);
    this.name = "ApiRequestError";
    this.code = options.code;
    this.status = options.status;
    this.details = options.details ?? {};
  }
}

export function toApiRequestError(cause: unknown): ApiRequestError {
  if (cause instanceof ApiRequestError) {
    return cause;
  }
  if (cause instanceof Error) {
    return new ApiRequestError(cause.message, {
      code: "UNEXPECTED_ERROR",
      status: 0,
    });
  }
  return new ApiRequestError("Unexpected error while talking to the API.", {
    code: "UNEXPECTED_ERROR",
    status: 0,
  });
}

/* --------------------------------------------------------------- token store */

export function readToken(): string | null {
  try {
    return window.localStorage.getItem(TOKEN_STORAGE_KEY);
  } catch {
    // Storage can be blocked (private mode, hardened browser); behave as signed out.
    return null;
  }
}

export function writeToken(token: string): void {
  try {
    window.localStorage.setItem(TOKEN_STORAGE_KEY, token);
  } catch {
    // Non-fatal: the session simply will not survive a reload.
  }
}

export function clearToken(): void {
  try {
    window.localStorage.removeItem(TOKEN_STORAGE_KEY);
  } catch {
    // Non-fatal: the in-memory auth state is cleared by the caller regardless.
  }
}

/* --------------------------------------------------------- envelope narrowing */

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function readDetails(value: unknown): Record<string, string> {
  if (!isRecord(value)) {
    return {};
  }
  const details: Record<string, string> = {};
  for (const [key, entry] of Object.entries(value)) {
    if (typeof entry === "string") {
      details[key] = entry;
    }
  }
  return details;
}

function readErrorPayload(value: unknown): ApiErrorPayload | null {
  if (!isRecord(value)) {
    return null;
  }
  return {
    code: typeof value.code === "string" ? value.code : "UNKNOWN_ERROR",
    message:
      typeof value.message === "string" ? value.message : "The request failed.",
    details: readDetails(value.details),
  };
}

interface NarrowedEnvelope {
  success: boolean;
  data: unknown;
  error: ApiErrorPayload | null;
}

function narrowEnvelope(payload: unknown, status: number): NarrowedEnvelope {
  if (!isRecord(payload) || typeof payload.success !== "boolean") {
    throw new ApiRequestError(
      "The API returned an unexpected response shape.",
      {
        code: "INVALID_RESPONSE",
        status,
      },
    );
  }
  return {
    success: payload.success,
    data: payload.data ?? null,
    error: readErrorPayload(payload.error),
  };
}

function parseJson(text: string): unknown {
  if (text.length === 0) {
    return null;
  }
  try {
    return JSON.parse(text) as unknown;
  } catch {
    return null;
  }
}

/* ------------------------------------------------------------------- request */

export async function request<T>(
  path: string,
  options: RequestOptions = {},
): Promise<T> {
  const method = options.method ?? "GET";
  const headers: Record<string, string> = { Accept: "application/json" };
  const token = readToken();
  if (options.authenticated !== false && token !== null) {
    headers.Authorization = `Bearer ${token}`;
  }

  const init: RequestInit = { method, headers };
  if (options.body !== undefined) {
    headers["Content-Type"] = "application/json";
    init.body = JSON.stringify(options.body);
  }

  let response: Response;
  try {
    response = await fetch(`${BASE_URL}${API_PREFIX}${path}`, init);
  } catch {
    throw new ApiRequestError(
      `Cannot reach the API at ${BASE_URL}. Check that the backend is running and CORS allows this origin.`,
      { code: "NETWORK_ERROR", status: 0 },
    );
  }

  if (response.status === 401 && options.broadcastUnauthorized !== false) {
    clearToken();
    window.dispatchEvent(new Event(UNAUTHORIZED_EVENT));
  }

  const text = await response.text();
  const payload = parseJson(text);

  // 204/empty body: success has no payload to unwrap.
  if (payload === null) {
    if (response.ok) {
      return undefined as unknown as T;
    }
    throw new ApiRequestError(
      `The request failed with HTTP ${response.status}.`,
      {
        code: "HTTP_ERROR",
        status: response.status,
      },
    );
  }

  const envelope = narrowEnvelope(payload, response.status);

  if (!envelope.success || !response.ok) {
    const fallback: ApiErrorPayload = {
      code: "HTTP_ERROR",
      message: `The request failed with HTTP ${response.status}.`,
      details: {},
    };
    const error = envelope.error ?? fallback;
    throw new ApiRequestError(error.message, {
      code: error.code,
      status: response.status,
      details: error.details,
    });
  }

  return envelope.data as T;
}

export const api = {
  get: <T>(path: string): Promise<T> => request<T>(path),
  post: <T>(path: string, body: unknown): Promise<T> =>
    request<T>(path, { method: "POST", body }),
  put: <T>(path: string, body: unknown): Promise<T> =>
    request<T>(path, { method: "PUT", body }),
  patch: <T>(path: string, body?: unknown): Promise<T> =>
    request<T>(
      path,
      body === undefined ? { method: "PATCH" } : { method: "PATCH", body },
    ),
  delete: <T>(path: string): Promise<T> =>
    request<T>(path, { method: "DELETE" }),
};
