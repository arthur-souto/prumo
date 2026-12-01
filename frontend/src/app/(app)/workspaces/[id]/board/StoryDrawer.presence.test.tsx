import { screen } from "@testing-library/react";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { mockFetch } from "@/test/fetch";
import { COLUMNS, story } from "@/test/fixtures";
import { renderWithProviders, ROLE_PERMISSIONS } from "@/test/render";
import type { PresenceMember } from "@/lib/realtime/presence";
import { StoryDrawer } from "./StoryDrawer";

const setEditing = vi.fn();
let others: PresenceMember[] = [];

vi.mock("@/lib/realtime/presence", async (importOriginal) => ({
  ...(await importOriginal<typeof import("@/lib/realtime/presence")>()),
  usePresence: () => ({
    others,
    viewersOf: () => [],
    editorsOf: (storyKey: string, field: string) => others.filter((other) => other.editing.some((entry) => entry.storyKey === storyKey && entry.field === field)),
    setEditing,
  }),
}));

const STORY = "/api/workspaces/w1/stories/PRU-1";

function render(permissions: readonly string[] = ROLE_PERMISSIONS.OWNER) {
  mockFetch([
    { method: "GET", path: `${STORY}/subtasks`, body: [] },
    { method: "GET", path: `${STORY}/evidences`, body: [] },
    { method: "GET", path: `${STORY}/comments`, body: [] },
    { method: "GET", path: `${STORY}/activity`, body: [] },
  ]);
  return renderWithProviders(
    <StoryDrawer
      workspaceId="w1"
      story={story({ key: "PRU-1", title: "Reset password" })}
      columns={COLUMNS}
      members={[]}
      sprints={[]}
      repositories={[]}
      hasGithubToken={false}
      onChange={vi.fn()}
      onMoveToColumn={vi.fn().mockResolvedValue(true)}
      onRepositoriesChanged={vi.fn().mockResolvedValue(undefined)}
      onDeleted={vi.fn()}
      onClose={vi.fn()}
    />,
    { permissions: permissions as typeof ROLE_PERMISSIONS.OWNER },
  );
}

describe("StoryDrawer presence", () => {
  beforeEach(() => {
    setEditing.mockClear();
    others = [];
  });

  it("claims the description while typing in it, and lets go on blur and when the drawer closes", async () => {
    const { user, unmount } = render();
    const field = screen.getByRole("textbox", { name: "Description" });

    await user.click(field);
    await user.type(field, "x");
    expect(setEditing).toHaveBeenCalledWith("description");

    await user.tab();
    expect(setEditing).toHaveBeenLastCalledWith(null);

    setEditing.mockClear();
    unmount();
    expect(setEditing).toHaveBeenCalledWith(null);
  });

  it("says when someone else is editing the description", async () => {
    others = [{ userId: "u-ana", name: "Ana", avatarUrl: null, viewing: ["PRU-1"], editing: [{ storyKey: "PRU-1", field: "description" }] }];

    render();

    expect(await screen.findByText("Ana is editing the description")).toBeInTheDocument();
  });

  it("does not claim anything for someone who can only read", async () => {
    const { user } = render(ROLE_PERMISSIONS.VIEWER);

    await user.click(screen.getByRole("textbox", { name: "Title" }));

    expect(setEditing).not.toHaveBeenCalledWith("description");
    expect(setEditing).not.toHaveBeenCalledWith("title");
  });
});
