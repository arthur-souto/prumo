import { screen, within } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import { story } from "@/test/fixtures";
import { renderWithProviders } from "@/test/render";
import { valuesOf } from "@/lib/story-edit";
import { ConflictDialog } from "./ConflictDialog";

const current = story({ key: "PRU-1", title: "Theirs", description: "one\ntheir line\nthree", priority: "HIGH", version: 5 });
const mine = { ...valuesOf(current), title: "Mine", description: "one\nmy line\nthree", priority: "LOW" as const };

function render(fields = ["title", "description", "priority"]) {
  const onResolve = vi.fn();
  const onCancel = vi.fn();
  const view = renderWithProviders(<ConflictDialog fields={fields} mine={mine} current={current} onResolve={onResolve} onCancel={onCancel} />);
  return { ...view, onResolve, onCancel };
}

describe("ConflictDialog", () => {
  it("shows both values of each field and the lines that differ in the description", () => {
    render();

    const description = screen.getByRole("group", { name: "Description" });
    expect(within(description).getByLabelText("Differences: theirs to mine")).toHaveTextContent("- their line");
    expect(within(description).getByLabelText("Differences: theirs to mine")).toHaveTextContent("+ my line");
    expect(within(screen.getByRole("group", { name: "Priority" })).getAllByRole("radio")).toHaveLength(2);
    expect(within(screen.getByRole("group", { name: "Title" })).getAllByRole("radio")).toHaveLength(3);
    expect(screen.getByText("Low")).toBeInTheDocument();
    expect(screen.getByText("High")).toBeInTheDocument();
  });

  it("needs a choice for every field, then hands them over", async () => {
    const { user, onResolve } = render();
    const apply = screen.getByRole("button", { name: "Apply and save" });
    expect(apply).toBeDisabled();

    await user.click(within(screen.getByRole("group", { name: "Title" })).getByRole("radio", { name: /^Theirs/ }));
    await user.click(within(screen.getByRole("group", { name: "Description" })).getByRole("radio", { name: /^Mine/ }));
    expect(apply).toBeDisabled();
    await user.click(within(screen.getByRole("group", { name: "Priority" })).getByRole("radio", { name: /^Theirs/ }));
    await user.click(apply);

    expect(onResolve).toHaveBeenCalledWith({ title: "Theirs", description: mine.description, priority: "HIGH" });
  });

  it("takes everything from one side with the shortcuts", async () => {
    const { user, onResolve } = render(["title", "priority"]);

    await user.click(screen.getByRole("button", { name: "Accept all theirs" }));
    await user.click(screen.getByRole("button", { name: "Apply and save" }));

    expect(onResolve).toHaveBeenCalledWith({ title: "Theirs", priority: "HIGH" });
  });

  it("lets the person write the final text by hand, starting from their own", async () => {
    const { user, onResolve } = render(["description"]);

    await user.click(screen.getByRole("radio", { name: /^Combine by hand/ }));
    const field = screen.getByRole("textbox", { name: "Final Description" });
    expect(field).toHaveValue(mine.description);
    await user.clear(field);
    await user.type(field, "both");
    await user.click(screen.getByRole("button", { name: "Apply and save" }));

    expect(onResolve).toHaveBeenCalledWith({ description: "both" });
  });

  it("copies the person's own text", async () => {
    const { user } = render(["title"]);

    await user.click(screen.getByRole("button", { name: "Copy my text" }));

    expect(await screen.findByText("Text copied")).toBeInTheDocument();
    expect(await navigator.clipboard.readText()).toBe("Mine");
  });

  it("closes without choosing", async () => {
    const { user, onCancel, onResolve } = render(["title"]);

    await user.click(screen.getByRole("button", { name: "Back to the form" }));

    expect(onCancel).toHaveBeenCalled();
    expect(onResolve).not.toHaveBeenCalled();
  });
});
