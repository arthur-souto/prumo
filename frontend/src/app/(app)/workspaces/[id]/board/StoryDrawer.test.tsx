import { screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { mockFetch, requests } from "@/test/fetch";
import { COLUMNS, member, repository, sprint, story, subtask } from "@/test/fixtures";
import { renderWithProviders, ROLE_PERMISSIONS } from "@/test/render";
import type { Permission } from "@/lib/permissions";
import type { Story } from "@/lib/board-types";
import { StoryDrawer } from "./StoryDrawer";

const STORY = "/api/workspaces/w1/stories/PRU-1";
const ana = member({ name: "Ana" });
const active = sprint({ name: "Sprint 7", state: "ACTIVE" });
const closed = sprint({ name: "Sprint 6", state: "CLOSED" });

/** What the drawer loads on its own when it opens. */
const sections = [
  { method: "GET", path: `${STORY}/subtasks`, body: [] },
  { method: "GET", path: `${STORY}/evidences`, body: [] },
  { method: "GET", path: `${STORY}/comments`, body: [] },
  { method: "GET", path: `${STORY}/activity`, body: [] },
];

function render(
  overrides: Partial<Story> = {},
  props: Partial<Parameters<typeof StoryDrawer>[0]> = {},
  permissions: readonly Permission[] = ROLE_PERMISSIONS.OWNER,
) {
  const current = story({ key: "PRU-1", title: "Reset password", priority: "MEDIUM", labels: ["api"], storyPoints: 3, ...overrides });
  const handlers = {
    onChange: vi.fn(),
    onMoveToColumn: vi.fn().mockResolvedValue(true),
    onRepositoriesChanged: vi.fn().mockResolvedValue(undefined),
    onDeleted: vi.fn(),
    onClose: vi.fn(),
  };
  const element = (shown: Story) => (
    <StoryDrawer
      workspaceId="w1"
      story={shown}
      columns={COLUMNS}
      members={[ana]}
      sprints={[active, closed]}
      repositories={[]}
      hasGithubToken={false}
      {...handlers}
      {...props}
    />
  );
  const view = renderWithProviders(element(current), { permissions });

  return { ...view, ...handlers, current, element };
}

const titleField = () => screen.getByRole("textbox", { name: "Title" });
// the header X and the footer button both ask to close; the footer one is used here
const closeButton = () => screen.getAllByRole("button", { name: "Close" }).at(-1)!;

describe("StoryDrawer", () => {
  it("saves only after a change and sends the edited fields in the API's shape", async () => {
    const fetch = mockFetch([...sections, { method: "PUT", path: STORY, body: story({ key: "PRU-1", title: "Reset the password" }) }]);
    const { user, onChange } = render();
    const save = screen.getByRole("button", { name: "Save changes" });
    expect(save).toBeDisabled();

    await user.clear(titleField());
    await user.type(titleField(), "Reset the password");
    await user.clear(screen.getByRole("spinbutton"));
    await user.type(screen.getByRole("spinbutton"), "5");
    await user.clear(screen.getByPlaceholderText("Separate with commas"));
    await user.type(screen.getByPlaceholderText("Separate with commas"), "api, , auth ");
    await user.type(screen.getByPlaceholderText("Add a criterion"), "Email arrives{Enter}");
    expect(screen.getByText("Unsaved changes")).toBeInTheDocument();
    await user.click(save);

    expect(await screen.findByText("Changes saved")).toBeInTheDocument();
    expect(requests(fetch, "PUT")[0].body).toEqual({
      title: "Reset the password",
      description: "",
      priority: "MEDIUM",
      storyPoints: 5,
      labels: ["api", "auth"],
      acceptanceCriteria: [{ id: null, text: "Email arrives", done: false }],
      version: 0,
      base: {
        title: "Reset password",
        description: "",
        priority: "MEDIUM",
        storyPoints: 3,
        labels: ["api"],
        acceptanceCriteria: [],
      },
    });
    expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ title: "Reset the password" }));
  });

  it("sends the version it was opened at, and a 409 keeps everything typed until the person loads the latest", async () => {
    const theirs = story({ key: "PRU-1", title: "Theirs", description: "their text", version: 5, labels: ["api"], storyPoints: 3 });
    const fetch = mockFetch([
      ...sections,
      {
        method: "PUT",
        path: STORY,
        status: 409,
        body: { code: "conflict", reason: "STORY_VERSION_CONFLICT", fields: {}, conflict: { currentVersion: 5, current: theirs, conflicts: [] } },
      },
    ]);
    const { user, onChange } = render({ version: 3, description: "original" });

    await user.clear(titleField());
    await user.type(titleField(), "My title");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    expect(await screen.findByText(/Someone saved this story while you were editing/)).toBeInTheDocument();
    expect(requests(fetch, "PUT")[0].body.version).toBe(3);
    expect(titleField()).toHaveValue("My title");
    expect(onChange).not.toHaveBeenCalled();

    await user.click(screen.getByRole("button", { name: "Load the latest version" }));

    expect(titleField()).toHaveValue("Theirs");
    expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ version: 5 }));
    expect(screen.queryByText(/Someone saved this story/)).not.toBeInTheDocument();
  });

  it("follows another person's change to a field it did not touch, and tells the person", async () => {
    const fetch = mockFetch([...sections, { method: "PUT", path: STORY, body: story({ key: "PRU-1", version: 9 }) }]);
    const first = story({ key: "PRU-1", title: "Reset password", priority: "MEDIUM", labels: ["api"], storyPoints: 3, version: 3 });
    const { user, rerender, element } = render({ version: 3 });
    const again = (next: Story) => rerender(element(next));

    again({ ...first, version: 4, columnId: "doing" });
    await user.clear(titleField());
    await user.type(titleField(), "Mine");
    again({ ...first, priority: "HIGH", version: 5 });

    expect(await screen.findByText(/Someone else changed Priority/)).toBeInTheDocument();
    expect(screen.getByRole("combobox", { name: "Priority" })).toHaveValue("HIGH");
    expect(titleField()).toHaveValue("Mine");
    await user.click(screen.getByRole("button", { name: "Save changes" }));
    await waitFor(() => expect(requests(fetch, "PUT")).toHaveLength(1));
    expect(requests(fetch, "PUT")[0].body).toMatchObject({ version: 5, title: "Mine", priority: "HIGH", base: { title: "Reset password", priority: "HIGH" } });
  });

  it("keeps the old version while both changed the same field, so the server decides", async () => {
    const fetch = mockFetch([...sections, { method: "PUT", path: STORY, body: story({ key: "PRU-1", version: 9 }) }]);
    const first = story({ key: "PRU-1", title: "Reset password", priority: "MEDIUM", labels: ["api"], storyPoints: 3, version: 3 });
    const { user, rerender, element } = render({ version: 3 });

    await user.clear(titleField());
    await user.type(titleField(), "Mine");
    rerender(element({ ...first, title: "Theirs", version: 6 }));
    expect(titleField()).toHaveValue("Mine");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() => expect(requests(fetch, "PUT")).toHaveLength(1));
    expect(requests(fetch, "PUT")[0].body).toMatchObject({ version: 3, title: "Mine", base: { title: "Reset password" } });
  });

  it("asks which value stays when both changed the same field, keeps the typing if closed, and saves the choice", async () => {
    const theirs = story({ key: "PRU-1", title: "Theirs", description: "line one\ntheir line", version: 5, labels: ["api"], storyPoints: 3, priority: "MEDIUM" });
    const refused = {
      status: 409,
      body: {
        code: "conflict",
        reason: "STORY_VERSION_CONFLICT",
        fields: {},
        conflict: { currentVersion: 5, current: theirs, conflicts: [{ field: "title", base: "Reset password", current: "Theirs", mine: "Mine" }] },
      },
    };
    const fetch = mockFetch([
      ...sections,
      {
        method: "PUT",
        path: STORY,
        answers: [
          refused,
          refused,
          { body: story({ key: "PRU-1", title: "Mine", version: 6 }) },
        ],
      },
    ]);
    const { user } = render({ version: 3 });

    await user.clear(titleField());
    await user.type(titleField(), "Mine");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    const dialog = await screen.findByRole("dialog", { name: "Someone changed the same fields" });
    expect(within(dialog).getByRole("group", { name: "Title" })).toBeInTheDocument();
    expect(within(dialog).getByRole("button", { name: "Apply and save" })).toBeDisabled();

    await user.click(within(dialog).getByRole("button", { name: "Back to the form" }));
    expect(titleField()).toHaveValue("Mine");

    await user.click(screen.getByRole("button", { name: "Save changes" }));
    const again = await screen.findByRole("dialog", { name: "Someone changed the same fields" });
    await user.click(within(again).getByRole("radio", { name: /^Mine/ }));
    await user.click(within(again).getByRole("button", { name: "Apply and save" }));

    await waitFor(() => expect(requests(fetch, "PUT")).toHaveLength(3));
    expect(requests(fetch, "PUT")[2].body).toMatchObject({ title: "Mine", version: 5, base: { title: "Theirs", description: "line one\ntheir line" } });
    expect(await screen.findByText("Changes saved")).toBeInTheDocument();
  });

  it("clearing the points sends null, not zero", async () => {
    const fetch = mockFetch([...sections, { method: "PUT", path: STORY, body: story({ key: "PRU-1" }) }]);
    const { user } = render();

    await user.clear(screen.getByRole("spinbutton"));
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    await waitFor(() => expect(requests(fetch, "PUT")).toHaveLength(1));
    expect(requests(fetch, "PUT")[0].body.storyPoints).toBeNull();
  });

  it("lets the browser refuse points above the limit before asking the API", async () => {
    const fetch = mockFetch(sections);
    const { user } = render();

    await user.type(screen.getByRole("spinbutton"), "0000");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    expect(screen.getByRole("spinbutton")).toBeInvalid();
    expect(requests(fetch, "PUT")).toHaveLength(0);
  });

  it("shows the field errors the API returns next to each field", async () => {
    mockFetch([...sections, { method: "PUT", path: STORY, status: 400, body: { code: "invalid", fields: { labels: "at most 20 labels" } } }]);
    const { user } = render();

    await user.type(screen.getByPlaceholderText("Separate with commas"), ", more");
    await user.click(screen.getByRole("button", { name: "Save changes" }));

    expect(await screen.findByText("at most 20 labels")).toBeInTheDocument();
    expect(screen.getByPlaceholderText("Separate with commas")).toHaveAttribute("aria-invalid", "true");
    // a field error replaces the generic banner
    expect(screen.queryByText("Check the fields and try again.")).not.toBeInTheDocument();
  });

  it("asks before throwing away unsaved changes", async () => {
    mockFetch(sections);
    const { user, onClose } = render();

    await user.type(titleField(), "!");
    await user.click(closeButton());
    const confirm = screen.getByRole("dialog", { name: "Discard your changes?" });
    await user.click(within(confirm).getByRole("button", { name: "Keep editing" }));
    expect(onClose).not.toHaveBeenCalled();
    expect(titleField()).toHaveValue("Reset password!");

    await user.click(closeButton());
    await user.click(within(screen.getByRole("dialog", { name: "Discard your changes?" })).getByRole("button", { name: "Discard" }));
    expect(onClose).toHaveBeenCalledOnce();
  });

  it("closes right away when nothing changed", async () => {
    mockFetch(sections);
    const { user, onClose } = render();

    await user.click(closeButton());

    expect(onClose).toHaveBeenCalledOnce();
    expect(screen.queryByRole("dialog", { name: "Discard your changes?" })).not.toBeInTheDocument();
  });

  it("moves the story with the status buttons and confirms where it went", async () => {
    mockFetch(sections);
    const { user, onMoveToColumn, current } = render({ columnId: "todo" });
    const status = screen.getByRole("group", { name: "Status" });
    expect(within(status).getByRole("button", { name: "To Do" })).toHaveAttribute("aria-pressed", "true");

    await user.click(within(status).getByRole("button", { name: "To Do" }));
    expect(onMoveToColumn).not.toHaveBeenCalled();
    await user.click(within(status).getByRole("button", { name: "In Review" }));

    expect(onMoveToColumn).toHaveBeenCalledWith(current, "review");
    expect(await screen.findByText("Moved to In Review")).toBeInTheDocument();
  });

  it("assigns and plans right away, and closed sprints cannot be picked", async () => {
    const fetch = mockFetch([
      ...sections,
      { method: "PUT", path: `${STORY}/assignee`, body: story({ key: "PRU-1", assigneeId: ana.id }) },
      { method: "PUT", path: `${STORY}/sprint`, body: story({ key: "PRU-1", sprintId: active.id }) },
    ]);
    const { user, onChange } = render();

    await user.selectOptions(screen.getByRole("combobox", { name: "Assignee" }), "Ana");
    await user.selectOptions(screen.getByRole("combobox", { name: "Sprint" }), "Sprint 7 · Active");

    await waitFor(() => expect(onChange).toHaveBeenCalledTimes(2));
    expect(requests(fetch, "PUT").map((call) => call.body)).toEqual([{ assigneeId: ana.id }, { sprintId: active.id }]);
    expect(screen.queryByRole("option", { name: "Sprint 6" })).not.toBeInTheDocument();
  });

  it("deletes from the menu after a confirmation", async () => {
    const fetch = mockFetch([...sections, { method: "DELETE", path: STORY, status: 204 }]);
    const { user, onDeleted } = render();

    await user.click(screen.getByRole("button", { name: "More actions" }));
    await user.click(await screen.findByRole("menuitem", { name: "Delete story" }));
    await user.click(within(screen.getByRole("dialog", { name: "Delete PRU-1?" })).getByRole("button", { name: "Delete story" }));

    await waitFor(() => expect(onDeleted).toHaveBeenCalledOnce());
    expect(requests(fetch, "DELETE")).toHaveLength(1);
  });

  it("keeps the drawer open and explains when the delete is refused", async () => {
    mockFetch([...sections, { method: "DELETE", path: STORY, status: 403, body: { code: "forbidden" } }]);
    const { user, onDeleted } = render();

    await user.click(screen.getByRole("button", { name: "More actions" }));
    await user.click(await screen.findByRole("menuitem", { name: "Delete story" }));
    await user.click(within(screen.getByRole("dialog", { name: "Delete PRU-1?" })).getByRole("button", { name: "Delete story" }));

    expect(await screen.findByText("You do not have permission to do this.")).toBeInTheDocument();
    expect(onDeleted).not.toHaveBeenCalled();
  });

  it("points to the settings when GitHub is not set up, and links a repository when it is", async () => {
    mockFetch(sections);
    const first = render();
    expect(screen.getByRole("link", { name: "Settings" })).toHaveAttribute("href", "/settings");
    first.unmount();

    const fetch = mockFetch([...sections, { method: "PUT", path: `${STORY}/repository`, body: story({ key: "PRU-1", repositoryId: "repo-1" }) }]);
    const { user, onChange } = render({}, { repositories: [repository()], hasGithubToken: true });

    await user.selectOptions(screen.getByRole("combobox", { name: "Repository" }), "arthur/prumo");

    await waitFor(() => expect(onChange).toHaveBeenCalledWith(expect.objectContaining({ repositoryId: "repo-1" })));
    expect(requests(fetch, "PUT")[0].body).toEqual({ repositoryId: "repo-1" });
  });

  it("copies the story as Markdown, with the unsaved edits, the criteria and each subtask's branch", async () => {
    const branched = subtask({ key: "PRU-2", title: "Token table", branchName: "feature/PRU-2-token-table" });
    mockFetch([{ method: "GET", path: `${STORY}/subtasks`, body: [branched] }, ...sections.slice(1)]);
    const { user } = render({ assigneeId: ana.id, sprintId: active.id, acceptanceCriteria: [{ id: "c1", text: "Email arrives", done: true }] });

    await user.clear(titleField());
    await user.type(titleField(), "Reset the password");
    await user.click(screen.getByRole("button", { name: "Copy as Markdown" }));

    expect(await screen.findByText("Story copied as Markdown")).toBeInTheDocument();
    const markdown = await navigator.clipboard.readText();
    expect(markdown).toContain("# PRU-1: Reset the password");
    expect(markdown).toContain("- **Assignee:** Ana");
    expect(markdown).toContain("- **Sprint:** Sprint 7");
    expect(markdown).toContain("- **Labels:** api");
    expect(markdown).toContain("- [x] Email arrives");
    expect(markdown).toContain("- [ ] **PRU-2**: Token table (To do)\n  - Branch: `feature/PRU-2-token-table`");
  });

  it("copies from the menu too, and shows the text to copy by hand when the browser blocks the clipboard", async () => {
    mockFetch(sections);
    vi.spyOn(navigator.clipboard, "writeText").mockRejectedValueOnce(new Error("denied"));
    const { user } = render();

    await user.click(screen.getByRole("button", { name: "More actions" }));
    await user.click(screen.getByRole("menuitem", { name: "Copy as Markdown" }));

    const dialog = await screen.findByRole("dialog", { name: "Copy the story" });
    expect(within(dialog).getByRole("textbox")).toHaveValue("# PRU-1: Reset password\n\n- **Priority:** Medium\n- **Points:** 3\n- **Column:** To Do\n- **Labels:** api\n");
    await user.click(within(dialog).getByRole("button", { name: "Close" }));
    expect(screen.queryByRole("dialog", { name: "Copy the story" })).not.toBeInTheDocument();
  });

  it("shows the story as Markdown, rendered or as code, and copies it from there", async () => {
    const branched = subtask({ key: "PRU-2", title: "Token table", branchName: "feature/PRU-2-token-table" });
    mockFetch([{ method: "GET", path: `${STORY}/subtasks`, body: [branched] }, ...sections.slice(1)]);
    const { user } = render({ acceptanceCriteria: [{ id: "c1", text: "Email arrives", done: true }] });

    await user.click(screen.getByRole("button", { name: "View as Markdown" }));
    const dialog = await screen.findByRole("dialog", { name: "PRU-1 in Markdown" });
    expect(await within(dialog).findByRole("heading", { name: "PRU-1: Reset password" })).toBeInTheDocument();
    // the criterion is done, the subtask is not
    expect(within(dialog).getAllByRole("checkbox").map((box) => (box as HTMLInputElement).checked)).toEqual([true, false]);

    await user.click(within(dialog).getByRole("tab", { name: "Code" }));
    expect(within(dialog).getByText(/- \[x\] Email arrives/)).toBeInTheDocument();
    expect(within(dialog).getByText(/Branch: `feature\/PRU-2-token-table`/)).toBeInTheDocument();

    await user.click(within(dialog).getByRole("button", { name: "Copy as Markdown" }));
    expect(await screen.findByText("Story copied as Markdown")).toBeInTheDocument();
    expect(await navigator.clipboard.readText()).toContain("# PRU-1: Reset password");
  });

  it("opens read-only for a viewer: fields disabled, no save, no delete, no comment box", async () => {
    mockFetch(sections);
    const { user } = render({ description: "Some **notes**", acceptanceCriteria: [{ id: "c1", text: "Works", done: false }] }, {}, ROLE_PERMISSIONS.VIEWER);

    expect(screen.getByText(/Read-only: your role in this workspace lets you see this story/)).toBeInTheDocument();
    expect(titleField()).toBeDisabled();
    expect(screen.getByRole("button", { name: "To Do" })).toBeDisabled();
    expect(screen.getByRole("checkbox", { name: "Works" })).toBeDisabled();
    expect(screen.queryByRole("button", { name: "Remove" })).not.toBeInTheDocument();
    expect(screen.getByText("notes")).toBeInTheDocument();
    expect(screen.queryByRole("tab", { name: "Write" })).not.toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Save changes" })).not.toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole("textbox", { name: "New comment" })).not.toBeInTheDocument());
    expect(screen.queryByRole("button", { name: "Add images" })).not.toBeInTheDocument();
    expect(screen.queryByRole("textbox", { name: "Add subtask" })).not.toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "More actions" }));
    expect(await screen.findByRole("menuitem", { name: "Copy as Markdown" })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Delete story" })).not.toBeInTheDocument();
  });

  it("lets a member edit and comment, but leaves deleting the story to admins", async () => {
    mockFetch(sections);
    const { user } = render({}, {}, ROLE_PERMISSIONS.MEMBER);

    expect(titleField()).toBeEnabled();
    expect(screen.getByRole("button", { name: "Save changes" })).toBeInTheDocument();
    expect(await screen.findByRole("textbox", { name: "New comment" })).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "More actions" }));
    expect(await screen.findByRole("menuitem", { name: "Copy as Markdown" })).toBeInTheDocument();
    expect(screen.queryByRole("menuitem", { name: "Delete story" })).not.toBeInTheDocument();
  });
});
