import { headers } from "next/headers";
import { NextResponse } from "next/server";
import { backendFetch } from "./backend";
import { readAccessToken } from "./cookies";
import { ORIGIN_HEADER, validOrigin } from "./realtime/origin";

function codeFor(status: number) {
  switch (status) {
    case 400:
      return "fixFields";
    case 401:
      return "sessionExpired";
    case 403:
      return "forbidden";
    case 404:
      return "notFound";
    case 409:
      return "conflict";
    case 413:
      return "tooLarge";
    case 415:
      return "unsupportedType";
    case 422:
      return "unprocessable";
    default:
      return "generic";
  }
}

/**
 * The browser tab's `X-Prumo-Session`, passed on to the backend so the live board can stamp the events of this change
 * with it. Only this header is forwarded, and only when it is a UUID; outside a request (tests) there is none.
 */
async function origin(): Promise<Record<string, string>> {
  try {
    const value = validOrigin((await headers()).get(ORIGIN_HEADER));
    return value ? { [ORIGIN_HEADER]: value } : {};
  } catch {
    return {};
  }
}

export async function proxyToBackend(path: string, method: string, body?: unknown) {
  const token = await readAccessToken();

  if (!token) {
    return NextResponse.json({ code: "sessionExpired" }, { status: 401 });
  }

  const response = await backendFetch(path, {
    method,
    headers: {
      ...(method === "GET" ? {} : await origin()),
      Authorization: `Bearer ${token}`,
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  }).catch(() => null);

  if (!response) {
    return NextResponse.json({ code: "unavailable" }, { status: 502 });
  }

  if (response.status === 204) {
    return new NextResponse(null, { status: 204 });
  }

  return relay(response);
}

/** Passes a JSON answer through, and turns an error into the { code, reason, fields } shape the client expects. */
async function relay(response: Response) {
  const payload = await response.json().catch(() => null);

  if (response.ok) {
    return NextResponse.json(payload, { status: response.status });
  }

  const fields: Record<string, string> = {};
  for (const error of payload?.errors ?? []) {
    fields[error.field] = error.message;
  }

  // a refused edit (409) brings the story as it is now, so the form can offer to merge or reload it; nothing else is relayed
  const conflict = response.status === 409 && payload?.code === "STORY_VERSION_CONFLICT" ? conflictOf(payload) : undefined;

  return NextResponse.json(
    { code: codeFor(response.status), reason: typeof payload?.code === "string" ? payload.code : undefined, fields, conflict },
    { status: response.status },
  );
}

function conflictOf(payload: { currentVersion?: unknown; current?: unknown; conflicts?: unknown }) {
  return {
    currentVersion: typeof payload.currentVersion === "number" ? payload.currentVersion : undefined,
    current: payload.current,
    conflicts: Array.isArray(payload.conflicts) ? payload.conflicts : [],
  };
}

/** Sends a multipart form (a file upload) to the backend with the session's token. */
export async function proxyUpload(path: string, form: FormData) {
  const token = await readAccessToken();

  if (!token) {
    return NextResponse.json({ code: "sessionExpired" }, { status: 401 });
  }

  const response = await backendFetch(path, {
    method: "POST",
    headers: { ...(await origin()), Authorization: `Bearer ${token}` },
    body: form,
  }).catch(() => null);

  if (!response) {
    return NextResponse.json({ code: "unavailable" }, { status: 502 });
  }

  return relay(response);
}

const FILE_HEADERS = ["Content-Type", "Content-Length", "Cache-Control", "Content-Disposition", "X-Content-Type-Options"];

/**
 * Streams a file from the backend with the session's token, so the browser can show it in an <img> without ever
 * holding the token. A redirect to a temporary URL (storage drivers that sign URLs) is handed to the browser as is.
 *
 * With `download`, the file comes as an attachment with that name plus the extension of its type. A redirect is then
 * followed here, without the token, because browsers ignore the download hint for files on another host.
 */
export async function proxyFile(path: string, { download }: { download?: string } = {}) {
  const token = await readAccessToken();

  if (!token) {
    return new NextResponse(null, { status: 401 });
  }

  const response = await backendFetch(path, {
    headers: { Authorization: `Bearer ${token}` },
    redirect: "manual",
  }).catch(() => null);

  if (!response) {
    return new NextResponse(null, { status: 502 });
  }

  const location = response.headers.get("Location");
  if (download && response.status >= 300 && response.status < 400 && location) {
    const signed = await fetch(location).catch(() => null);
    return signed ? fileResponse(signed, download) : new NextResponse(null, { status: 502 });
  }
  if (response.status >= 300 && response.status < 400 && location) {
    return new NextResponse(null, { status: response.status, headers: { Location: location, "Cache-Control": "no-store" } });
  }

  return fileResponse(response, download);
}

const EXTENSIONS: Record<string, string> = { "image/png": "png", "image/jpeg": "jpg", "image/webp": "webp" };

function fileResponse(response: Response, download?: string) {
  if (!response.ok || !response.body) {
    return new NextResponse(null, { status: response.status });
  }

  const headers = new Headers();
  for (const name of FILE_HEADERS) {
    const value = response.headers.get(name);
    if (value) headers.set(name, value);
  }

  if (download) {
    const type = (response.headers.get("Content-Type") ?? "").split(";")[0].trim().toLowerCase();
    const extension = EXTENSIONS[type];
    headers.set("Content-Disposition", `attachment; filename="${extension ? `${download}.${extension}` : download}"`);
  }

  return new NextResponse(response.body, { status: 200, headers });
}
