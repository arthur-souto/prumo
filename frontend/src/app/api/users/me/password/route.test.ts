import { NextResponse } from "next/server";
import { beforeEach, describe, expect, it, vi } from "vitest";

const proxyToBackend = vi.fn(async () => new NextResponse(null, { status: 204 }));
vi.mock("@/lib/proxy", () => ({ proxyToBackend }));

const { PUT } = await import("./route");

function request(body: unknown) {
  return new Request("http://localhost/api/users/me/password", { method: "PUT", body: JSON.stringify(body) });
}

describe("PUT /api/users/me/password", () => {
  beforeEach(() => proxyToBackend.mockClear());

  it("forwards only the two passwords and clears the session cookies on success", async () => {
    const response = await PUT(request({ currentPassword: "old-pass", newPassword: "brand-new-pass", extra: "x" }));

    expect(proxyToBackend).toHaveBeenCalledWith("/api/v1/users/me/password", "PUT", { currentPassword: "old-pass", newPassword: "brand-new-pass" });
    expect(response.status).toBe(204);
    expect(response.headers.getSetCookie().join(";")).toMatch(/prumo_at=;.*Max-Age=0/i);
    expect(response.headers.getSetCookie().join(";")).toMatch(/prumo_rt=;.*Max-Age=0/i);
  });

  it("keeps the session when the change fails", async () => {
    proxyToBackend.mockResolvedValueOnce(NextResponse.json({ code: "fixFields" }, { status: 400 }));

    const response = await PUT(request({ currentPassword: "wrong", newPassword: "brand-new-pass" }));

    expect(response.status).toBe(400);
    expect(response.headers.getSetCookie()).toEqual([]);
  });

  it.each([{}, { currentPassword: "x" }, null])("refuses %j without calling the backend", async (body) => {
    const response = await PUT(request(body));

    expect(response.status).toBe(400);
    expect(proxyToBackend).not.toHaveBeenCalled();
  });
});
