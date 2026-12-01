import { beforeEach, describe, expect, it, vi } from "vitest";

const proxyToBackend = vi.fn(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/proxy", () => ({ proxyToBackend }));

const { POST } = await import("./route");

function request(body: unknown) {
  return new Request("http://localhost/api/invites/accept", { method: "POST", body: JSON.stringify(body) });
}

describe("POST /api/invites/accept", () => {
  beforeEach(() => proxyToBackend.mockClear());

  it("forwards only the token, in the body", async () => {
    await POST(request({ token: "tok-1", workspaceId: "ignored" }));

    expect(proxyToBackend).toHaveBeenCalledWith("/api/v1/invites/accept", "POST", { token: "tok-1" });
  });

  it.each([{}, { token: "" }, { token: 42 }, null])("answers 404 without calling the backend for %j", async (body) => {
    const response = await POST(request(body));

    expect(response.status).toBe(404);
    expect(await response.json()).toEqual({ code: "notFound" });
    expect(proxyToBackend).not.toHaveBeenCalled();
  });
});
