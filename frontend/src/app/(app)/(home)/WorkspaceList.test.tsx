import { fireEvent, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { createTranslator, messagesFor } from "@/i18n/core";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { CreateWorkspaceProvider } from "./CreateWorkspace";
import type { WorkspaceRow } from "./WorkspaceCard";
import { WorkspaceList } from "./WorkspaceList";

vi.mock("@/i18n/server", () => ({ getT: async () => ({ locale: "en", t: createTranslator(messagesFor("en")) }) }));

const { HomeHero } = await import("./HomeHero");

const workspace: WorkspaceRow = {
  id: "w1",
  name: "Acme",
  slug: "acme",
  description: null,
  avatarUrl: null,
  role: "OWNER",
  permissions: [],
  memberCount: 6,
  createdAt: "2026-12-01T00:00:00Z",
  createdLabel: "Dec 1, 2026",
  progress: { total: 4, done: 3 },
  members: ["a", "b", "c", "d", "e", "f"].map((id) => ({ id, name: id, avatarUrl: null })),
};

function renderList() {
  return renderWithProviders(
    <CreateWorkspaceProvider>
      <WorkspaceList workspaces={[workspace]} />
    </CreateWorkspaceProvider>,
  );
}

describe("home", () => {
  it("greets the user and summarises the stories", async () => {
    renderWithProviders(await HomeHero({ userName: "Ana Souza", stories: { total: 16, done: 12 } }));

    expect(screen.getByRole("heading", { name: "Hello, Ana" })).toBeInTheDocument();
    expect(screen.getByText("12 of 16 stories done · 4 open")).toBeInTheDocument();
  });

  it("shows progress and members on each card", () => {
    renderList();

    expect(screen.getByRole("img", { name: "6 members" })).toHaveTextContent("+2");
    expect(screen.getByText("75%")).toBeInTheDocument();
  });

  it("shows the search illustration when nothing matches", () => {
    const { container } = renderList();

    fireEvent.change(screen.getByRole("searchbox"), { target: { value: "zzz" } });

    expect(container.querySelector("img[src*='empty-search.svg']")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Create new workspace" })).not.toBeInTheDocument();
  });

  it("opens the creation dialog from the dashed card", async () => {
    const { user } = renderList();

    await user.click(screen.getByRole("button", { name: "Create new workspace" }));

    expect(screen.getByRole("dialog")).toBeInTheDocument();
  });

  it("keeps the search term and the create flag coming from the URL", () => {
    router.at("/?q=zzz&create=1");

    renderList();

    expect(screen.getByRole("searchbox", { hidden: true })).toHaveValue("zzz");
    expect(screen.getByRole("dialog")).toBeInTheDocument();
    expect(router.replace).toHaveBeenCalledWith("/");
  });
});
