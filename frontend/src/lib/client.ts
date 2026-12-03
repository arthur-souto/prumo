import type { Story } from "./board-types";
import { originHeaders } from "./realtime/origin";

export type ApiResult<T> = {
  ok: boolean;
  status: number;
  data: T | null;
  code: string;
  reason?: string;
  fields: Record<string, string>;
  /** On a 409 STORY_VERSION_CONFLICT: the story as it is now, and the fields that cannot be merged. */
  conflict?: StoryConflict;
};

export type StoryConflict = {
  currentVersion?: number;
  current: Story;
  conflicts: { field: string; base: unknown; current: unknown; mine: unknown }[];
};

/**
 * Fired on the window when the server refuses an action for the current role (403 PERMISSION_DENIED): the role may have
 * changed since the page loaded, so the shell refetches the workspace and the interface follows the new permissions.
 */
export const PERMISSION_DENIED_EVENT = "prumo:permission-denied";

export async function sendJson<T>(url: string, method: string, body?: unknown): Promise<ApiResult<T>> {
  const response = await fetch(url, {
    method,
    headers: someHeaders({ ...originHeaders(), ...(body === undefined ? {} : { "Content-Type": "application/json" }) }),
    body: body === undefined ? undefined : JSON.stringify(body),
  }).catch(() => null);

  return result<T>(response);
}

/** Posts one file as multipart, in the "file" field. The answer comes back in the same shape as sendJson's. */
export async function uploadFile<T>(url: string, file: Blob): Promise<ApiResult<T>> {
  const form = new FormData();
  form.append("file", file);

  const response = await fetch(url, { method: "POST", headers: someHeaders(originHeaders()), body: form }).catch(() => null);

  return result<T>(response);
}

function someHeaders(headers: Record<string, string>) {
  return Object.keys(headers).length > 0 ? headers : undefined;
}

async function result<T>(response: Response | null): Promise<ApiResult<T>> {
  if (response?.status === 401) {
    // eslint-disable-next-line @next/next/no-location-assign-relative-destination -- a route handler that sets cookies and redirects, so it needs a full document load
    window.location.assign(`/api/auth/refresh?next=${encodeURIComponent(window.location.pathname + window.location.search)}`);
  }

  const data = response && response.status !== 204 ? await response.json().catch(() => null) : null;

  if (response?.status === 403 && data?.reason === "PERMISSION_DENIED") {
    window.dispatchEvent(new Event(PERMISSION_DENIED_EVENT));
  }

  return {
    ok: Boolean(response?.ok),
    status: response?.status ?? 0,
    data: response?.ok ? (data as T) : null,
    code: response ? (data?.code ?? "generic") : "unavailable",
    reason: data?.reason,
    fields: data?.fields ?? {},
    conflict: response?.status === 409 && data?.conflict?.current ? (data.conflict as StoryConflict) : undefined,
  };
}
