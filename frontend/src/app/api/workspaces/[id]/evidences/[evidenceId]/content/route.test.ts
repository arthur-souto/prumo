import { beforeEach, describe, expect, it, vi } from "vitest";

const proxyFile = vi.fn(async () => new Response(null, { status: 200 }));
vi.mock("@/lib/proxy", () => ({ proxyFile }));

const { GET } = await import("./route");

const EVIDENCE = "0b7c4f3e-8d1a-4c55-9a8e-2f6b1d3c4e5f";

function get(query = "", id = "w1", evidenceId = EVIDENCE) {
  return GET(new Request(`http://localhost/api/workspaces/${id}/evidences/${evidenceId}/content${query}`), {
    params: Promise.resolve({ id, evidenceId }),
  });
}

describe("GET /api/workspaces/[id]/evidences/[evidenceId]/content", () => {
  beforeEach(() => proxyFile.mockClear());

  it("streams the image to show it", async () => {
    await get();

    expect(proxyFile).toHaveBeenCalledWith(`/api/v1/workspaces/w1/evidences/${EVIDENCE}/content`, { download: undefined });
  });

  it("asks for an attachment with the given name to download it", async () => {
    await get("?download=PRU-1-evidence-2");

    expect(proxyFile).toHaveBeenCalledWith(`/api/v1/workspaces/w1/evidences/${EVIDENCE}/content`, { download: "PRU-1-evidence-2" });
  });

  it.each(["", "a/b", "a\"b", "x".repeat(101), "nome com espaço"])("refuses the download name %j", async (name) => {
    const response = await get(`?download=${encodeURIComponent(name)}`);

    expect(response.status).toBe(400);
    expect(proxyFile).not.toHaveBeenCalled();
  });

  it("answers 404 for an id that is not one", async () => {
    expect((await get("", "w1", "..")).status).toBe(404);
  });
});
