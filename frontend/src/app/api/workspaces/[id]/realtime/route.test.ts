import { beforeEach, describe, expect, it, vi } from "vitest";

const readAccessToken = vi.fn(async (): Promise<string | undefined> => "tok");
const backendFetch = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/cookies", () => ({ readAccessToken }));
vi.mock("@/lib/backend", () => ({ backendFetch }));

const { GET, dynamic, runtime } = await import("./route");

const SESSION = "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21";

function call(id: string, query = `?sessionId=${SESSION}`) {
  const request = new Request(`http://localhost/api/workspaces/${id}/realtime${query}`);
  return { request, response: GET(request, { params: Promise.resolve({ id }) }) };
}

describe("GET /api/workspaces/[id]/realtime", () => {
  beforeEach(() => {
    readAccessToken.mockClear();
    backendFetch.mockClear();
  });

  it("is rendered on every request, in Node", () => {
    expect(runtime).toBe("nodejs");
    expect(dynamic).toBe("force-dynamic");
  });

  it("streams the backend's events with the cookie's token and headers that keep proxies from buffering", async () => {
    const body = new ReadableStream({
      start(controller) {
        controller.enqueue(new TextEncoder().encode('data:{"type":"presence.snapshot"}\n\n'));
        controller.close();
      },
    });
    backendFetch.mockResolvedValueOnce(new Response(body, { status: 200 }));

    const { request, response } = call("w1");
    const answer = await response;

    const [path, init] = backendFetch.mock.calls[0];
    expect(path).toBe(`/api/v1/workspaces/w1/realtime?sessionId=${SESSION}`);
    expect(new Headers(init?.headers).get("Authorization")).toBe("Bearer tok");
    expect(init?.signal).toBe(request.signal);
    expect(answer.status).toBe(200);
    expect(answer.headers.get("Content-Type")).toBe("text/event-stream; charset=utf-8");
    expect(answer.headers.get("Cache-Control")).toBe("no-cache, no-transform");
    expect(answer.headers.get("X-Accel-Buffering")).toBe("no");
    expect(answer.headers.get("Content-Encoding")).toBeNull();
    expect(await answer.text()).toBe('data:{"type":"presence.snapshot"}\n\n');
  });

  it.each([
    ["a bad workspace id", "w/1", `?sessionId=${SESSION}`],
    ["no session", "w1", ""],
    ["a session that is not a UUID", "w1", "?sessionId=abc"],
  ])("answers 404 without calling the backend for %s", async (_case, id, query) => {
    const answer = await call(id, query).response;

    expect(answer.status).toBe(404);
    expect(backendFetch).not.toHaveBeenCalled();
  });

  it("passes on where the tab's board stands, and drops a malformed position without echoing it", async () => {
    const epoch = "6F1C2D3E-4A5B-4C6D-8E7F-901234567890";
    await call("w1", `?sessionId=${SESSION}&epoch=${epoch}&since=42`).response;
    await call("w1", `?sessionId=${SESSION}&epoch=<script>&since=42`).response;
    await call("w1", `?sessionId=${SESSION}&epoch=${epoch}&since=-1`).response;
    await call("w1", `?sessionId=${SESSION}&epoch=${epoch}&since=9999999999999999`).response;
    await call("w1", `?sessionId=${SESSION}&since=42`).response;

    const paths = backendFetch.mock.calls.map(([path]) => path);
    expect(paths[0]).toBe(`/api/v1/workspaces/w1/realtime?sessionId=${SESSION}&epoch=${epoch.toLowerCase()}&since=42`);
    expect(paths.slice(1)).toEqual(Array(4).fill(`/api/v1/workspaces/w1/realtime?sessionId=${SESSION}`));
  });

  it("answers 401 without a session cookie", async () => {
    readAccessToken.mockResolvedValueOnce(undefined);

    expect((await call("w1").response).status).toBe(401);
    expect(backendFetch).not.toHaveBeenCalled();
  });

  it.each([401, 403, 404])("passes the backend's %i through, without a body", async (status) => {
    backendFetch.mockResolvedValueOnce(new Response("{}", { status }));

    const answer = await call("w1").response;

    expect(answer.status).toBe(status);
    expect(await answer.text()).toBe("");
  });

  it("answers 502 when the backend is unreachable", async () => {
    backendFetch.mockRejectedValueOnce(new TypeError("fetch failed"));

    expect((await call("w1").response).status).toBe(502);
  });
});
