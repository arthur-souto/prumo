import { createTranslator, LOCALES, messagesFor, type Translate } from "@/i18n/core";
import { PRIORITIES, SUBTASK_STATUSES, type ChecklistItem, type Priority, type PullRequest, type Subtask } from "./board-types";

export type StoryMarkdownInput = {
  key: string;
  title: string;
  description: string;
  priority: Priority;
  storyPoints: string;
  labels: string[];
  criteria: ChecklistItem[];
  columnName: string | null;
  assigneeName: string | null;
  sprintName: string | null;
  repositoryName: string | null;
  pullRequests: PullRequest[];
  /** Null when the subtasks could not be loaded: the section then says so instead of claiming there are none. */
  subtasks: Subtask[] | null;
};

function indent(text: string, spaces: number) {
  const pad = " ".repeat(spaces);
  return text
    .split("\n")
    .map((line) => (line.trim() === "" ? "" : pad + line))
    .join("\n");
}

function pullRequestLine(t: Translate, pullRequest: PullRequest) {
  return `[#${pullRequest.number} ${pullRequest.title}](${pullRequest.url}) (${t(`story.prState.${pullRequest.state}`)})`;
}

/**
 * The story as Markdown, ready to paste into a chat with an AI or into a document: the fields, the description as it
 * was written, the acceptance criteria as a task list and each subtask with its branch and pull requests. Empty
 * sections are left out. Uses what is on screen, unsaved edits included.
 */
export function storyMarkdown(t: Translate, story: StoryMarkdownInput) {
  const blocks: string[] = [`# ${story.key}: ${story.title.trim()}`];

  const facts = [
    `- **${t("storyMarkdown.priority")}:** ${t(`priority.${story.priority}`)}`,
    story.storyPoints.trim() !== "" ? `- **${t("storyMarkdown.points")}:** ${story.storyPoints.trim()}` : null,
    story.columnName ? `- **${t("storyMarkdown.column")}:** ${story.columnName}` : null,
    story.assigneeName ? `- **${t("storyMarkdown.assignee")}:** ${story.assigneeName}` : null,
    story.sprintName ? `- **${t("storyMarkdown.sprint")}:** ${story.sprintName}` : null,
    story.labels.length > 0 ? `- **${t("storyMarkdown.labels")}:** ${story.labels.join(", ")}` : null,
    story.repositoryName ? `- **${t("storyMarkdown.repository")}:** ${story.repositoryName}` : null,
  ].filter((line): line is string => line !== null);
  blocks.push(facts.join("\n"));

  if (story.description.trim() !== "") {
    blocks.push(`## ${t("storyMarkdown.description")}\n\n${story.description.trim()}`);
  }

  const criteria = story.criteria.filter((item) => item.text.trim() !== "");
  if (criteria.length > 0) {
    blocks.push(`## ${t("storyMarkdown.criteria")}\n\n${criteria.map((item) => `- [${item.done ? "x" : " "}] ${item.text.trim()}`).join("\n")}`);
  }

  if (story.subtasks === null) {
    blocks.push(`## ${t("storyMarkdown.subtasks")}\n\n_${t("storyMarkdown.subtasksUnavailable")}_`);
  } else if (story.subtasks.length > 0) {
    const items = [...story.subtasks]
      .sort((a, b) => a.position - b.position)
      .map((subtask) => {
        const lines = [`- [${subtask.status === "DONE" ? "x" : " "}] **${subtask.key}**: ${subtask.title.trim()} (${t(`story.subtaskState.${subtask.status}`)})`];
        if (subtask.branchName) lines.push(`  - ${t("storyMarkdown.branch")}: \`${subtask.branchName}\``);
        subtask.pullRequests.forEach((pullRequest) => lines.push(`  - PR ${pullRequestLine(t, pullRequest)}`));
        // a blank line first: right after a list item, the text would be read as the continuation of that item
        if (subtask.description?.trim()) lines.push("", indent(subtask.description.trim(), 2));
        return lines.join("\n");
      });
    blocks.push(`## ${t("storyMarkdown.subtasks")}\n\n${items.join("\n")}`);
  }

  const storyPullRequests = story.subtasks === null ? story.pullRequests : story.pullRequests.filter((pullRequest) => !pullRequest.subtaskId);
  if (storyPullRequests.length > 0) {
    blocks.push(`## ${t("storyMarkdown.pullRequests")}\n\n${storyPullRequests.map((pullRequest) => `- ${pullRequestLine(t, pullRequest)}`).join("\n")}`);
  }

  return `${blocks.join("\n\n")}\n`;
}

export type ParsedStory = {
  title: string;
  description: string;
  priority: Priority | null;
  storyPoints: number | null;
  labels: string[];
  criteria: { text: string; done: boolean }[];
  subtasks: { title: string; description: string }[];
};

type Field = "priority" | "points" | "labels";
type Section = "description" | "criteria" | "subtasks" | "ignored";

const normalize = (text: string) => text.trim().toLowerCase();

/** Every name a field, section, priority or status has in any language, so a story written in one reads in the other. */
function vocabulary() {
  const translators = LOCALES.map((locale) => createTranslator(messagesFor(locale)));
  const names = (pick: (t: Translate) => string, extra: string[] = []) => new Set([...translators.map(pick), ...extra].map(normalize));

  const fields = new Map<string, Field>();
  names((t) => t("storyMarkdown.priority"), ["priority"]).forEach((name) => fields.set(name, "priority"));
  names((t) => t("storyMarkdown.points"), ["points", "story points"]).forEach((name) => fields.set(name, "points"));
  names((t) => t("storyMarkdown.labels"), ["labels"]).forEach((name) => fields.set(name, "labels"));

  const sections = new Map<string, Section>();
  names((t) => t("storyMarkdown.description")).forEach((name) => sections.set(name, "description"));
  names((t) => t("storyMarkdown.criteria"), ["criteria"]).forEach((name) => sections.set(name, "criteria"));
  names((t) => t("storyMarkdown.subtasks")).forEach((name) => sections.set(name, "subtasks"));
  names((t) => t("storyMarkdown.pullRequests")).forEach((name) => sections.set(name, "ignored"));

  const priorities = new Map<string, Priority>();
  PRIORITIES.forEach((priority) => {
    names((t) => t(`priority.${priority}`), [priority]).forEach((name) => priorities.set(name, priority));
  });

  const statuses = new Set(SUBTASK_STATUSES.flatMap((status) => [...names((t) => t(`story.subtaskState.${status}`), [status])]));

  return { fields, sections, priorities, statuses };
}

const KEY_PREFIX = /^[A-Z][A-Z0-9]*-\d+\s*[:\-–]\s*/;
const FACT = /^[-*]\s+\*\*([^*]+?):?\*\*:?\s*(.*)$/;
const ITEM = /^[-*+]\s+(?:\[([ xX])\]\s+)?(.*)$/;
const SUBTASK_KEY = /^\*\*[A-Z][A-Z0-9]*-\d+\*\*:\s*/;
const SUBTASK_META = /^[-*]\s+(branch|pr)\b/i;

function dedent(lines: string[]) {
  const width = Math.min(...lines.filter((line) => line.trim() !== "").map((line) => line.length - line.trimStart().length));
  return lines.map((line) => line.slice(Number.isFinite(width) ? width : 0)).join("\n").trim();
}

/**
 * Reads a story written in Markdown, in the format storyMarkdown writes (so a copied story can be pasted back) or the
 * template: `# title`, `- **Priority:** High` style fields, then `## Description`, `## Acceptance criteria` and
 * `## Subtasks` as lists. Headings and field names are accepted in any language of the interface. Things that belong
 * to an existing story (key, column, assignee, sprint, branches, pull requests) are ignored, and any other `##`
 * section is kept in the description.
 */
export function parseStoryMarkdown(text: string): ParsedStory {
  const { fields, sections, priorities, statuses } = vocabulary();
  const parsed: ParsedStory = { title: "", description: "", priority: null, storyPoints: null, labels: [], criteria: [], subtasks: [] };
  const loose: string[] = [];
  const described: string[] = [];
  let section: Section | "top" = "top";
  let subtaskLines: string[] = [];

  const closeSubtask = () => {
    const current = parsed.subtasks.at(-1);
    if (current && subtaskLines.length > 0) current.description = dedent(subtaskLines);
    subtaskLines = [];
  };

  for (const raw of text.replace(/\r\n?/g, "\n").split("\n")) {
    const line = raw.trimEnd();
    const heading = /^(#{1,2})\s+(.*)$/.exec(line);

    if (heading && heading[1] === "#" && parsed.title === "" && section === "top") {
      parsed.title = heading[2].replace(KEY_PREFIX, "").trim();
      continue;
    }
    if (heading && heading[1] === "##") {
      closeSubtask();
      const known = sections.get(normalize(heading[2]));
      section = known ?? "description";
      if (!known) described.push(`## ${heading[2].trim()}`);
      continue;
    }

    if (section === "top") {
      const fact = FACT.exec(line.trim());
      const field = fact ? fields.get(normalize(fact[1])) : undefined;
      if (fact && field) {
        const value = fact[2].trim();
        if (field === "priority") parsed.priority = priorities.get(normalize(value)) ?? parsed.priority;
        if (field === "points" && /^\d+$/.test(value)) parsed.storyPoints = Number(value);
        if (field === "labels") parsed.labels = value.split(",").map((label) => label.trim()).filter(Boolean);
      } else if (!fact) {
        loose.push(line);
      }
    } else if (section === "description") {
      described.push(line);
    } else if (section === "criteria") {
      const item = line === line.trimStart() ? ITEM.exec(line) : null;
      if (item && item[2].trim() !== "") parsed.criteria.push({ text: item[2].trim(), done: item[1] === "x" || item[1] === "X" });
    } else if (section === "subtasks") {
      const item = line === line.trimStart() ? ITEM.exec(line) : null;
      if (item && item[2].trim() !== "") {
        closeSubtask();
        let title = item[2].trim().replace(SUBTASK_KEY, "");
        const status = /\s+\(([^)]+)\)$/.exec(title);
        if (status && statuses.has(normalize(status[1]))) title = title.slice(0, status.index);
        parsed.subtasks.push({ title: title.trim(), description: "" });
      } else if (parsed.subtasks.length > 0 && !SUBTASK_META.test(line.trim())) {
        subtaskLines.push(line);
      }
    }
  }
  closeSubtask();

  const description = described.join("\n").trim();
  parsed.description = description !== "" ? description : loose.join("\n").trim();

  return parsed;
}
