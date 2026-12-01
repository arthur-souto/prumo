import { describe, expect, it } from "vitest";
import { story } from "@/test/fixtures";
import { reconcile, resolve, same, startEdit, toRequest, valuesOf } from "./story-edit";

const opened = story({ key: "PRU-1", title: "Title", description: "Text", priority: "MEDIUM", storyPoints: 3, labels: ["api"], version: 3 });

describe("reconcile", () => {
  it("follows a change to a field the person did not touch, lists it, and follows the version", () => {
    const edit = startEdit(opened);

    const next = reconcile(edit, { ...opened, title: "Theirs", version: 4 });

    expect(next.form.title).toBe("Theirs");
    expect(next.base.title).toBe("Theirs");
    expect(next.others).toEqual(["title"]);
    expect(next.version).toBe(4);
  });

  it("keeps what the person typed in a field nobody else touched, and follows a change elsewhere", () => {
    const typing = { ...startEdit(opened), form: { ...valuesOf(opened), description: "My text" } };

    const next = reconcile(typing, { ...opened, priority: "HIGH", version: 4 });

    expect(next.form.description).toBe("My text");
    expect(next.form.priority).toBe("HIGH");
    expect(next.version).toBe(4);
  });

  it("does not follow the version while both changed the same field differently, so saving goes through the merge", () => {
    const typing = { ...startEdit(opened), form: { ...valuesOf(opened), title: "Mine" } };

    const next = reconcile(typing, { ...opened, title: "Theirs", priority: "HIGH", version: 4 });

    expect(next.form.title).toBe("Mine");
    expect(next.base.title).toBe("Title");
    expect(next.form.priority).toBe("HIGH");
    expect(next.version).toBe(3);
  });

  it("only moves the base when both made the same change", () => {
    const typing = { ...startEdit(opened), form: { ...valuesOf(opened), title: "Same" } };

    const next = reconcile(typing, { ...opened, title: "Same", version: 4 });

    expect(next.form.title).toBe("Same");
    expect(next.base.title).toBe("Same");
    expect(next.others).toEqual([]);
    expect(next.version).toBe(4);
  });

  it("returns the same edit when the story did not change the form's fields", () => {
    const edit = startEdit(opened);

    expect(reconcile(edit, { ...opened, columnId: "doing" })).toBe(edit);
  });

  it("keeps its version when the story has none", () => {
    expect(reconcile(startEdit(opened), { ...opened, title: "Theirs", version: undefined }).version).toBe(3);
  });

  it("compares labels by their list and the checklist whole", () => {
    expect(same("labels", { ...valuesOf(opened), labels: "api,  web" }, { ...valuesOf(opened), labels: "api, web" })).toBe(true);
    expect(same("criteria", { ...valuesOf(opened), criteria: [{ id: "1", text: "a", done: false }] }, { ...valuesOf(opened), criteria: [{ id: "1", text: "a", done: true }] })).toBe(false);
  });
});

describe("resolve", () => {
  it("applies the choices, follows theirs where the person did not edit, and starts from the current story", () => {
    const edit = { ...startEdit(opened), form: { ...valuesOf(opened), title: "Mine", points: "8" } };
    const current = { ...opened, title: "Theirs", priority: "HIGH" as const, storyPoints: 5, version: 6 };

    const next = resolve(edit, current, { title: "Theirs" });

    expect(next.form).toMatchObject({ title: "Theirs", priority: "HIGH", points: "8" });
    expect(next.base).toEqual(valuesOf(current));
    expect(next.version).toBe(6);
  });
});

describe("toRequest", () => {
  it("shapes the values as the API takes them", () => {
    expect(toRequest({ ...valuesOf(opened), points: "", labels: "api, , web " })).toMatchObject({ storyPoints: null, labels: ["api", "web"] });
  });
});
