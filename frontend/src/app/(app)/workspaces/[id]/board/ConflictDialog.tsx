"use client";

import * as Dialog from "@radix-ui/react-dialog";
import { useId, useState } from "react";
import { Button } from "@/components/ui/Button";
import { TextArea } from "@/components/ui/TextArea";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { useI18n } from "@/i18n/client";
import { copyText } from "@/lib/clipboard";
import { FIELDS, valuesOf, type FieldName, type FormValues } from "@/lib/story-edit";
import { lineDiff } from "@/lib/text-diff";
import type { Story } from "@/lib/board-types";
import styles from "./ConflictDialog.module.css";

type Choice = "mine" | "theirs" | "manual";

type ConflictDialogProps = {
  /** The fields both people changed differently, as the server reported them. */
  fields: string[];
  /** What the person has in the form. */
  mine: FormValues;
  /** The story as it is now, with what the other person saved. */
  current: Story;
  busy?: boolean;
  /** The value that stays for each conflicting field. */
  onResolve: (choices: Partial<Record<FieldName, FormValues[FieldName]>>) => void;
  /** Close without choosing: the form keeps everything the person typed. */
  onCancel: () => void;
};

const TEXT_FIELDS: readonly FieldName[] = ["title", "description"];

/**
 * Shown when saving finds that someone else changed the same field. For each such field it shows both values and what
 * differs, and the person picks which one stays (or writes the final text by hand, for a title or a description).
 * Nothing is saved until they apply; closing it leaves the form as it was.
 */
export function ConflictDialog({ fields, mine, current, busy, onResolve, onCancel }: ConflictDialogProps) {
  const { t } = useI18n();
  const toast = useToast();
  const group = useId();
  const theirs = valuesOf(current);
  const conflicting = FIELDS.filter((field) => fields.includes(field));
  const [choices, setChoices] = useState<Partial<Record<FieldName, Choice>>>({});
  const [manual, setManual] = useState<Partial<Record<FieldName, string>>>({});

  const complete = conflicting.every((field) => choices[field] !== undefined);

  function pickAll(choice: "mine" | "theirs") {
    setChoices(Object.fromEntries(conflicting.map((field) => [field, choice])));
  }

  function apply() {
    const result: Partial<Record<FieldName, FormValues[FieldName]>> = {};
    for (const field of conflicting) {
      const choice = choices[field];
      (result[field] as FormValues[FieldName]) =
        choice === "theirs" ? theirs[field] : choice === "manual" ? (manual[field] ?? mine[field] as string) : mine[field];
    }
    onResolve(result);
  }

  async function copyMine(field: FieldName) {
    const copied = await copyText(Promise.resolve(String(mine[field])));
    toast({ tone: copied ? "success" : "danger", title: t(copied ? "conflict.copied" : "conflict.copyFailed") });
  }

  function show(field: FieldName, values: FormValues) {
    switch (field) {
      case "priority":
        return t(`priority.${values.priority}`);
      case "criteria":
        return values.criteria.map((item) => `${item.done ? "[x]" : "[ ]"} ${item.text}`).join("\n");
      default:
        return String(values[field]);
    }
  }

  return (
    <Dialog.Root open onOpenChange={(open) => (open ? undefined : onCancel())}>
      <Dialog.Portal>
        <Dialog.Overlay className={styles.scrim} />
        <Dialog.Content className={styles.dialog}>
          <Dialog.Title className={styles.title}>{t("conflict.title")}</Dialog.Title>
          <Dialog.Description className={styles.lead}>{t("conflict.lead")}</Dialog.Description>

          <div className={styles.shortcuts}>
            <Button type="button" appearance="subtle" size="sm" onClick={() => pickAll("mine")}>
              {t("conflict.keepAllMine")}
            </Button>
            <Button type="button" appearance="subtle" size="sm" onClick={() => pickAll("theirs")}>
              {t("conflict.acceptAllTheirs")}
            </Button>
          </div>

          <div className={styles.fields}>
            {conflicting.map((field) => {
              const name = `${group}-${field}`;
              const text = TEXT_FIELDS.includes(field);
              const options: Choice[] = text ? ["mine", "theirs", "manual"] : ["mine", "theirs"];

              return (
                <fieldset key={field} className={styles.field}>
                  <legend className={styles.legend}>{t(`conflict.fields.${field}`)}</legend>
                  {options.map((choice) => {
                    const value = choice === "mine" ? show(field, mine) : choice === "theirs" ? show(field, theirs) : null;

                    return (
                      <label key={choice} className={styles.choice}>
                        <input
                          type="radio"
                          name={name}
                          value={choice}
                          checked={choices[field] === choice}
                          onChange={() => setChoices((previous) => ({ ...previous, [field]: choice }))}
                        />
                        <span className={styles.choiceBody}>
                          <span className={styles.choiceName}>{t(`conflict.${choice}`)}</span>
                          {value !== null ? (
                            <pre className={styles.value}>{value === "" ? <span className={styles.empty}>{t("conflict.empty")}</span> : value}</pre>
                          ) : null}
                        </span>
                      </label>
                    );
                  })}

                  {choices[field] === "manual" ? (
                    <div className={styles.manual}>
                      {field === "title" ? (
                        <TextField
                          label={t("conflict.manualLabel", { field: t(`conflict.fields.${field}`) })}
                          value={manual[field] ?? mine.title}
                          maxLength={200}
                          onChange={(event) => setManual((previous) => ({ ...previous, [field]: event.target.value }))}
                        />
                      ) : (
                        <TextArea
                          label={t("conflict.manualLabel", { field: t(`conflict.fields.${field}`) })}
                          value={manual[field] ?? mine.description}
                          maxLength={20000}
                          rows={8}
                          onChange={(event) => setManual((previous) => ({ ...previous, [field]: event.target.value }))}
                        />
                      )}
                    </div>
                  ) : null}

                  {field === "description" ? (
                    <div className={styles.diff}>
                      <p className={styles.diffTitle}>{t("conflict.diff")}</p>
                      <pre className={styles.value} aria-label={t("conflict.diff")}>
                        {lineDiff(theirs.description, mine.description).map((line, index) => (
                          <span
                            key={index}
                            className={`${styles.line} ${line.kind === "added" ? styles.added : line.kind === "removed" ? styles.removed : ""}`}
                          >
                            {line.kind === "added" ? "+ " : line.kind === "removed" ? "- " : "  "}
                            {line.text}
                            {"\n"}
                          </span>
                        ))}
                      </pre>
                    </div>
                  ) : null}

                  {text ? (
                    <Button type="button" appearance="subtle" size="sm" onClick={() => void copyMine(field)}>
                      {t("conflict.copyMine")}
                    </Button>
                  ) : null}
                </fieldset>
              );
            })}
          </div>

          <div className={styles.actions}>
            <Button type="button" appearance="subtle" onClick={onCancel}>
              {t("conflict.cancel")}
            </Button>
            <Button type="button" appearance="primary" disabled={!complete} loading={busy} onClick={apply}>
              {t("conflict.apply")}
            </Button>
          </div>
        </Dialog.Content>
      </Dialog.Portal>
    </Dialog.Root>
  );
}
