import { NextResponse } from "next/server";
import { backendFetch } from "@/lib/backend";
import { readAccessToken } from "@/lib/cookies";

// A long-lived stream: rendered on every request, in Node (the upstream fetch must stay open), never cached.
export const runtime = "nodejs";
export const dynamic = "force-dynamic";

type Context = { params: Promise<{ id: string }> };

const SEGMENT = /^[A-Za-z0-9._-]+$/;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const VERSION = /^\d{1,15}$/;

/**
 * Where the tab's board stands (live board), passed on only when both parts are well formed. Anything else is dropped,
 * never echoed: the tab then just gets no replay, and the first event out of order makes it reload.
 */
function resumeFrom(params: URLSearchParams) {
  const epoch = params.get("epoch") ?? "";
  const since = params.get("since") ?? "";
  return UUID.test(epoch) && VERSION.test(since) ? `&epoch=${epoch.toLowerCase()}&since=${since}` : "";
}

/**
 * Relays the workspace's real-time channel (server-sent events) from the backend, byte for byte, with the session's
 * token from the httpOnly cookie, so the token never reaches the browser or a URL. The catch-all proxy cannot do this:
 * it buffers a JSON answer. Closing the tab aborts the request, and the abort closes the upstream stream too.
 */
export async function GET(request: Request, { params }: Context) {
  const { id } = await params;
  const query = new URL(request.url).searchParams;
  const sessionId = query.get("sessionId") ?? "";

  if (!SEGMENT.test(id) || !UUID.test(sessionId)) {
    return NextResponse.json({ code: "notFound" }, { status: 404 });
  }

  const token = await readAccessToken();

  if (!token) {
    return new Response(null, { status: 401 });
  }

  const upstream = await backendFetch(`/api/v1/workspaces/${id}/realtime?sessionId=${sessionId}${resumeFrom(query)}`, {
    headers: { Authorization: `Bearer ${token}`, Accept: "text/event-stream" },
    signal: request.signal,
  }).catch(() => null);

  if (!upstream) {
    return new Response(null, { status: 502 });
  }

  if (!upstream.ok || !upstream.body) {
    await upstream.body?.cancel().catch(() => undefined);
    return new Response(null, { status: upstream.status });
  }

  return new Response(upstream.body, {
    status: 200,
    headers: {
      "Content-Type": "text/event-stream; charset=utf-8",
      // no-transform also keeps the compression of `next start` away: a gzipped stream would be held back in chunks
      "Cache-Control": "no-cache, no-transform",
      // nginx and similar proxies: pass every event through as it comes
      "X-Accel-Buffering": "no",
    },
  });
}
