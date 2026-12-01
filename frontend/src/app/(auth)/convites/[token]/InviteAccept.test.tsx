import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { mockFetch, sentBody } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import type { InvitePreview } from "@/lib/invite-types";
import type { InviteLookup } from "@/lib/invites";
import { InviteAccept } from "./InviteAccept";

const PATH = "/convites/tok-1";
const ADA = { name: "Ada", email: "ada@example.com" };

function preview(overrides: Partial<InvitePreview> = {}): InviteLookup {
  return {
    kind: "found",
    invite: { workspaceName: "Acme", role: "ADMIN", invitedByName: "Grace", state: "PENDING", expiresAt: "2026-12-08T12:00:00Z", ...overrides },
  };
}

function render(lookup: InviteLookup, user: typeof ADA | null = ADA) {
  return renderWithProviders(<InviteAccept token="tok-1" path={PATH} lookup={lookup} user={user} />);
}

afterEach(() => router.reset());

describe("InviteAccept", () => {
  it("shows the workspace, role and inviter, and sends a visitor to log in or sign up and back", () => {
    render(preview(), null);

    expect(screen.getByRole("heading", { name: "Join Acme" })).toBeInTheDocument();
    expect(screen.getByText("Grace invited you to collaborate on Acme in Prumo.")).toBeInTheDocument();
    expect(screen.getByText("Admin")).toBeInTheDocument();
    expect(screen.getByText("Dec 8, 2026")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Log in" })).toHaveAttribute("href", "/login?next=%2Fconvites%2Ftok-1");
    expect(screen.getByRole("link", { name: "Create an account" })).toHaveAttribute("href", "/register?next=%2Fconvites%2Ftok-1");
    expect(screen.queryByRole("button", { name: "Accept invite" })).not.toBeInTheDocument();
  });

  it("accepts and opens the workspace board", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/invites/accept", body: { workspaceId: "w9", role: "ADMIN", alreadyMember: false } }]);
    const { user } = render(preview());

    expect(screen.getByText("You are signed in as ada@example.com.")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Accept invite" }));

    await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/workspaces/w9/board"));
    expect(sentBody(fetch)).toEqual({ token: "tok-1" });
  });

  it("tells someone who already belonged and still opens the board", async () => {
    mockFetch([{ method: "POST", path: "/api/invites/accept", body: { workspaceId: "w9", role: "MEMBER", alreadyMember: true } }]);
    const { user } = render(preview());

    await user.click(screen.getByRole("button", { name: "Accept invite" }));

    expect(await screen.findByText("You were already a member of this workspace.")).toBeInTheDocument();
    expect(router.replace).toHaveBeenCalledWith("/workspaces/w9/board");
  });

  it.each([
    ["EXPIRED", "This invite has expired", "It was valid until Dec 8, 2026. Ask Grace for a new link."],
    ["REVOKED", "This invite was cancelled", "Grace revoked it. Ask for a new invite if you still need access to Acme."],
    ["ACCEPTED", "This invite was already used", "Each link works once. If it was you, open your workspaces; if not, ask Grace for a new link."],
  ] as const)("explains a %s invite without an accept button", (state, title, text) => {
    render(preview({ state }));

    expect(screen.getByRole("heading", { name: title })).toBeInTheDocument();
    expect(screen.getByText(text)).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Accept invite" })).not.toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Go to my workspaces" })).toHaveAttribute("href", "/");
  });

  it("explains an unknown link and offers the home page", () => {
    render({ kind: "notFound" }, null);

    expect(screen.getByRole("heading", { name: "Invite not found" })).toBeInTheDocument();
    expect(screen.getByText(/replaced by a new one/)).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Go to the home page" })).toHaveAttribute("href", "/");
  });

  it("says when the service is down", () => {
    render({ kind: "unavailable" }, null);

    expect(screen.getByRole("heading", { name: "Could not open the invite" })).toBeInTheDocument();
  });

  it("explains an invite for another e-mail and offers to switch accounts", async () => {
    const fetch = mockFetch([
      { method: "POST", path: "/api/invites/accept", status: 403, body: { code: "forbidden", reason: "EMAIL_MISMATCH" } },
      { method: "POST", path: "/api/auth/logout", body: { ok: true } },
    ]);
    const assign = vi.fn();
    vi.stubGlobal("location", { ...window.location, assign });
    const { user } = render(preview());

    await user.click(screen.getByRole("button", { name: "Accept invite" }));

    expect(await screen.findByRole("heading", { name: "This invite is for another e-mail" })).toBeInTheDocument();
    expect(screen.getByText(/You are signed in as ada@example.com\. Log in with the invited e-mail's account/)).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Log in with another account" }));

    await vi.waitFor(() => expect(assign).toHaveBeenCalledWith("/login?next=%2Fconvites%2Ftok-1"));
    expect(fetch.mock.calls.map(([url]) => String(url))).toContain("/api/auth/logout");
    vi.unstubAllGlobals();
  });

  it.each([
    ["EXPIRED", 409, "This invite has expired"],
    ["REVOKED", 409, "This invite was cancelled"],
    ["ALREADY_USED", 409, "This invite was already used"],
  ] as const)("switches to the %s message when the accept call says so", async (reason, status, title) => {
    mockFetch([{ method: "POST", path: "/api/invites/accept", status, body: { code: "conflict", reason } }]);
    const { user } = render(preview());

    await user.click(screen.getByRole("button", { name: "Accept invite" }));

    expect(await screen.findByRole("heading", { name: title })).toBeInTheDocument();
  });

  it("treats a 404 on accept as a link that no longer exists, and keeps other errors on the page", async () => {
    mockFetch([{ method: "POST", path: "/api/invites/accept", answers: [{ status: 502, body: { code: "unavailable" } }, { status: 404, body: { code: "notFound" } }] }]);
    const { user } = render(preview());

    await user.click(screen.getByRole("button", { name: "Accept invite" }));
    expect(await screen.findByText("The service is unavailable. Try again shortly.")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Accept invite" }));
    expect(await screen.findByRole("heading", { name: "Invite not found" })).toBeInTheDocument();
  });

  it("speaks Portuguese", () => {
    renderWithProviders(<InviteAccept token="tok-1" path={PATH} lookup={preview({ state: "EXPIRED" })} user={null} />, { locale: "pt" });

    expect(screen.getByRole("heading", { name: "Este convite expirou" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Ir para o início" })).toBeInTheDocument();
  });
});
