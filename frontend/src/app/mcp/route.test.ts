import { beforeEach, describe, expect, it, vi } from "vitest";

const backendFetch = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/backend", () => ({ backendFetch }));

const { POST, GET, dynamic, runtime } = await import("./route");

const BODY = '{"jsonrpc":"2.0","id":1,"method":"tools/list"}';
const post = (headers: Record<string, string>) => new Request("http://localhost:7300/mcp", { method: "POST", headers, body: BODY });

describe("/mcp", () => {
  beforeEach(() => backendFetch.mockClear());

  it("is rendered on every request, in Node", () => {
    expect(runtime).toBe("nodejs");
    expect(dynamic).toBe("force-dynamic");
  });

  it("forwards the agent's own Authorization and body, never the session cookie", async () => {
    await POST(post({
      Authorization: "Bearer prumo_pat_abc",
      "Content-Type": "application/json",
      Accept: "application/json, text/event-stream",
      Cookie: "prumo_access=secret",
    }));

    const [path, init] = backendFetch.mock.calls[0];
    const headers = new Headers(init?.headers);
    expect(path).toBe("/mcp");
    expect(init?.method).toBe("POST");
    expect(init?.body).toBe(BODY);
    expect(headers.get("authorization")).toBe("Bearer prumo_pat_abc");
    expect(headers.get("accept")).toBe("application/json, text/event-stream");
    expect(headers.get("cookie")).toBeNull();
  });

  it("relays the backend's status, body and WWW-Authenticate as they come", async () => {
    backendFetch.mockResolvedValueOnce(new Response("", { status: 401, headers: { "WWW-Authenticate": 'Bearer error="invalid_token"' } }));

    const answer = await POST(post({ "Content-Type": "application/json" }));

    expect(answer.status).toBe(401);
    expect(answer.headers.get("www-authenticate")).toBe('Bearer error="invalid_token"');
    expect(answer.headers.get("cache-control")).toBe("no-cache, no-transform");
  });

  it("sends no body on GET", async () => {
    await GET(new Request("http://localhost:7300/mcp", { headers: { Accept: "text/event-stream" } }));

    expect(backendFetch.mock.calls[0][1]?.body).toBeUndefined();
  });

  it("answers 502 when the backend is down", async () => {
    backendFetch.mockRejectedValueOnce(new Error("ECONNREFUSED"));

    expect((await POST(post({}))).status).toBe(502);
  });
});
