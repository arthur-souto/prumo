import { screen, waitFor, within } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import type { PersonalAccessToken } from "@/lib/board-types";
import { mockFetch, sentBody } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { PersonalAccessTokenSettings } from "./PersonalAccessTokenSettings";

afterEach(() => router.reset());

const TOKEN: PersonalAccessToken = {
  id: "11111111-1111-1111-1111-111111111111",
  name: "cli",
  scope: "READ",
  hint: "DEFG",
  createdAt: "2026-12-01T12:00:00Z",
  expiresAt: null,
  lastUsedAt: null,
  revokedAt: null,
};

describe("PersonalAccessTokenSettings", () => {
  it("creates a token and shows it once", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/users/me/tokens", status: 201, body: { token: "prumo_pat_secret", details: TOKEN } }]);
    const { user } = renderWithProviders(<PersonalAccessTokenSettings tokens={[]} />);

    expect(screen.getByText("No tokens yet")).toBeInTheDocument();

    await user.type(screen.getByLabelText(/^Token name/), "cli");
    await user.click(screen.getByRole("button", { name: "Create token" }));

    expect(await screen.findByTestId("new-token")).toHaveTextContent("prumo_pat_secret");
    expect(sentBody(fetch)).toEqual({ name: "cli", scope: "READ", expiresInDays: 90 });
    expect(router.refresh).toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "Done" }));

    expect(screen.queryByTestId("new-token")).not.toBeInTheDocument();
  });

  it("copies the new token, and asks to copy by hand when the browser blocks it", async () => {
    mockFetch([{ method: "POST", path: "/api/users/me/tokens", status: 201, body: { token: "prumo_pat_secret", details: TOKEN } }]);
    const { user } = renderWithProviders(<PersonalAccessTokenSettings tokens={[]} />);

    await user.type(screen.getByLabelText(/^Token name/), "cli");
    await user.click(screen.getByRole("button", { name: "Create token" }));
    await user.click(await screen.findByRole("button", { name: "Copy" }));

    expect(await screen.findByText("Token copied")).toBeInTheDocument();
    expect(await navigator.clipboard.readText()).toBe("prumo_pat_secret");

    vi.spyOn(navigator.clipboard, "writeText").mockRejectedValueOnce(new Error("denied"));
    vi.spyOn(navigator.clipboard, "write").mockRejectedValueOnce(new Error("denied"));
    await user.click(screen.getByRole("button", { name: "Copy" }));

    expect(await screen.findByText("Could not copy. Select the token and copy it by hand.")).toBeInTheDocument();
  });

  it("lists a token by its ending and revokes it after confirming", async () => {
    const fetch = mockFetch([{ method: "DELETE", path: `/api/users/me/tokens/${TOKEN.id}`, status: 204 }]);
    const { user } = renderWithProviders(<PersonalAccessTokenSettings tokens={[TOKEN]} />);

    expect(screen.getByText(/…DEFG/)).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Revoke" }));
    expect(fetch).not.toHaveBeenCalled();
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Revoke" }));

    await waitFor(() => expect(router.refresh).toHaveBeenCalled());
    expect(fetch.mock.calls[0][0]).toBe(`/api/users/me/tokens/${TOKEN.id}`);
    expect(fetch.mock.calls[0][1]?.method).toBe("DELETE");
  });
});
