import { screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { mockFetch, sentBody } from "@/test/fetch";
import { renderWithProviders } from "@/test/render";
import type { Invite } from "@/lib/invite-types";
import { MemberInvites } from "./MemberInvites";

const BASE = "/api/workspaces/w1/members/invites";

function invite(overrides: Partial<Invite> = {}): Invite {
  return {
    id: "i1",
    email: "ada@example.com",
    role: "MEMBER",
    state: "PENDING",
    invitedById: "u1",
    invitedByName: "Owner",
    createdAt: "2026-12-01T12:00:00Z",
    expiresAt: "2026-12-08T12:00:00Z",
    ...overrides,
  };
}

function render() {
  return renderWithProviders(<MemberInvites workspaceId="w1" />);
}

describe("MemberInvites", () => {
  it("lists the pending invites with role, inviter and expiry", async () => {
    mockFetch([{ method: "GET", path: BASE, body: [invite(), invite({ id: "i2", email: null, role: "ADMIN", state: "EXPIRED", invitedByName: null })] }]);

    render();

    const rows = await screen.findAllByRole("listitem");
    expect(rows).toHaveLength(2);
    expect(within(rows[0]).getByText("ada@example.com")).toBeInTheDocument();
    expect(within(rows[0]).getByText("Member")).toBeInTheDocument();
    expect(within(rows[0]).getByText("Invited by Owner")).toBeInTheDocument();
    expect(within(rows[0]).getByText("Expires on Dec 8, 2026")).toBeInTheDocument();
    expect(within(rows[1]).getByText("Anyone with the link")).toBeInTheDocument();
    expect(within(rows[1]).getByText("Expired")).toBeInTheDocument();
    expect(within(rows[1]).getByText("Invited by a removed account")).toBeInTheDocument();
    expect(within(rows[1]).getByText("Expired on Dec 8, 2026")).toBeInTheDocument();
  });

  it("shows the loading, empty and error states", async () => {
    mockFetch([{ method: "GET", path: BASE, answers: [{ status: 502, body: { code: "unavailable" } }, { body: [] }] }]);
    const { user } = render();

    expect(screen.getByText("Loading invites…")).toBeInTheDocument();
    expect(await screen.findByText("Could not load the invites.")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByText("No pending invites.")).toBeInTheDocument();
  });

  it("creates an invite and shows its link once, with a copy button", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: [] },
      { method: "POST", path: BASE, status: 201, body: { invite: invite({ role: "ADMIN" }), token: "tok-123" } },
    ]);
    const { user } = render();
    await screen.findByText("No pending invites.");

    await user.type(screen.getByLabelText("E-mail (optional)"), "  ada@example.com ");
    await user.selectOptions(screen.getByLabelText("Role"), "ADMIN");
    await user.click(screen.getByRole("button", { name: "Generate link" }));

    const link = await screen.findByLabelText("Invite link");
    expect(link).toHaveValue("http://localhost:3000/convites/tok-123");
    expect(link).toHaveFocus();
    expect(sentBody(fetch, 1)).toEqual({ email: "ada@example.com", role: "ADMIN" });
    expect(screen.getByText("This link is shown only now. Copy it and send it to the person: it works once, until Dec 8, 2026.")).toBeInTheDocument();
    expect(screen.getByLabelText("E-mail (optional)")).toHaveValue("");
    expect(screen.getAllByRole("listitem")).toHaveLength(1);

    await user.click(screen.getByRole("button", { name: "Copy" }));

    expect(await navigator.clipboard.readText()).toBe("http://localhost:3000/convites/tok-123");
    expect(screen.getByRole("status")).toHaveTextContent("Link copied");
  });

  it("sends no e-mail when the field is empty", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: [] },
      { method: "POST", path: BASE, status: 201, body: { invite: invite({ email: null }), token: "tok" } },
    ]);
    const { user } = render();
    await screen.findByText("No pending invites.");

    await user.click(screen.getByRole("button", { name: "Generate link" }));

    await screen.findByLabelText("Invite link");
    expect(sentBody(fetch, 1)).toEqual({ email: null, role: "MEMBER" });
  });

  it("says when the copy fails so the link can be copied by hand", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: [] },
      { method: "POST", path: BASE, status: 201, body: { invite: invite(), token: "tok" } },
    ]);
    const { user } = render();
    await screen.findByText("No pending invites.");
    await user.click(screen.getByRole("button", { name: "Generate link" }));
    await screen.findByLabelText("Invite link");
    vi.spyOn(navigator.clipboard, "writeText").mockRejectedValueOnce(new Error("denied"));

    await user.click(screen.getByRole("button", { name: "Copy" }));

    expect(await screen.findByText("Could not copy. Select the link and copy it by hand.")).toBeInTheDocument();
  });

  it("explains a duplicate e-mail and an invalid field", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: [] },
      {
        method: "POST",
        path: BASE,
        answers: [
          { status: 409, body: { code: "conflict", fields: {} } },
          { status: 400, body: { code: "fixFields", fields: { email: "must be a well-formed email address" } } },
        ],
      },
    ]);
    const { user } = render();
    await screen.findByText("No pending invites.");

    await user.type(screen.getByLabelText("E-mail (optional)"), "member@example.com");
    await user.click(screen.getByRole("button", { name: "Generate link" }));

    expect(await screen.findByText("This e-mail already belongs to a member or already has a pending invite.")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Generate link" }));

    expect(await screen.findByText("must be a well-formed email address")).toBeInTheDocument();
    expect(screen.queryByLabelText("Invite link")).not.toBeInTheDocument();
  });

  it("generates a new link for an invite and shows it", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: [invite({ state: "EXPIRED" })] },
      { method: "POST", path: `${BASE}/i1/reissue`, body: { invite: invite({ expiresAt: "2026-12-20T12:00:00Z" }), token: "fresh" } },
    ]);
    const { user } = render();

    await user.click(await screen.findByRole("button", { name: "Generate a new link for ada@example.com" }));

    expect(await screen.findByLabelText("Invite link")).toHaveValue("http://localhost:3000/convites/fresh");
    expect(screen.getByText("Expires on Dec 20, 2026")).toBeInTheDocument();
    expect(screen.queryByText("Expired")).not.toBeInTheDocument();
  });

  it("revokes only after confirmation", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: [invite()] },
      { method: "DELETE", path: `${BASE}/i1`, status: 204 },
    ]);
    const { user } = render();

    await user.click(await screen.findByRole("button", { name: "Revoke the invite for ada@example.com" }));
    const dialog = await screen.findByRole("dialog", { name: "Revoke this invite?" });
    expect(within(dialog).getByText("The link for ada@example.com stops working. This cannot be undone.")).toBeInTheDocument();

    await user.click(within(dialog).getByRole("button", { name: "Cancel" }));
    expect(fetch.mock.calls.filter(([, init]) => init?.method === "DELETE")).toHaveLength(0);

    await user.click(screen.getByRole("button", { name: "Revoke the invite for ada@example.com" }));
    await user.click(within(await screen.findByRole("dialog")).getByRole("button", { name: "Revoke" }));

    expect(await screen.findByText("No pending invites.")).toBeInTheDocument();
    expect(await screen.findByText("Invite revoked")).toBeInTheDocument();
  });

  it("reloads when an invite was closed elsewhere", async () => {
    mockFetch([
      { method: "GET", path: BASE, answers: [{ body: [invite()] }, { body: [] }] },
      { method: "POST", path: `${BASE}/i1/reissue`, status: 409, body: { code: "conflict" } },
    ]);
    const { user } = render();

    await user.click(await screen.findByRole("button", { name: "Generate a new link for ada@example.com" }));

    expect(await screen.findByText("This invite was already accepted or revoked.")).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText("No pending invites.")).toBeInTheDocument());
  });

  it("offers the viewer role, and never the owner", async () => {
    mockFetch([{ method: "GET", path: BASE, body: [] }]);
    render();

    const select = await screen.findByRole("combobox", { name: "Role" });
    expect(within(select).getAllByRole("option").map((option) => option.getAttribute("value"))).toEqual(["MEMBER", "ADMIN", "VIEWER"]);
  });
});
