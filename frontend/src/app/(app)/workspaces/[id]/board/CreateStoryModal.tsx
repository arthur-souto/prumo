"use client";

import { useMemo, useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/Alert";
import { Button } from "@/components/ui/Button";
import { Markdown } from "@/components/ui/Markdown";
import { Modal } from "@/components/ui/Modal";
import { Select } from "@/components/ui/Select";
import { Tabs, TabsContent, TabsList, TabsTrigger } from "@/components/ui/Tabs";
import { TextArea } from "@/components/ui/TextArea";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useT } from "@/i18n/client";
import { PRIORITIES, type Story, type Subtask } from "@/lib/board-types";
import { sendJson } from "@/lib/client";
import { parseStoryMarkdown } from "@/lib/story-markdown";
import modal from "../../../modal-form.module.css";
import styles from "./board.module.css";

type Mode = "form" | "markdown";

type CreateStoryModalProps = {
  open: boolean;
  base: string;
  /** Where the story goes; undefined means the first column. */
  columnId: string | undefined;
  onClose: () => void;
  onCreated: (story: Story) => void;
};

/**
 * Creates a story from the short form (title and priority) or from Markdown: the whole story at once, with
 * description, acceptance criteria and subtasks, starting from a template. The subtasks are created one by one after
 * the story; if some fail the story stays and the person is told which part is missing.
 */
export function CreateStoryModal({ open, base, columnId, onClose, onCreated }: CreateStoryModalProps) {
  const t = useT();
  const toast = useToast();
  const [mode, setMode] = useState<Mode>("form");
  const [text, setText] = useState(() => t("storyMarkdown.template"));
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);
  const parsed = useMemo(() => parseStoryMarkdown(text), [text]);

  function close() {
    if (busy) return;
    setError(undefined);
    onClose();
  }

  async function finish(story: Story, subtasks: { title: string; description: string }[]) {
    let failed = 0;
    for (const subtask of subtasks) {
      const created = await sendJson<Subtask>(`${base}/stories/${story.key}/subtasks`, "POST", {
        title: subtask.title,
        description: subtask.description === "" ? undefined : subtask.description,
      });
      if (!created.ok) failed += 1;
    }

    const fresh = subtasks.length > 0 ? await sendJson<Story>(`${base}/stories/${story.key}`, "GET") : null;
    if (failed > 0) toast({ tone: "danger", title: t("board.markdownSubtasksFailed", { count: failed }) });
    onCreated(fresh?.ok && fresh.data ? fresh.data : story);
  }

  async function submitForm(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setBusy(true);
    setError(undefined);
    const result = await sendJson<Story>(`${base}/stories`, "POST", { title: data.get("title"), priority: data.get("priority"), columnId });
    setBusy(false);

    if (!result.ok || !result.data) {
      setError(errorMessage(t, result.code, result.reason));
      return;
    }
    onCreated(result.data);
  }

  async function submitMarkdown(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (parsed.title === "") {
      setError(t("board.markdownNoTitle"));
      return;
    }

    setBusy(true);
    setError(undefined);
    const result = await sendJson<Story>(`${base}/stories`, "POST", {
      title: parsed.title,
      description: parsed.description === "" ? undefined : parsed.description,
      priority: parsed.priority ?? "MEDIUM",
      storyPoints: parsed.storyPoints ?? undefined,
      labels: parsed.labels,
      acceptanceCriteria: parsed.criteria.map((criterion) => ({ text: criterion.text, done: criterion.done })),
      columnId,
    });

    if (!result.ok || !result.data) {
      setBusy(false);
      const fields = Object.entries(result.fields).map(([field, message]) => `${field}: ${message}`);
      setError(fields.length > 0 ? fields.join("\n") : errorMessage(t, result.code, result.reason));
      return;
    }

    await finish(result.data, parsed.subtasks);
    setBusy(false);
    setText(t("storyMarkdown.template"));
  }

  return (
    <Modal open={open} title={t("board.createStory")} size={mode === "markdown" ? "wide" : "default"} onClose={close}>
      <Tabs value={mode} onValueChange={(value) => setMode(value as Mode)}>
        <TabsList aria-label={t("board.createStory")}>
          <TabsTrigger value="form">{t("board.formTab")}</TabsTrigger>
          <TabsTrigger value="markdown">{t("board.markdownTab")}</TabsTrigger>
        </TabsList>

        <TabsContent value="form">
          <form className={modal.form} onSubmit={submitForm}>
            <TextField label={t("board.storyTitle")} name="title" maxLength={200} placeholder={t("board.storyTitlePlaceholder")} required autoFocus />
            <label className={modal.field}>
              <span>{t("story.priority")}</span>
              <Select name="priority" defaultValue="MEDIUM">
                {PRIORITIES.map((priority) => (
                  <option key={priority} value={priority}>
                    {t(`priority.${priority}`)}
                  </option>
                ))}
              </Select>
            </label>
            {error ? <Alert>{error}</Alert> : null}
            <div className={modal.actions}>
              <Button type="button" appearance="subtle" onClick={close}>
                {t("board.cancel")}
              </Button>
              <Button type="submit" appearance="primary" loading={busy}>
                {t("board.create")}
              </Button>
            </div>
          </form>
        </TabsContent>

        <TabsContent value="markdown">
          <form className={modal.form} onSubmit={submitMarkdown}>
            <p className={modal.lead}>{t("board.markdownHint")}</p>
            <Tabs defaultValue="write">
              <TabsList aria-label={t("board.markdownLabel")}>
                <TabsTrigger value="write">{t("story.write")}</TabsTrigger>
                <TabsTrigger value="preview">{t("story.preview")}</TabsTrigger>
              </TabsList>
              <TabsContent value="write">
                <div className={styles.markdownSource}>
                  <TextArea
                    label={t("board.markdownLabel")}
                    hideLabel
                    rows={18}
                    spellCheck={false}
                    value={text}
                    onChange={(event) => setText(event.target.value)}
                  />
                </div>
              </TabsContent>
              <TabsContent value="preview">
                <div className={styles.markdownPreview}>
                  <Markdown>{text}</Markdown>
                </div>
              </TabsContent>
            </Tabs>
            <p className={modal.lead} role="status">
              {parsed.title === ""
                ? t("board.markdownNoTitle")
                : t("board.markdownSummary", {
                    title: `“${parsed.title}”`,
                    criteria: t("board.markdownCriteria", { count: parsed.criteria.length }),
                    subtasks: t("board.markdownSubtasks", { count: parsed.subtasks.length }),
                  })}
            </p>
            {error ? <Alert>{error}</Alert> : null}
            <div className={modal.actions}>
              <Button type="button" appearance="subtle" className={styles.resetTemplate} onClick={() => setText(t("storyMarkdown.template"))}>
                {t("board.markdownReset")}
              </Button>
              <Button type="button" appearance="subtle" onClick={close}>
                {t("board.cancel")}
              </Button>
              <Button type="submit" appearance="primary" loading={busy}>
                {t("board.create")}
              </Button>
            </div>
          </form>
        </TabsContent>
      </Tabs>
    </Modal>
  );
}
