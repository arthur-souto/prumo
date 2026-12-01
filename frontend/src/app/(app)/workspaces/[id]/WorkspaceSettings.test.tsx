import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it } from "vitest";
import { mockFetch } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { WorkspaceSettings } from "./WorkspaceSettings";

afterEach(() => router.reset());

describe("WorkspaceSettings picture", () => {
  it("lets owners and admins upload the workspace picture", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/workspaces/w1/avatar", body: { avatarUrl: "/api/v1/avatars/x" } }]);
    const { user } = renderWithProviders(<WorkspaceSettings id="w1" name="Acme" description={null} avatarUrl={null} canEdit canDelete={false} />);

    await user.upload(screen.getByLabelText("Workspace picture"), new File([new Uint8Array(4)], "logo.png", { type: "image/png" }));

    expect(await screen.findByText("Picture saved")).toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(1);
    expect(router.refresh).toHaveBeenCalled();
  });

  it("removes the current picture", async () => {
    mockFetch([{ method: "DELETE", path: "/api/workspaces/w1/avatar", body: { avatarUrl: null } }]);
    const { user } = renderWithProviders(<WorkspaceSettings id="w1" name="Acme" description={null} avatarUrl="/api/v1/avatars/x" canEdit canDelete={false} />);

    await user.click(screen.getByRole("button", { name: "Remove" }));

    expect(await screen.findByText("Picture removed")).toBeInTheDocument();
  });

  it("shows nothing to a member", () => {
    renderWithProviders(<WorkspaceSettings id="w1" name="Acme" description={null} avatarUrl={null} canEdit={false} canDelete={false} />);

    expect(screen.queryByLabelText("Workspace picture")).not.toBeInTheDocument();
  });
});
