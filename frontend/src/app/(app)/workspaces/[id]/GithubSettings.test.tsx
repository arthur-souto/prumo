import { screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { mockFetch, requests } from "@/test/fetch";
import { repository } from "@/test/fixtures";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import type { Repository } from "@/lib/board-types";
import { GithubSettings } from "./GithubSettings";

const CONNECTOR = "/api/workspaces/w1/repositories/repo-1/connector";
const connected = { connected: true, login: "ana", connectedAt: "2026-11-01T10:00:00Z" };
const orphan = repository({ connectedBy: "gone", lastSyncError: "CONNECTOR_LEFT" });

function render(repositories: Repository[], { canEdit = true, token = true, userId = "u1" } = {}) {
  return renderWithProviders(
    <GithubSettings
      workspaceId="w1"
      userId={userId}
      canEdit={canEdit}
      connection={token ? connected : { connected: false, login: null, connectedAt: null }}
      repositories={repositories}
    />,
  );
}

const takeOver = () => screen.queryByRole("button", { name: "Sync arthur/prumo with my token" });

describe("GithubSettings", () => {
  it("lets an admin sync a repository whose connector left with their own token, keeping it connected", async () => {
    const fetch = mockFetch([{ method: "PUT", path: CONNECTOR, body: { ...orphan, connectedBy: "u1", lastSyncError: null } }]);
    const { user } = render([orphan]);

    expect(screen.getByText(/Whoever connected this repository is no longer in the workspace/)).toBeInTheDocument();
    await user.click(takeOver()!);

    expect(requests(fetch, "PUT", CONNECTOR)).toHaveLength(1);
    expect(router.refresh).toHaveBeenCalled();
  });

  it("shows GitHub's reason when the admin's token cannot reach the repository", async () => {
    mockFetch([{ method: "PUT", path: CONNECTOR, status: 404, body: { code: "notFound", reason: "NOT_FOUND" } }]);
    const { user } = render([orphan]);

    await user.click(takeOver()!);

    expect(await screen.findByRole("alert")).toHaveTextContent("GitHub could not find that repository or branch.");
    expect(router.refresh).not.toHaveBeenCalled();
  });

  it("offers the switch only to admins with a token, on a repository that is not theirs and fails because of its token", () => {
    const { unmount } = render([orphan], { canEdit: false });
    expect(takeOver()).not.toBeInTheDocument();
    unmount();

    const noToken = render([orphan], { token: false });
    expect(takeOver()).not.toBeInTheDocument();
    noToken.unmount();

    const mine = render([repository({ connectedBy: "u1", lastSyncError: "INVALID_TOKEN" })]);
    expect(takeOver()).not.toBeInTheDocument();
    mine.unmount();

    const rateLimited = render([repository({ connectedBy: "gone", lastSyncError: "RATE_LIMITED" })]);
    expect(takeOver()).not.toBeInTheDocument();
    rateLimited.unmount();

    render([repository({ connectedBy: "bob", lastSyncError: "MISSING_TOKEN" })]);
    expect(within(screen.getByRole("listitem")).getByRole("button", { name: "Sync arthur/prumo with my token" })).toBeInTheDocument();
  });

  it("asks before disconnecting, saying the pull request links go away", async () => {
    const path = "/api/workspaces/w1/repositories/repo-1";
    const fetch = mockFetch([{ method: "DELETE", path, status: 204 }]);
    const { user } = render([repository({ connectedBy: "u1" })]);

    await user.click(screen.getByRole("button", { name: "Disconnect arthur/prumo" }));
    const dialog = screen.getByRole("dialog", { name: "Disconnect arthur/prumo?" });
    expect(dialog).toHaveTextContent("unlinked from every story and subtask");
    await user.click(within(dialog).getByRole("button", { name: "Cancel" }));
    expect(requests(fetch, "DELETE")).toHaveLength(0);

    await user.click(screen.getByRole("button", { name: "Disconnect arthur/prumo" }));
    await user.click(within(screen.getByRole("dialog")).getByRole("button", { name: "Disconnect" }));

    await waitFor(() => expect(requests(fetch, "DELETE", path)).toHaveLength(1));
    expect(router.refresh).toHaveBeenCalled();
    await waitFor(() => expect(screen.queryByRole("dialog")).not.toBeInTheDocument());
  });

  it("offers the switch for a repository whose connector's account was deleted", () => {
    render([repository({ connectedBy: null, lastSyncError: "CONNECTOR_LEFT" })]);

    expect(takeOver()).toBeInTheDocument();
  });
});
