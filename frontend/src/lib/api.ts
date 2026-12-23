/**
 * Thin client for the Selvedge API. Errors carry the server's plain-language message
 * (RFC 9457 problem details) and any per-field validation messages.
 */

const TOKEN_KEY = 'selvedge.token';

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
    public readonly fields: Record<string, string> = {},
  ) {
    super(message);
  }
}

let onUnauthorized: (() => void) | null = null;

export function setUnauthorizedHandler(handler: () => void) {
  onUnauthorized = handler;
}

export function getToken(): string | null {
  return sessionStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string | null) {
  if (token) sessionStorage.setItem(TOKEN_KEY, token);
  else sessionStorage.removeItem(TOKEN_KEY);
}

async function request<T>(method: string, path: string, body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  const token = getToken();
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';

  let response: Response;
  try {
    response = await fetch(`/api${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, 'Selvedge could not be reached. Check your connection and try again.');
  }

  if (response.status === 401 && path !== '/auth/login') {
    setToken(null);
    onUnauthorized?.();
  }
  if (response.status === 502 || response.status === 503 || response.status === 504) {
    throw new ApiError(response.status, 'Selvedge is starting up or briefly unavailable. Try again in a few seconds.');
  }
  if (!response.ok) {
    let message = `Request failed (${response.status}).`;
    let fields: Record<string, string> = {};
    try {
      const problem = await response.json();
      if (problem?.detail) message = problem.detail;
      if (problem?.fields) fields = problem.fields;
    } catch {
      // not JSON; keep the generic message
    }
    throw new ApiError(response.status, message, fields);
  }
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export const api = {
  get: <T>(path: string) => request<T>('GET', path),
  post: <T>(path: string, body?: unknown) => request<T>('POST', path, body ?? {}),
  put: <T>(path: string, body: unknown) => request<T>('PUT', path, body),
  patch: <T>(path: string, body: unknown) => request<T>('PATCH', path, body),
  delete: <T>(path: string) => request<T>('DELETE', path),
};

export function query(params: Record<string, string | number | boolean | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== null && value !== '') search.set(key, String(value));
  }
  const s = search.toString();
  return s ? `?${s}` : '';
}
