import { fireEvent, screen, waitFor, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { mockFetch, requests } from "@/test/fetch";
import { renderWithProviders, ROLE_PERMISSIONS } from "@/test/render";
import type { Permission } from "@/lib/permissions";
import type { Evidence } from "@/lib/board-types";
import { Evidences } from "./Evidences";

const BASE = "/api/workspaces/w1";
const LIST = `${BASE}/stories/PRU-1/evidences`;
const criteria = [
  { id: "c1", text: "Shows an error", done: false },
  { id: "c2", text: "Remembers the email", done: true },
];

function evidence(overrides: Partial<Evidence> = {}): Evidence {
  return {
    id: "e1",
    subtaskKey: null,
    criterionId: null,
    contentType: "image/png",
    size: 2048,
    sha256: "a".repeat(64),
    authorId: "u1",
    authorName: "Ana",
    authorAvatarUrl: null,
    createdAt: "2026-11-20T10:00:00Z",
    mine: true,
    removable: true,
    ...overrides,
  };
}

function render(version = "1", permissions: readonly Permission[] = ROLE_PERMISSIONS.OWNER) {
  const onChange = vi.fn();
  const view = renderWithProviders(<Evidences workspaceId="w1" scope="stories/PRU-1" criteria={criteria} version={version} onChange={onChange} />, { permissions });

  return { ...view, onChange };
}

function image(name: string, type = "image/png") {
  return new File([new Uint8Array([0x89, 0x50, 0x4e, 0x47])], name, { type });
}

describe("Evidences", () => {
  it("shows the thumbnails with the criterion each one proves", async () => {
    mockFetch([{ method: "GET", path: LIST, body: [evidence(), evidence({ id: "e2", criterionId: "c2" })] }]);

    render();

    expect(await screen.findByRole("button", { name: "Open evidence 1" })).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Open evidence 2" })).toHaveAttribute("title", "Remembers the email");
    expect(screen.getByText("Remembers the email")).toBeInTheDocument();
  });

  it("marks on a story the evidences that came from a subtask", async () => {
    mockFetch([{ method: "GET", path: LIST, body: [evidence({ subtaskKey: "PRU-7" })] }]);
    const { user } = render();

    expect(await screen.findByText("Subtask PRU-7")).toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Open evidence 1" }));

    expect(screen.getByRole("link", { name: "Subtask PRU-7", hidden: true })).toHaveAttribute("href", "/workspaces/w1/subtasks/PRU-7");
  });

  it("lists and uploads through the subtask, without repeating its key on each image", async () => {
    const list = `${BASE}/subtasks/PRU-7/evidences`;
    const fetch = mockFetch([
      { method: "GET", path: list, body: [] },
      { method: "POST", path: list, status: 201, body: evidence({ subtaskKey: "PRU-7" }) },
    ]);
    const { user } = renderWithProviders(<Evidences workspaceId="w1" scope="subtasks/PRU-7" criteria={criteria} version="1" />, {
      permissions: ROLE_PERMISSIONS.OWNER,
    });
    await screen.findByText(/No evidence yet/);

    await user.upload(screen.getByTestId("evidence-input"), image("a.png"));

    expect(await screen.findByRole("button", { name: "Open evidence 1" })).toBeInTheDocument();
    expect(screen.queryByText("Subtask PRU-7")).not.toBeInTheDocument();
    expect(fetch.mock.calls.some(([url, init]) => init?.method === "POST" && String(url) === list)).toBe(true);
  });

  it("says when there is nothing yet", async () => {
    mockFetch([{ method: "GET", path: LIST, body: [] }]);

    render();

    expect(await screen.findByText("No evidence yet. Attach a screenshot that shows the work done.")).toBeInTheDocument();
  });

  it("uploads the chosen files one by one and reports the history change", async () => {
    const fetch = mockFetch([
      { method: "GET", path: LIST, body: [] },
      { method: "POST", path: LIST, status: 201, answers: [{ status: 201, body: evidence({ id: "e1" }) }, { status: 201, body: evidence({ id: "e2" }) }] },
    ]);
    const { user, onChange } = render();
    await screen.findByText(/No evidence yet/);

    await user.upload(screen.getByTestId("evidence-input"), [image("a.png"), image("b.png")]);

    expect(await screen.findByRole("button", { name: "Open evidence 2" })).toBeInTheDocument();
    const posts = fetch.mock.calls.filter(([, init]) => init?.method === "POST");
    expect(posts).toHaveLength(2);
    expect(((posts[0][1]?.body as FormData).get("file") as File).name).toBe("a.png");
    expect(onChange).toHaveBeenCalledTimes(1);
    expect(await screen.findByText("2 images attached")).toBeInTheDocument();
  });

  it("explains why the server refused a file", async () => {
    mockFetch([
      { method: "GET", path: LIST, body: [] },
      { method: "POST", path: LIST, status: 415, body: { code: "unsupportedType" } },
    ]);
    const { user, onChange } = render();
    await screen.findByText(/No evidence yet/);

    await user.upload(screen.getByTestId("evidence-input"), image("fake.png"));

    expect(await screen.findByText("Could not attach fake.png: Only PNG, JPEG and WebP images are accepted.")).toBeInTheDocument();
    expect(onChange).not.toHaveBeenCalled();
  });

  it("does not send what is clearly not an image", async () => {
    const fetch = mockFetch([{ method: "GET", path: LIST, body: [] }]);
    render();
    await screen.findByText(/No evidence yet/);

    fireEvent.change(screen.getByTestId("evidence-input"), { target: { files: [image("notes.txt", "text/plain")] } });

    expect(await screen.findByText("notes.txt is not an image.")).toBeInTheDocument();
    expect(requests(fetch, "POST")).toHaveLength(0);
  });

  it("uploads a pasted screenshot, but not one pasted into a text field", async () => {
    const fetch = mockFetch([
      { method: "GET", path: LIST, body: [] },
      { method: "POST", path: LIST, status: 201, body: evidence() },
    ]);
    renderWithProviders(
      <>
        <textarea aria-label="Description" />
        <Evidences workspaceId="w1" scope="stories/PRU-1" criteria={criteria} version="1" />
      </>,
    );
    await screen.findByText(/No evidence yet/);
    const clipboardData = { files: [image("screenshot.png")] };

    fireEvent.paste(screen.getByRole("textbox", { name: "Description" }), { clipboardData });
    expect(fetch.mock.calls.filter(([, init]) => init?.method === "POST")).toHaveLength(0);

    fireEvent.paste(document.body, { clipboardData });
    expect(await screen.findByRole("button", { name: "Open evidence 1" })).toBeInTheDocument();
  });

  it("ties an evidence to a criterion from the viewer", async () => {
    const fetch = mockFetch([
      { method: "GET", path: LIST, body: [evidence()] },
      { method: "PUT", path: `${BASE}/evidences/e1/criterion`, body: evidence({ criterionId: "c1" }) },
    ]);
    const { user, onChange } = render();

    await user.click(await screen.findByRole("button", { name: "Open evidence 1" }));
    const viewer = await screen.findByRole("dialog");
    await user.selectOptions(within(viewer).getByRole("combobox", { name: "Proves the acceptance criterion" }), "Shows an error");

    await waitFor(() => expect(requests(fetch, "PUT")[0]?.body).toEqual({ criterionId: "c1" }));
    expect(onChange).toHaveBeenCalled();
    expect(await screen.findByText("Evidence tied to the criterion")).toBeInTheDocument();
  });

  it("removes an evidence only after confirmation, and only when the caller is allowed to", async () => {
    const fetch = mockFetch([
      { method: "GET", path: LIST, body: [evidence(), evidence({ id: "e2", mine: false, removable: false })] },
      { method: "DELETE", path: `${BASE}/evidences/e1`, status: 204 },
    ]);
    const { user, onChange } = render();

    await user.click(await screen.findByRole("button", { name: "Open evidence 2" }));
    expect(within(await screen.findByRole("dialog")).queryByRole("button", { name: "Remove evidence" })).not.toBeInTheDocument();
    await user.click(screen.getByRole("button", { name: "Previous evidence" }));

    // the confirmation is inside the viewer: a dialog of its own would open behind the native modal, out of reach
    const viewer = screen.getByRole("dialog");
    await user.click(within(viewer).getByRole("button", { name: "Remove evidence" }));
    const confirm = within(viewer).getByRole("alertdialog", { name: "Remove evidence?" });
    await user.click(within(confirm).getByRole("button", { name: "Cancel" }));
    expect(within(viewer).queryByRole("alertdialog")).not.toBeInTheDocument();
    expect(requests(fetch, "DELETE")).toHaveLength(0);

    await user.click(within(viewer).getByRole("button", { name: "Remove evidence" }));
    await user.click(within(within(viewer).getByRole("alertdialog")).getByRole("button", { name: "Remove evidence" }));

    await waitFor(() => expect(requests(fetch, "DELETE")).toHaveLength(1));
    expect(await screen.findByText("Evidence removed")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Open evidence 2" })).not.toBeInTheDocument();
    expect(onChange).toHaveBeenCalled();
  });

  it("downloads the evidence with a name made of the story key and its position", async () => {
    mockFetch([{ method: "GET", path: LIST, body: [evidence(), evidence({ id: "e2" })] }]);
    const { user } = render();

    await user.click(await screen.findByRole("button", { name: "Open evidence 2" }));
    const download = within(await screen.findByRole("dialog")).getByRole("link", { name: "Download" });

    expect(download).toHaveAttribute("href", `${BASE}/evidences/e2/content?download=PRU-1-evidence-2`);
    expect(download).toHaveAttribute("download");
  });

  it("offers removal of someone else's evidence to a workspace admin", async () => {
    mockFetch([{ method: "GET", path: LIST, body: [evidence({ mine: false, removable: true })] }]);
    const { user } = render();

    await user.click(await screen.findByRole("button", { name: "Open evidence 1" }));

    expect(within(await screen.findByRole("dialog")).getByRole("button", { name: "Remove evidence" })).toBeInTheDocument();
  });

  it("loads again when the story is saved", async () => {
    const fetch = mockFetch([{ method: "GET", path: LIST, body: [] }]);
    const { rerender } = render("1");
    await screen.findByText(/No evidence yet/);

    rerender(<Evidences workspaceId="w1" scope="stories/PRU-1" criteria={criteria} version="2" />);

    await waitFor(() => expect(requests(fetch, "GET", LIST)).toHaveLength(2));
  });

  it("lets a viewer open the evidence, but not add, paste or link it", async () => {
    const fetch = mockFetch([{ method: "GET", path: LIST, body: [evidence({ mine: false, removable: false })] }]);
    const { user } = render("1", ROLE_PERMISSIONS.VIEWER);

    expect(screen.queryByRole("button", { name: "Add images" })).not.toBeInTheDocument();
    expect(screen.queryByTestId("evidence-input")).not.toBeInTheDocument();
    fireEvent.paste(document.body, { clipboardData: { files: [image("shot.png")] } });

    await user.click(await screen.findByRole("button", { name: "Open evidence 1" }));
    const viewer = await screen.findByRole("dialog");
    expect(within(viewer).getByRole("combobox")).toBeDisabled();
    expect(within(viewer).queryByRole("button", { name: "Remove evidence" })).not.toBeInTheDocument();
    expect(requests(fetch, "POST")).toHaveLength(0);
  });
});
