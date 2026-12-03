import { afterEach, describe, expect, it, vi } from "vitest";
import { isGithubLoginAvailable } from "./auth-providers";
import { backendFetch } from "./backend";

vi.mock("./backend", () => ({ backendFetch: vi.fn() }));

afterEach(() => vi.mocked(backendFetch).mockReset());

describe("isGithubLoginAvailable", () => {
  it("is false only when the backend says GitHub login is off", async () => {
    vi.mocked(backendFetch).mockResolvedValue(Response.json({ github: false }));

    expect(await isGithubLoginAvailable()).toBe(false);
    expect(backendFetch).toHaveBeenCalledWith("/api/v1/public/auth-providers");
  });

  it("is true when GitHub login is configured", async () => {
    vi.mocked(backendFetch).mockResolvedValue(Response.json({ github: true }));

    expect(await isGithubLoginAvailable()).toBe(true);
  });

  it("keeps the button when the backend cannot answer", async () => {
    vi.mocked(backendFetch).mockResolvedValue(new Response(null, { status: 503 }));
    expect(await isGithubLoginAvailable()).toBe(true);

    vi.mocked(backendFetch).mockRejectedValue(new Error("offline"));
    expect(await isGithubLoginAvailable()).toBe(true);
  });
});
