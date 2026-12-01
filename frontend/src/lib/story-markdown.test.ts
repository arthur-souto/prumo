import { describe, expect, it } from "vitest";
import { createTranslator, messagesFor } from "@/i18n/core";
import { subtask } from "@/test/fixtures";
import type { PullRequest } from "./board-types";
import { parseStoryMarkdown, storyMarkdown, type StoryMarkdownInput } from "./story-markdown";

const t = createTranslator(messagesFor("en"));

function pullRequest(overrides: Partial<PullRequest> = {}): PullRequest {
  return { number: 7, title: "Reset flow", state: "OPEN", url: "https://github.com/arthur/prumo/pull/7", branch: null, repositoryId: "repo-1", ...overrides };
}

function input(overrides: Partial<StoryMarkdownInput> = {}): StoryMarkdownInput {
  return {
    key: "PRU-1",
    title: "Reset password",
    description: "",
    priority: "MEDIUM",
    storyPoints: "",
    labels: [],
    criteria: [],
    columnName: null,
    assigneeName: null,
    sprintName: null,
    repositoryName: null,
    pullRequests: [],
    subtasks: [],
    ...overrides,
  };
}

describe("storyMarkdown", () => {
  it("writes the whole story: fields, description, criteria, subtasks with branches and pull requests", () => {
    const markdown = storyMarkdown(
      t,
      input({
        title: "  Reset password ",
        description: "  As a user I want to **reset** my password.\n\n- by e-mail ",
        priority: "HIGH",
        storyPoints: "5",
        labels: ["api", "auth"],
        criteria: [
          { id: "c1", text: "Email arrives", done: true },
          { id: "c2", text: "  Link expires in 1h ", done: false },
          { id: null, text: "   ", done: false },
        ],
        columnName: "In Progress",
        assigneeName: "Ana",
        sprintName: "Sprint 7",
        repositoryName: "arthur/prumo",
        pullRequests: [pullRequest({ subtaskId: "s2" }), pullRequest({ number: 9, title: "Docs", state: "MERGED", url: "https://x/9" })],
        subtasks: [
          subtask({ id: "s2", key: "PRU-3", title: "Send the e-mail", status: "IN_REVIEW", position: 2, branchName: "feature/PRU-3-send", pullRequests: [pullRequest({ subtaskId: "s2" })], description: "Use the queue\nwith retries" }),
          subtask({ id: "s1", key: "PRU-2", title: "Token table", status: "DONE", position: 1 }),
        ],
      }),
    );

    expect(markdown).toBe(
      [
        "# PRU-1: Reset password",
        "",
        "- **Priority:** High",
        "- **Points:** 5",
        "- **Column:** In Progress",
        "- **Assignee:** Ana",
        "- **Sprint:** Sprint 7",
        "- **Labels:** api, auth",
        "- **Repository:** arthur/prumo",
        "",
        "## Description",
        "",
        "As a user I want to **reset** my password.",
        "",
        "- by e-mail",
        "",
        "## Acceptance criteria",
        "",
        "- [x] Email arrives",
        "- [ ] Link expires in 1h",
        "",
        "## Subtasks",
        "",
        "- [x] **PRU-2**: Token table (Done)",
        "- [ ] **PRU-3**: Send the e-mail (In review)",
        "  - Branch: `feature/PRU-3-send`",
        "  - PR [#7 Reset flow](https://github.com/arthur/prumo/pull/7) (Open)",
        "",
        "  Use the queue",
        "  with retries",
        "",
        "## Pull requests",
        "",
        "- [#9 Docs](https://x/9) (Merged)",
        "",
      ].join("\n"),
    );
  });

  it("leaves out what is empty", () => {
    expect(storyMarkdown(t, input())).toBe("# PRU-1: Reset password\n\n- **Priority:** Medium\n");
  });

  it("says the subtasks could not be loaded instead of claiming there are none, and keeps every pull request", () => {
    const markdown = storyMarkdown(t, input({ subtasks: null, pullRequests: [pullRequest({ subtaskId: "s1" })] }));

    expect(markdown).toContain("## Subtasks\n\n_Could not load the subtasks._");
    expect(markdown).toContain("## Pull requests\n\n- [#7 Reset flow](https://github.com/arthur/prumo/pull/7) (Open)");
  });

  it("follows the language of the interface", () => {
    const markdown = storyMarkdown(createTranslator(messagesFor("pt")), input({ criteria: [{ id: "c1", text: "E-mail chega", done: false }] }));

    expect(markdown).toContain("## Critérios de aceite");
  });
});

describe("parseStoryMarkdown", () => {
  it("reads a copied story back, ignoring what only an existing story has", () => {
    const copied = storyMarkdown(
      t,
      input({
        description: "As a user I want to reset it.",
        priority: "URGENT",
        storyPoints: "8",
        labels: ["api", "auth"],
        criteria: [{ id: "c1", text: "Email arrives", done: true }, { id: "c2", text: "Link expires", done: false }],
        columnName: "In Progress",
        assigneeName: "Ana",
        sprintName: "Sprint 7",
        repositoryName: "arthur/prumo",
        pullRequests: [pullRequest({ number: 9, title: "Docs" })],
        subtasks: [
          subtask({ key: "PRU-2", title: "Token table", status: "DONE", position: 1, branchName: "feature/PRU-2", pullRequests: [pullRequest()] }),
          subtask({ key: "PRU-3", title: "Send (the) e-mail", status: "IN_REVIEW", position: 2, description: "Use the queue\n\n- with retries" }),
        ],
      }),
    );

    expect(parseStoryMarkdown(copied)).toEqual({
      title: "Reset password",
      description: "As a user I want to reset it.",
      priority: "URGENT",
      storyPoints: 8,
      labels: ["api", "auth"],
      criteria: [
        { text: "Email arrives", done: true },
        { text: "Link expires", done: false },
      ],
      subtasks: [
        { title: "Token table", description: "" },
        { title: "Send (the) e-mail", description: "Use the queue\n\n- with retries" },
      ],
    });
  });

  it("reads headings and values in Portuguese, and the template of both languages", () => {
    const parsed = parseStoryMarkdown(
      "# Recuperar senha\n\n- **Prioridade:** Baixa\n- **Pontos:** 2\n\n## Descrição\n\nTexto.\n\n## Critérios de aceite\n\n- [x] Chega\n\n## Subtarefas\n\n- [ ] **PRU-4**: Tela (Em revisão)\n",
    );

    expect(parsed).toMatchObject({ title: "Recuperar senha", priority: "LOW", storyPoints: 2, description: "Texto.", criteria: [{ text: "Chega", done: true }], subtasks: [{ title: "Tela" }] });
    for (const locale of ["en", "pt"] as const) {
      const template = parseStoryMarkdown(createTranslator(messagesFor(locale))("storyMarkdown.template"));
      expect(template).toMatchObject({ priority: "MEDIUM", storyPoints: 3, labels: ["backend", "frontend"] });
      expect(template.criteria).toHaveLength(3);
      expect(template.subtasks).toHaveLength(2);
    }
  });

  it("keeps free text and unknown sections in the description, and plain bullets count as items", () => {
    const parsed = parseStoryMarkdown("# Title\n\nSome context\nmore context\n\n## Acceptance criteria\n\n* Works\n  continuation is ignored\n\n## Notes\n\nKeep me\n\n## Subtasks\n\n- First\n");

    expect(parsed).toMatchObject({ title: "Title", priority: null, storyPoints: null, labels: [] });
    expect(parsed.description).toBe("## Notes\n\nKeep me");
    expect(parsed.criteria).toEqual([{ text: "Works", done: false }]);
    expect(parsed.subtasks).toEqual([{ title: "First", description: "" }]);
    expect(parseStoryMarkdown("# Title\n\nSome context\nmore context").description).toBe("Some context\nmore context");
  });

  it("renders a subtask's description as its own paragraph, not glued to the branch line", () => {
    const markdown = storyMarkdown(t, input({ subtasks: [subtask({ key: "PRU-2", title: "API", branchName: "feature/PRU-2", description: "Build it" })] }));

    expect(markdown).toContain("  - Branch: `feature/PRU-2`\n\n  Build it");
  });

  it("has no title without a # heading, and ignores values it cannot read", () => {
    expect(parseStoryMarkdown("## Description\n\nText").title).toBe("");
    expect(parseStoryMarkdown("# T\n\n- **Priority:** Someday\n- **Points:** a lot")).toMatchObject({ priority: null, storyPoints: null });
  });
});
