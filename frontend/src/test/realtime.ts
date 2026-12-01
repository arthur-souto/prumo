import { vi } from "vitest";

/**
 * Stands in for the backend of the real-time channel: GET .../realtime answers an event stream the test writes to with
 * {@link channel.push}, and POST .../presence/heartbeat answers 204 and is recorded. Anything else fails loudly.
 */
export function stubChannel({ status = 200 }: { status?: number } = {}) {
  const encoder = new TextEncoder();
  let stream: ReadableStreamDefaultController<Uint8Array> | null = null;
  const heartbeats: { sessionId: string; storyKey: string | null }[] = [];

  let down = false;

  const spy = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = new URL(String(input), "http://localhost");

    if (url.pathname.endsWith("/presence/heartbeat") && init?.method === "POST") {
      heartbeats.push(JSON.parse(String(init.body)));
      return new Response(null, { status: 204 });
    }

    if (url.pathname.endsWith("/realtime")) {
      if (down) throw new TypeError("fetch failed");
      if (status !== 200) return new Response(null, { status });
      const body = new ReadableStream<Uint8Array>({
        start(controller) {
          stream = controller;
          init?.signal?.addEventListener("abort", () => controller.error(new DOMException("aborted", "AbortError")));
        },
      });
      return new Response(body, { status: 200, headers: { "Content-Type": "text/event-stream" } });
    }

    throw new Error(`Unexpected ${init?.method ?? "GET"} ${url.pathname}`);
  });

  vi.stubGlobal("fetch", spy);

  return {
    fetch: spy,
    heartbeats,
    /** Sends one message on the open stream. */
    push(type: string, payload: unknown) {
      stream?.enqueue(encoder.encode(`data:${JSON.stringify({ type, payload })}\n\n`));
    },
    /** The server goes away: the open stream ends and every reconnection fails until {@link channel.up}. */
    down() {
      down = true;
      stream?.close();
      stream = null;
    },
    up() {
      down = false;
    },
  };
}

export const ana = { userId: "u-ana", name: "Ana", avatarUrl: null, viewing: [] as string[] };
export const bruno = { userId: "u-bruno", name: "Bruno", avatarUrl: "/api/v1/avatars/u-bruno", viewing: [] as string[] };
