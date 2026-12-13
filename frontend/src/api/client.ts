import type { ApiProblem, Entity, Page } from "@/types/api";
const configured = (import.meta.env.VITE_API_BASE_URL || "/api/v1").replace(
  /\/$/,
  "",
);
const parsed = new URL(configured, window.location.origin);
if (
  !["http:", "https:"].includes(parsed.protocol) ||
  parsed.username ||
  parsed.password ||
  parsed.search ||
  parsed.hash
)
  throw new Error("Invalid public API base URL");
const base = parsed.href.replace(/\/$/, "");
let csrf: { token: string; headerName: string } | null = null;
let csrfPending: Promise<{ token: string; headerName: string }> | null = null;
export class ApiError extends Error {
  constructor(
    public status: number,
    public problem: ApiProblem,
  ) {
    super(problem.message || "Request failed");
  }
}
async function token() {
  if (csrf) return csrf;
  if (!csrfPending)
    csrfPending = fetch(`${base}/auth/csrf`, {
      credentials: "include",
      cache: "no-store",
    })
      .then(async (r) => {
        if (!r.ok)
          throw new ApiError(r.status, {
            code: "CSRF_SETUP_FAILED",
            message: "Unable to establish a secure session.",
          });
        return (csrf = await r.json());
      })
      .catch(error => {
        if (error instanceof ApiError) throw error;
        throw new ApiError(0,{code:"NETWORK_UNAVAILABLE",message:"Connection unavailable"});
      })
      .finally(() => {
        csrfPending = null;
      });
  return csrfPending;
}
export function resetCsrf() {
  csrf = null;
  csrfPending = null;
}
export async function api<T = Entity>(
  path: string,
  options: {
    method?: string;
    body?: unknown;
    key?: string;
    version?: number;
    signal?: AbortSignal;
  } = {},
): Promise<T> {
  const method = options.method || "GET";
  if (import.meta.env.VITE_STOCKPILOT_MOBILE === "true") {
    if (options.body instanceof FormData) throw new ApiError(501, {code:"MOBILE_UNSUPPORTED",message:"CSV upload is unavailable in the offline Android edition. Enter observations individually."});
    const bridge = (window as unknown as {Capacitor?: {isNativePlatform(): boolean; nativePromise(plugin: string, method: string, data: unknown): Promise<{status: number; data: T & ApiProblem}>}}).Capacitor;
    if (!bridge?.isNativePlatform()) throw new ApiError(503, {code:"NATIVE_REQUIRED",message:"Open the installed Android application."});
    const response = await bridge.nativePromise("StockPilot", "request", {method, path, body: options.body, key: options.key || crypto.randomUUID(), version: options.version}).catch(() => { throw new ApiError(503,{code:"NATIVE_CONNECTION_FAILED",message:"Local connection unavailable"}); });
    if (response.status >= 400) {
      if (response.status === 401 && !path.startsWith("/auth/")) window.dispatchEvent(new Event("stockpilot:expired"));
      throw new ApiError(response.status, response.data);
    }
    return response.data;
  }

  const headers: Record<string, string> = { Accept: "application/json" };
  if (method !== "GET") {
    const c = await token();
    headers[c.headerName] = c.token;
    headers["Idempotency-Key"] = options.key || crypto.randomUUID();
  }
  if (options.version !== undefined)
    headers["If-Match"] = `"${options.version}"`;
  const upload = options.body instanceof FormData;
  if (options.body !== undefined && !upload)
    headers["Content-Type"] = "application/json";
  let response: Response;
  try {
    response = await fetch(`${base}${path}`, {
      method,
      headers,
      credentials: "include",
      cache: "no-store",
      signal: options.signal,
      body:
        options.body === undefined
          ? undefined
          : upload
            ? (options.body as FormData)
            : JSON.stringify(options.body),
    });
  } catch (e) {
    if (e instanceof DOMException && e.name === "AbortError") throw e;
    throw new ApiError(0, {
      code: "NETWORK_UNAVAILABLE",
      message:
        "Cannot reach StockPilot. Check your connection and backend address. Retry the same submission if its outcome is unknown.",
    });
  }
  if (!response.ok) {
    let problem: ApiProblem;
    try {
      problem = await response.json();
    } catch {
      problem = {
        code: "REQUEST_FAILED",
        message: `Request failed (${response.status}).`,
      };
    }
    if (response.status === 401 && !path.startsWith("/auth/")) {
      resetCsrf();
      window.dispatchEvent(new Event("stockpilot:expired"));
    }
    if (response.status === 403 && problem.code === "CSRF_REJECTED")
      resetCsrf();
    throw new ApiError(response.status, problem);
  }
  return response.status === 204 ? (undefined as T) : await response.json();
}
export function params(values: Record<string, unknown>) {
  const p = new URLSearchParams();
  Object.entries(values).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") p.set(k, String(v));
  });
  return p.size ? "?" + p.toString() : "";
}
export function rows<T = Entity>(data: Page<T> | T[] | undefined): T[] {
  return Array.isArray(data) ? data : data?.items || [];
}
