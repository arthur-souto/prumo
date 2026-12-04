import { backendFetch } from "@/lib/backend";

// Answers stream (JSON or server-sent events): rendered on every request, in Node, never cached.
export const runtime = "nodejs";
export const dynamic = "force-dynamic";

/** Headers an MCP client needs on the way in; anything else, cookies included, stays here. */
const FORWARDED_REQUEST_HEADERS = ["authorization", "content-type", "accept", "mcp-protocol-version", "mcp-session-id", "last-event-id"];

/** Headers of the backend's answer the client may need. */
const FORWARDED_RESPONSE_HEADERS = ["content-type", "www-authenticate", "mcp-session-id", "cache-control"];

function pick(headers: Headers, names: string[]) {
  const picked = new Headers();

  for (const name of names) {
    const value = headers.get(name);
    if (value !== null) picked.set(name, value);
  }

  return picked;
}

/**
 * The MCP endpoint for AI agents (docs/mcp.md). In the quickstart only this app's port is published, so agents reach
 * the backend's /mcp through here. Unlike the /api routes, the agent brings its own credential (a personal access
 * token in Authorization): the session cookie is never read or sent, and the answer is relayed byte for byte.
 */
async function forward(request: Request) {
  const hasBody = request.method === "POST";
  const upstream = await backendFetch("/mcp", {
    method: request.method,
    headers: pick(request.headers, FORWARDED_REQUEST_HEADERS),
    body: hasBody ? await request.text() : undefined,
    signal: request.signal,
  }).catch(() => null);

  if (!upstream) {
    return new Response(null, { status: 502 });
  }

  const headers = pick(upstream.headers, FORWARDED_RESPONSE_HEADERS);
  // keep proxies (and the compression of `next start`) from holding back a streamed answer
  headers.set("Cache-Control", "no-cache, no-transform");
  headers.set("X-Accel-Buffering", "no");

  return new Response(upstream.body, { status: upstream.status, headers });
}

export const GET = forward;
export const POST = forward;
export const DELETE = forward;
