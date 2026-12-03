import { beforeEach, describe, expect, it, vi } from "vitest";

const requestHeaders = new Headers();
const backendFetch = vi.fn<(path: string, init?: RequestInit) => Promise<Response>>(async () => Response.json({}));

vi.mock("next/headers", () => ({ headers: async () => requestHeaders }));
vi.mock("./backend", () => ({ backendFetch }));
vi.mock("./cookies", () => ({ readAccessToken: async () => "token" }));

const { proxyToBackend, proxyUpload } = await import("./proxy");

function sent(index = 0) {
  return new Headers(backendFetch.mock.calls[index][1]?.headers);
}

describe("a refused edit", () => {
  it("brings the story as it is now on a version conflict, and nothing else of the backend's answer", async () => {
    backendFetch.mockResolvedValueOnce(
      Response.json(
        { code: "STORY_VERSION_CONFLICT", currentVersion: 4, current: { key: "PRU-1", title: "Theirs" }, conflicts: [], trace: "secret" },
        { status: 409 },
      ),
    );

    const response = await proxyToBackend("/api/v1/workspaces/w1/stories/PRU-1", "PUT", {});
    const body = await response.json();

    expect(response.status).toBe(409);
    expect(body).toEqual({
      code: "conflict",
      reason: "STORY_VERSION_CONFLICT",
      fields: {},
      conflict: { currentVersion: 4, current: { key: "PRU-1", title: "Theirs" }, conflicts: [] },
    });
  });

  it("does not relay a body on any other 409", async () => {
    backendFetch.mockResolvedValueOnce(Response.json({ code: "KEY_TAKEN", current: { secret: true } }, { status: 409 }));

    const body = await (await proxyToBackend("/api/v1/workspaces/w1/stories", "POST", {})).json();

    expect(body).toEqual({ code: "conflict", reason: "KEY_TAKEN", fields: {} });
  });
});

describe("origin forwarding", () => {
  beforeEach(() => {
    backendFetch.mockClear();
    requestHeaders.delete("X-Prumo-Session");
    requestHeaders.delete("X-Other");
  });

  it("passes the tab's id on to the backend with a change, and nothing else of the browser's", async () => {
    requestHeaders.set("X-Prumo-Session", "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21");
    requestHeaders.set("X-Other", "secret");

    await proxyToBackend("/api/v1/workspaces/w1/stories", "POST", { title: "x" });
    await proxyUpload("/api/v1/workspaces/w1/evidences", new FormData());

    expect(sent(0).get("X-Prumo-Session")).toBe("0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21");
    expect(sent(0).get("Authorization")).toBe("Bearer token");
    expect(sent(0).get("X-Other")).toBeNull();
    expect(sent(1).get("X-Prumo-Session")).toBe("0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21");
  });

  it("drops a value that is not a UUID, and does not send it on reads", async () => {
    requestHeaders.set("X-Prumo-Session", "<script>alert(1)</script>");
    await proxyToBackend("/api/v1/workspaces/w1/stories/PRU-1", "PUT", {});
    requestHeaders.set("X-Prumo-Session", "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21");
    await proxyToBackend("/api/v1/workspaces/w1/board", "GET");

    expect(sent(0).get("X-Prumo-Session")).toBeNull();
    expect(sent(1).get("X-Prumo-Session")).toBeNull();
  });
});
