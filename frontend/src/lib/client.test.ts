import { describe, expect, it, vi } from "vitest";
import { mockFetch, sentBody } from "@/test/fetch";
import { PERMISSION_DENIED_EVENT, sendJson } from "./client";

describe("sendJson", () => {
  it("sends JSON and returns the parsed answer", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/things", status: 201, body: { id: "1" } }]);

    const result = await sendJson<{ id: string }>("/api/things", "POST", { name: "x" });

    expect(result).toMatchObject({ ok: true, status: 201, data: { id: "1" } });
    expect(sentBody(fetch)).toEqual({ name: "x" });
    expect(fetch.mock.calls[0][1]?.headers).toEqual({ "Content-Type": "application/json" });
  });

  it("sends no body nor content type without a payload and accepts an empty 204", async () => {
    const fetch = mockFetch([{ method: "DELETE", path: "/api/things/1", status: 204 }]);

    const result = await sendJson("/api/things/1", "DELETE");

    expect(result).toMatchObject({ ok: true, status: 204, data: null });
    expect(fetch.mock.calls[0][1]).toMatchObject({ headers: undefined, body: undefined });
  });

  it("keeps the error code, reason and field errors of a failed request", async () => {
    mockFetch([
      {
        method: "POST",
        path: "/api/things",
        status: 422,
        body: { code: "fixFields", reason: "BRANCH_EXISTS", fields: { name: "taken" } },
      },
    ]);

    const result = await sendJson("/api/things", "POST", {});

    expect(result).toEqual({ ok: false, status: 422, data: null, code: "fixFields", reason: "BRANCH_EXISTS", fields: { name: "taken" } });
  });

  it("exposes the story of a version conflict, and only on a 409", async () => {
    const conflict = { currentVersion: 3, current: { key: "PRU-1" }, conflicts: [] };
    mockFetch([
      { method: "PUT", path: "/api/s", status: 409, body: { code: "conflict", reason: "STORY_VERSION_CONFLICT", fields: {}, conflict } },
      { method: "PUT", path: "/api/t", status: 400, body: { code: "fixFields", fields: {}, conflict } },
    ]);

    expect((await sendJson("/api/s", "PUT", {})).conflict).toEqual(conflict);
    expect((await sendJson("/api/t", "PUT", {})).conflict).toBeUndefined();
  });

  it("reports the backend as unavailable when the request never gets an answer", async () => {
    vi.stubGlobal("fetch", vi.fn().mockRejectedValue(new TypeError("Failed to fetch")));

    const result = await sendJson("/api/things", "GET");

    expect(result).toMatchObject({ ok: false, status: 0, code: "unavailable" });
  });

  it("tells the page when the role no longer allows an action, and only then", async () => {
    mockFetch([
      { method: "DELETE", path: "/api/stories/1", status: 403, body: { code: "forbidden", reason: "PERMISSION_DENIED" } },
      { method: "DELETE", path: "/api/members/1", status: 403, body: { code: "forbidden", reason: "OWNER_PROTECTED" } },
    ]);
    const listener = vi.fn();
    window.addEventListener(PERMISSION_DENIED_EVENT, listener);

    const denied = await sendJson("/api/stories/1", "DELETE");
    await sendJson("/api/members/1", "DELETE");

    expect(denied).toMatchObject({ ok: false, status: 403, code: "forbidden", reason: "PERMISSION_DENIED" });
    expect(listener).toHaveBeenCalledTimes(1);
    window.removeEventListener(PERMISSION_DENIED_EVENT, listener);
  });
});

describe("the tab's id on changes", () => {
  it("goes with every change while a workspace channel is open, and not otherwise", async () => {
    const { setOriginSession } = await import("./realtime/origin");
    const { uploadFile } = await import("./client");
    const fetch = mockFetch([
      { method: "POST", path: "/api/things", status: 201, body: {} },
      { method: "POST", path: "/api/files", status: 201, body: {} },
      { method: "DELETE", path: "/api/things/1", status: 204 },
    ]);

    setOriginSession("0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21");
    await sendJson("/api/things", "POST", { name: "x" });
    await uploadFile("/api/files", new Blob(["x"]));
    setOriginSession(null);
    await sendJson("/api/things/1", "DELETE");

    expect(fetch.mock.calls[0][1]?.headers).toEqual({ "X-Prumo-Session": "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21", "Content-Type": "application/json" });
    expect(fetch.mock.calls[1][1]?.headers).toEqual({ "X-Prumo-Session": "0b8f8a52-55f2-4b2c-9a4b-6a0f3c7d1e21" });
    expect(fetch.mock.calls[2][1]?.headers).toBeUndefined();
  });
});
