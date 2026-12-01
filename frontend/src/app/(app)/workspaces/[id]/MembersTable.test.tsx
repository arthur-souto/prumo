import { screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { mockFetch, requests } from "@/test/fetch";
import { member, repository } from "@/test/fixtures";
import { router } from "@/test/navigation";
import { renderWithProviders, ROLE_PERMISSIONS } from "@/test/render";
import { PERMISSION_DENIED_EVENT } from "@/lib/client";
import type { WorkspaceRole } from "@/lib/workspace-types";
import { MembersTable } from "./MembersTable";

const BASE = "/api/workspaces/w1/members";
const ana = member({ id: "u1", name: "Ana", role: "OWNER", email: "ana@example.com", joinedAt: "2026-11-02T10:00:00Z" });
const bob = member({ id: "u2", name: "Bob", role: "ADMIN", email: "bob@example.com", avatarUrl: "/api/v1/avatars/b" });
const zoe = member({ id: "u3", name: "Zoe", role: "MEMBER", email: "zoe@example.com" });
const ada = member({ id: "u4", name: "Ada", role: "MEMBER", email: "ada@example.com" });
const everyone = [zoe, bob, ana, ada];
const HISTORY = "/api/workspaces/w1/activity";
const promoted = {
  id: "h1",
  type: "MEMBER_ROLE_CHANGED",
  actorId: "u1",
  actorName: "Ana",
  actorAvatarUrl: null,
  targetUserId: "u2",
  targetName: "Bob",
  from: "MEMBER",
  to: "ADMIN",
  createdAt: "2026-11-30T15:00:00Z",
};

function render(userId: string, role: WorkspaceRole) {
  return renderWithProviders(<MembersTable workspaceId="w1" workspaceName="Prumo" userId={userId} role={role} />, {
    permissions: ROLE_PERMISSIONS[role],
  });
}

const rows = () => within(screen.getByRole("table")).getAllByRole("row").slice(1);
const row = (name: string) => rows().find((candidate) => within(candidate).queryByRole("rowheader", { name: new RegExp(name) }))!;

describe("MembersTable", () => {
  it("lists everyone by role with e-mail, role and join date, and marks the viewer", async () => {
    mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    render("u4", "MEMBER");

    expect(await screen.findByRole("heading", { name: "Members (4)" })).toBeInTheDocument();
    expect(rows().map((candidate) => within(candidate).getByRole("rowheader").textContent)).toEqual(
      ["Ana", "Bob", "Ada (you)", "Zoe"].map((name) => expect.stringContaining(name)),
    );
    expect(within(row("Ana")).getByRole("link", { name: "ana@example.com" })).toHaveAttribute("href", "mailto:ana@example.com");
    expect(within(row("Ana")).getByText("Owner")).toBeInTheDocument();
    expect(within(row("Ana")).getByText("Nov 2, 2026")).toHaveAttribute("dateTime", "2026-11-02T10:00:00Z");
    expect(within(row("Bob")).getByRole("img", { name: "Bob" })).toHaveAttribute("src", "/api/v1/avatars/b");
    expect(screen.getAllByText("(you)")).toHaveLength(1);
  });

  it("shows a loading state, then an error with a retry", async () => {
    mockFetch([{ method: "GET", path: BASE, answers: [{ status: 500, body: {} }, { body: [ana] }] }]);
    const { user } = render("u1", "OWNER");

    expect(screen.getByRole("status", { name: "Loading the members" })).toBeInTheDocument();
    expect(await screen.findByText("Could not load the members.")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Try again" }));

    expect(await screen.findByRole("heading", { name: "Members (1)" })).toBeInTheDocument();
  });

  it("hides every removal from a member", async () => {
    mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    render("u4", "MEMBER");
    await screen.findByRole("table");

    expect(screen.queryByRole("button", { name: /^Remove/ })).not.toBeInTheDocument();
    expect(screen.queryByRole("columnheader", { name: "Actions" })).not.toBeInTheDocument();
  });

  it("lets an admin remove others, but never the owner nor themselves", async () => {
    mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    render("u2", "ADMIN");
    await screen.findByRole("table");

    expect(within(row("Ana")).queryByRole("button")).not.toBeInTheDocument();
    expect(within(row("Bob")).queryByRole("button")).not.toBeInTheDocument();
    expect(within(row("Zoe")).getByRole("button", { name: "Remove Zoe" })).toBeInTheDocument();
    expect(within(row("Ada")).getByRole("button", { name: "Remove Ada" })).toBeInTheDocument();
  });

  it("removes after a confirmation that names the person and says what happens to their stories", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, answers: [{ body: everyone }, { body: [ana, bob, ada] }] },
      { method: "DELETE", path: `${BASE}/u3`, status: 204 },
    ]);
    const { user } = render("u1", "OWNER");
    await screen.findByRole("table");

    await user.click(screen.getByRole("button", { name: "Remove Zoe" }));
    const dialog = screen.getByRole("dialog", { name: "Remove Zoe?" });
    expect(dialog).toHaveTextContent("Their stories become unassigned");
    await user.click(within(dialog).getByRole("button", { name: "Cancel" }));
    expect(requests(fetch, "DELETE")).toHaveLength(0);

    await user.click(screen.getByRole("button", { name: "Remove Zoe" }));
    await user.click(within(screen.getByRole("dialog", { name: "Remove Zoe?" })).getByRole("button", { name: "Remove" }));

    await waitFor(() => expect(screen.queryByRole("rowheader", { name: /Zoe/ })).not.toBeInTheDocument());
    expect(screen.getByRole("heading", { name: "Members (3)" })).toBeInTheDocument();
    expect(screen.getAllByText("Zoe is no longer in the workspace").length).toBeGreaterThan(0);
    expect(router.refresh).toHaveBeenCalled();
  });

  it("warns that the repositories someone connected stop syncing when they go", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: everyone },
      {
        method: "GET",
        path: "/api/workspaces/w1/repositories",
        body: [repository({ id: "r1", connectedBy: "u3" }), repository({ id: "r2", connectedBy: "u3" }), repository({ id: "r3", connectedBy: "u2" })],
      },
    ]);
    const { user } = render("u2", "ADMIN");
    await screen.findByRole("table");

    await user.click(screen.getByRole("button", { name: "Remove Zoe" }));
    expect(await screen.findByRole("dialog", { name: "Remove Zoe?" })).toHaveTextContent(
      "Zoe connected 2 GitHub repositories: they stop syncing until an owner or admin uses their own token in Repositories.",
    );
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Cancel" }));

    await user.click(screen.getByRole("button", { name: "Remove Ada" }));
    expect(screen.getByRole("dialog", { name: "Remove Ada?" })).not.toHaveTextContent("GitHub");
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Cancel" }));

    await user.click(screen.getByRole("button", { name: "Leave workspace" }));
    expect(screen.getByRole("dialog", { name: "Leave Prumo?" })).toHaveTextContent("You connected 1 GitHub repository: it stops syncing");
  });

  it("shows the server's reason when a removal is refused", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "DELETE", path: `${BASE}/u2`, status: 409, body: { code: "conflict", reason: "LAST_ADMIN" } },
    ]);
    const { user } = render("u1", "OWNER");
    await screen.findByRole("table");

    await user.click(screen.getByRole("button", { name: "Remove Bob" }));
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Remove" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("The workspace needs at least one owner or admin");
  });

  it("falls back to the generic messages and reloads the list when a removal fails without a rule", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "DELETE", path: `${BASE}/u3`, status: 404, body: { code: "notFound" } },
    ]);
    const { user } = render("u2", "ADMIN");
    await screen.findByRole("table");

    await user.click(screen.getByRole("button", { name: "Remove Zoe" }));
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Remove" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("We could not find what you were looking for.");
    await waitFor(() => expect(requests(fetch, "GET", BASE)).toHaveLength(2));
    expect(router.refresh).not.toHaveBeenCalled();
  });

  it("lets a member leave after a confirmation and takes them to the workspace list", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "DELETE", path: `${BASE}/me`, status: 204 },
    ]);
    const { user } = render("u4", "MEMBER");
    await screen.findByRole("table");

    await user.click(screen.getByRole("button", { name: "Leave workspace" }));
    const dialog = screen.getByRole("dialog", { name: "Leave Prumo?" });
    await user.click(within(dialog).getByRole("button", { name: "Leave workspace" }));

    await waitFor(() => expect(router.push).toHaveBeenCalledWith("/"));
    expect(requests(fetch, "DELETE")).toHaveLength(1);
    expect(await screen.findByText("You left Prumo")).toBeInTheDocument();
  });

  it("explains to the owner why they cannot leave, and shows the server's reason if leaving is refused", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "DELETE", path: `${BASE}/me`, status: 409, body: { code: "conflict", reason: "LAST_ADMIN" } },
    ]);
    const owner = render("u1", "OWNER");
    await screen.findByRole("table");

    expect(screen.queryByRole("button", { name: "Leave workspace" })).not.toBeInTheDocument();
    expect(screen.getByText(/As the owner you cannot leave/)).toBeInTheDocument();
    owner.unmount();

    const { user } = render("u2", "ADMIN");
    await screen.findByRole("table");
    await user.click(screen.getByRole("button", { name: "Leave workspace" }));
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Leave workspace" }));

    expect(await screen.findByRole("alert")).toHaveTextContent("its last one cannot leave, be removed or lose the role");
    expect(router.push).not.toHaveBeenCalled();
  });

  it("shows every role as a plain badge to members and viewers, without a selector", async () => {
    mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    const memberView = render("u4", "MEMBER");
    await screen.findByRole("table");
    expect(screen.queryByRole("combobox")).not.toBeInTheDocument();
    expect(within(row("Bob")).getByText("Admin")).toBeInTheDocument();
    memberView.unmount();

    render("u4", "VIEWER");
    await screen.findByRole("table");
    expect(screen.queryByRole("combobox")).not.toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Leave workspace" })).toBeInTheDocument();
  });

  it("gives admins a role selector for everyone but the owner, without an owner option", async () => {
    mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    render("u2", "ADMIN");
    await screen.findByRole("table");

    expect(within(row("Ana")).queryByRole("combobox")).not.toBeInTheDocument();
    expect(within(row("Ana")).getByText(/The owner's role cannot change/)).toBeInTheDocument();
    const select = within(row("Zoe")).getByRole("combobox", { name: "Role of Zoe" });
    expect(select).toHaveValue("MEMBER");
    expect(within(select).getAllByRole("option").map((option) => option.textContent)).toEqual(["Admin", "Member", "Viewer"]);
    expect(within(row("Bob")).getByRole("combobox", { name: "Role of Bob" })).toHaveValue("ADMIN");
  });

  it("changes a role, announces it and refetches the permissions", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, answers: [{ body: everyone }, { body: [ana, bob, ada, { ...zoe, role: "VIEWER" }] }] },
      { method: "PUT", path: `${BASE}/u3/role`, body: { ...zoe, role: "VIEWER" } },
    ]);
    const { user } = render("u1", "OWNER");
    await screen.findByRole("table");

    await user.selectOptions(within(row("Zoe")).getByRole("combobox", { name: "Role of Zoe" }), "VIEWER");

    await waitFor(() => expect(requests(fetch, "PUT")).toHaveLength(1));
    expect(requests(fetch, "PUT")[0].body).toEqual({ role: "VIEWER" });
    await waitFor(() => expect(screen.getAllByText("Zoe is now Viewer").length).toBeGreaterThan(0));
    expect(screen.getAllByRole("status").some((status) => status.textContent === "Zoe is now Viewer")).toBe(true);
    expect(within(row("Zoe")).getByRole("combobox")).toHaveValue("VIEWER");
    expect(router.refresh).toHaveBeenCalled();
  });

  it("explains a refused role change and reloads the list", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "PUT", path: `${BASE}/u2/role`, status: 409, body: { code: "conflict", reason: "LAST_ADMIN" } },
    ]);
    const { user } = render("u1", "OWNER");
    await screen.findByRole("table");

    await user.selectOptions(within(row("Bob")).getByRole("combobox", { name: "Role of Bob" }), "MEMBER");

    expect(await screen.findByRole("alert")).toHaveTextContent("its last one cannot leave, be removed or lose the role");
    await waitFor(() => expect(requests(fetch, "GET", BASE)).toHaveLength(2));
    expect(within(row("Bob")).getByRole("combobox")).toHaveValue("ADMIN");
    expect(router.refresh).not.toHaveBeenCalled();
  });

  it("says the role no longer allows it and asks the shell to refetch when the server answers 403", async () => {
    mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "PUT", path: `${BASE}/u3/role`, status: 403, body: { code: "forbidden", reason: "PERMISSION_DENIED" } },
    ]);
    let denied = 0;
    const listener = () => (denied += 1);
    window.addEventListener(PERMISSION_DENIED_EVENT, listener);
    const { user } = render("u2", "ADMIN");
    await screen.findByRole("table");

    await user.selectOptions(within(row("Zoe")).getByRole("combobox", { name: "Role of Zoe" }), "ADMIN");

    expect(await screen.findByRole("alert")).toHaveTextContent("Your role in this workspace does not allow this.");
    expect(denied).toBe(1);
    window.removeEventListener(PERMISSION_DENIED_EVENT, listener);
  });

  it("shows admins the recent role changes, naming a removed account, and reloads them after a change", async () => {
    const fetch = mockFetch([
      { method: "GET", path: BASE, body: everyone },
      { method: "GET", path: HISTORY, answers: [{ body: [promoted, { ...promoted, id: "h2", actorId: null, actorName: null, targetName: null }] }, { body: [] }] },
      { method: "PUT", path: `${BASE}/u3/role`, body: { ...zoe, role: "VIEWER" } },
    ]);
    const { user } = render("u2", "ADMIN");

    const history = await screen.findByRole("region", { name: "Recent changes" });
    expect(await within(history).findByText("Ana changed the role of Bob from Member to Admin")).toBeInTheDocument();
    expect(within(history).getByText("A removed account changed the role of A removed account from Member to Admin")).toBeInTheDocument();

    await user.selectOptions(within(row("Zoe")).getByRole("combobox", { name: "Role of Zoe" }), "VIEWER");

    await waitFor(() => expect(requests(fetch, "GET", HISTORY)).toHaveLength(2));
    expect(await within(history).findByText("No role changes yet.")).toBeInTheDocument();
  });

  it("never asks members or viewers for the role history", async () => {
    const fetch = mockFetch([{ method: "GET", path: BASE, body: everyone }]);

    const memberView = render("u4", "MEMBER");
    await screen.findByRole("table");
    memberView.unmount();
    render("u4", "VIEWER");
    await screen.findByRole("table");

    expect(screen.queryByRole("region", { name: "Recent changes" })).not.toBeInTheDocument();
    expect(requests(fetch, "GET", HISTORY)).toHaveLength(0);
  });
});
