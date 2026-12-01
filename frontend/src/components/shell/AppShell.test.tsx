import { act, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { PERMISSION_DENIED_EVENT } from "@/lib/client";
import { useCan } from "@/lib/permissions-context";
import { mockFetch } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders, ROLE_PERMISSIONS } from "@/test/render";
import type { WorkspaceRole } from "@/lib/workspace-types";
import { AppShell } from "./AppShell";

const user = { name: "Ana", email: "ana@example.com" };

function CanEdit() {
  return <p>{useCan()("EDIT_STORIES") ? "can edit" : "cannot edit"}</p>;
}

function render(role: WorkspaceRole, locale: "en" | "pt" = "en") {
  mockFetch([]);
  router.at("/workspaces/w1/board");

  return renderWithProviders(
    <AppShell user={user} workspaces={[{ id: "w1", name: "Prumo", role, permissions: [...ROLE_PERMISSIONS[role]] }]}>
      <CanEdit />
    </AppShell>,
    // the shell provides the workspace's permissions itself; none come from outside
    { locale, permissions: [] },
  );
}

describe("AppShell", () => {
  it("shows the localized role next to the account menu", () => {
    const english = render("VIEWER");
    expect(screen.getByTitle("Your role in this workspace")).toHaveTextContent("Your role here: Viewer");
    english.unmount();

    render("ADMIN", "pt");
    expect(screen.getByTitle("Seu papel neste workspace")).toHaveTextContent("Admin");
  });

  it("hands the workspace's permissions to the page and hides create from a viewer", () => {
    const viewer = render("VIEWER");
    expect(screen.getByText("cannot edit")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Create" })).not.toBeInTheDocument();
    viewer.unmount();

    render("MEMBER");
    expect(screen.getByText("can edit")).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Create" })).toBeInTheDocument();
  });

  it("offers create outside a workspace, where it creates a workspace", () => {
    mockFetch([]);
    router.at("/");
    renderWithProviders(<AppShell user={user} workspaces={[]}>{null}</AppShell>);

    expect(screen.getByRole("button", { name: "Create" })).toBeInTheDocument();
    expect(screen.queryByTitle("Your role in this workspace")).not.toBeInTheDocument();
  });

  it("refetches the workspace when the server says the role no longer allows an action", () => {
    render("MEMBER");

    act(() => {
      window.dispatchEvent(new Event(PERMISSION_DENIED_EVENT));
    });

    expect(router.refresh).toHaveBeenCalledTimes(1);
  });

  it("has a Members entry in the sidebar, marked as the current page on the members page", () => {
    mockFetch([]);
    router.at("/workspaces/w1/members");
    renderWithProviders(
      <AppShell user={user} workspaces={[{ id: "w1", name: "Prumo", role: "VIEWER", permissions: [...ROLE_PERMISSIONS.VIEWER] }]}>
        {null}
      </AppShell>,
    );

    const members = screen.getByRole("link", { name: "Members" });
    expect(members).toHaveAttribute("href", "/workspaces/w1/members");
    expect(members).toHaveAttribute("aria-current", "page");
    expect(screen.getByRole("link", { name: "Settings" })).not.toHaveAttribute("aria-current");
    expect(screen.getByRole("navigation", { name: /breadcrumb/i })).toHaveTextContent("Members");
  });
});

