export type ApiResult<T> = {
  ok: boolean;
  status: number;
  data: T | null;
  code: string;
  reason?: string;
  fields: Record<string, string>;
};

export async function sendJson<T>(url: string, method: string, body?: unknown): Promise<ApiResult<T>> {
  const response = await fetch(url, {
    method,
    headers: body === undefined ? undefined : { "Content-Type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body),
  }).catch(() => null);

  return result<T>(response);
}

/** Posts one file as multipart, in the "file" field. The answer comes back in the same shape as sendJson's. */
export async function uploadFile<T>(url: string, file: Blob): Promise<ApiResult<T>> {
  const form = new FormData();
  form.append("file", file);

  const response = await fetch(url, { method: "POST", body: form }).catch(() => null);

  return result<T>(response);
}

async function result<T>(response: Response | null): Promise<ApiResult<T>> {
  if (response?.status === 401) {
    window.location.assign(`/api/auth/refresh?next=${encodeURIComponent(window.location.pathname + window.location.search)}`);
  }

  const data = response && response.status !== 204 ? await response.json().catch(() => null) : null;

  return {
    ok: Boolean(response?.ok),
    status: response?.status ?? 0,
    data: response?.ok ? (data as T) : null,
    code: response ? (data?.code ?? "generic") : "unavailable",
    reason: data?.reason,
    fields: data?.fields ?? {},
  };
}
