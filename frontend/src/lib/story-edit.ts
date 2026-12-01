import { parseLabels } from "./board-utils";
import type { ChecklistItem, Priority, Story } from "./board-types";

/**
 * The editable fields of a story as the drawer's form holds them, and the pure rules for keeping the form in step
 * with changes other people make while it is open (docs/cowork.md, "Edição simultânea"). Nothing here talks to the
 * network or to React.
 */

export const FIELDS = ["title", "description", "priority", "points", "labels", "criteria"] as const;
export type FieldName = (typeof FIELDS)[number];

export type FormValues = {
  title: string;
  description: string;
  priority: Priority;
  /** As typed: an empty string means no estimate. */
  points: string;
  /** As typed: comma separated. */
  labels: string;
  criteria: ChecklistItem[];
};

/**
 * The form, what it started from, and the version of the story that was. `base` holds the values as the story had them
 * the last time the form was in step with it; `version` follows the story only while that stays true (see `reconcile`).
 * `others` lists the fields that were replaced by someone else's change, until the next save.
 */
export type Edit = { form: FormValues; base: FormValues; version: number | undefined; others: FieldName[] };

export function valuesOf(story: Story): FormValues {
  return {
    title: story.title,
    description: story.description ?? "",
    priority: story.priority,
    points: story.storyPoints === null ? "" : String(story.storyPoints),
    labels: story.labels.join(", "),
    criteria: story.acceptanceCriteria,
  };
}

export function startEdit(story: Story): Edit {
  const values = valuesOf(story);
  return { form: values, base: values, version: story.version, others: [] };
}

/** Whether two values of a field mean the same: labels by their list, not by spacing; the checklist whole. */
export function same(field: FieldName, a: FormValues, b: FormValues): boolean {
  switch (field) {
    case "labels":
      return JSON.stringify(parseLabels(a.labels)) === JSON.stringify(parseLabels(b.labels));
    case "criteria":
      return JSON.stringify(a.criteria) === JSON.stringify(b.criteria);
    default:
      return a[field] === b[field];
  }
}

export function changedFields(a: FormValues, b: FormValues): FieldName[] {
  return FIELDS.filter((field) => !same(field, a, b));
}

/**
 * The form after the story changed under it (a live update, or the story as the server has it now).
 *
 * - A field nobody else touched: left alone.
 * - A field only the other person changed (the form still has the base's value): the form takes theirs, and it is
 *   listed in `others`.
 * - A field both changed the same way: its base moves to theirs, nothing else.
 * - A field both changed differently: the person's text is kept, the base stays. Saving will report the conflict.
 *
 * The version follows the story only when no field is left in that last state. Otherwise it stays, so that saving is
 * recognised as coming from an outdated copy and goes through the server's merge instead of overwriting.
 */
export function reconcile(edit: Edit, incoming: Story): Edit {
  const theirs = valuesOf(incoming);
  const form = { ...edit.form };
  const base = { ...edit.base };
  const others = new Set(edit.others);
  let both = false;

  for (const field of FIELDS) {
    if (same(field, theirs, edit.base)) continue;

    if (same(field, edit.form, edit.base)) {
      (form[field] as FormValues[typeof field]) = theirs[field];
      (base[field] as FormValues[typeof field]) = theirs[field];
      others.add(field);
    } else if (same(field, edit.form, theirs)) {
      (base[field] as FormValues[typeof field]) = theirs[field];
    } else {
      both = true;
    }
  }

  const version = both || incoming.version === undefined ? edit.version : incoming.version;
  const unchanged = FIELDS.every((field) => same(field, form, edit.form) && same(field, base, edit.base)) && version === edit.version;

  return unchanged && others.size === edit.others.length ? edit : { form, base, version, others: [...others] };
}

/** The values as the API takes them (`base` of the edit request, and the fields themselves). */
export function toRequest(values: FormValues) {
  return {
    title: values.title,
    description: values.description,
    priority: values.priority,
    storyPoints: values.points === "" ? null : Number(values.points),
    labels: parseLabels(values.labels),
    acceptanceCriteria: values.criteria,
  };
}

/**
 * The form after the person chose, for each field that conflicted, whose value stays (`choices`). The other fields
 * follow the server's rule: untouched by the person, theirs; otherwise the person's. The result starts from the story
 * as it is now, so saving it is an ordinary edit from the current version.
 */
export function resolve(edit: Edit, current: Story, choices: Partial<Record<FieldName, FormValues[FieldName]>>): Edit {
  const theirs = valuesOf(current);
  const form = { ...edit.form };

  for (const field of FIELDS) {
    if (field in choices) {
      (form[field] as FormValues[typeof field]) = choices[field] as FormValues[typeof field];
    } else if (same(field, edit.form, edit.base)) {
      (form[field] as FormValues[typeof field]) = theirs[field];
    }
  }

  return { form, base: theirs, version: current.version, others: [] };
}
