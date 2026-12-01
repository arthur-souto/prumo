import { beforeEach, describe, expect, it, vi } from "vitest";

const proxyFile = vi.fn(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/proxy", () => ({ proxyFile }));

const { GET } = await import("./route");

function get(id: string) {
  return GET(new Request(`http://localhost/api/v1/avatars/${id}`), { params: Promise.resolve({ id }) });
}

describe("GET /api/v1/avatars/[id]", () => {
  beforeEach(() => proxyFile.mockClear());

  it("streams the picture from the same path on the backend", async () => {
    await get("0b7c4f3e-8d1a-4c55-9a8e-2f6b1d3c4e5f");

    expect(proxyFile).toHaveBeenCalledWith("/api/v1/avatars/0b7c4f3e-8d1a-4c55-9a8e-2f6b1d3c4e5f");
  });

  it.each(["..", "abc", "0b7c4f3e-8d1a-4c55-9a8e-2f6b1d3c4e5f%2F..", "x".repeat(36)])("answers 404 for %s", async (id) => {
    const response = await get(id);

    expect(response.status).toBe(404);
    expect(proxyFile).not.toHaveBeenCalled();
  });
});
