import { beforeEach, describe, expect, it, vi } from "vitest";

const proxyToBackend = vi.fn(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/proxy", () => ({ proxyToBackend }));

const { DELETE, GET, POST, PUT } = await import("./route");

function context(id: string, path: string[]) {
  return { params: Promise.resolve({ id, path }) };
}

describe("workspace proxy", () => {
  beforeEach(() => proxyToBackend.mockClear());

  it("forwards the member invite routes", async () => {
    await GET(new Request("http://localhost/x"), context("w1", ["members", "invites"]));
    await POST(new Request("http://localhost/x", { method: "POST", body: "{}" }), context("w1", ["members", "invites", "i1", "reissue"]));
    await DELETE(new Request("http://localhost/x", { method: "DELETE" }), context("w1", ["members", "invites", "i1"]));

    expect(proxyToBackend.mock.calls).toEqual([
      ["/api/v1/workspaces/w1/members/invites", "GET", undefined],
      ["/api/v1/workspaces/w1/members/invites/i1/reissue", "POST", {}],
      ["/api/v1/workspaces/w1/members/invites/i1", "DELETE", undefined],
    ]);
  });

  it("forwards listing, removing and leaving members, with no body", async () => {
    await GET(new Request("http://localhost/x"), context("w1", ["members"]));
    await DELETE(new Request("http://localhost/x", { method: "DELETE" }), context("w1", ["members", "u2"]));
    await DELETE(new Request("http://localhost/x", { method: "DELETE" }), context("w1", ["members", "me"]));

    expect(proxyToBackend.mock.calls).toEqual([
      ["/api/v1/workspaces/w1/members", "GET", undefined],
      ["/api/v1/workspaces/w1/members/u2", "DELETE", undefined],
      ["/api/v1/workspaces/w1/members/me", "DELETE", undefined],
    ]);
  });

  it("forwards the workspace history and changing a member's role", async () => {
    await GET(new Request("http://localhost/x"), context("w1", ["activity"]));
    await PUT(new Request("http://localhost/x", { method: "PUT", body: JSON.stringify({ role: "VIEWER" }) }), context("w1", ["members", "u2", "role"]));

    expect(proxyToBackend.mock.calls).toEqual([
      ["/api/v1/workspaces/w1/activity", "GET", undefined],
      ["/api/v1/workspaces/w1/members/u2/role", "PUT", { role: "VIEWER" }],
    ]);
  });

  it("refuses unknown roots and odd segments", async () => {
    const unknown = await GET(new Request("http://localhost/x"), context("w1", ["admin"]));
    const odd = await GET(new Request("http://localhost/x"), context("w1", ["members", "..%2F"]));

    expect(unknown.status).toBe(404);
    expect(odd.status).toBe(404);
    expect(proxyToBackend).not.toHaveBeenCalled();
  });
});
