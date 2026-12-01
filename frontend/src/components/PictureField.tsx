"use client";

import { useRouter } from "next/navigation";
import { useRef, useState, type ChangeEvent, type ReactNode } from "react";
import { Button } from "@/components/ui/Button";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useT } from "@/i18n/client";
import { sendJson, uploadFile } from "@/lib/client";
import styles from "./PictureField.module.css";

const ACCEPT = "image/png,image/jpeg,image/webp";
/** Same limit as the backend, checked here only to answer at once; the backend checks it again by the content. */
export const PICTURE_MAX_BYTES = 2 * 1024 * 1024;

type PictureFieldProps = {
  /** Receives POST (multipart "file") to upload and DELETE to remove. */
  url: string;
  hasPicture: boolean;
  preview: ReactNode;
  label: string;
};

/** Upload or remove a picture (a person's or a workspace's). The page is refreshed so every place shows the new one. */
export function PictureField({ url, hasPicture, preview, label }: PictureFieldProps) {
  const t = useT();
  const router = useRouter();
  const toast = useToast();
  const input = useRef<HTMLInputElement>(null);
  const [busy, setBusy] = useState<"upload" | "remove" | null>(null);
  const [error, setError] = useState<string>();

  async function onPick(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0];
    event.target.value = "";

    if (!file) return;

    if (file.size > PICTURE_MAX_BYTES) {
      setError(t("picture.tooLarge"));
      return;
    }

    setBusy("upload");
    setError(undefined);
    const result = await uploadFile(url, file);
    setBusy(null);

    if (!result.ok) {
      setError(result.code === "tooLarge" ? t("picture.tooLarge") : errorMessage(t, result.code, result.reason));
      return;
    }

    toast({ tone: "success", title: t("picture.saved") });
    router.refresh();
  }

  async function onRemove() {
    setBusy("remove");
    setError(undefined);
    const result = await sendJson(url, "DELETE");
    setBusy(null);

    if (!result.ok) {
      setError(errorMessage(t, result.code, result.reason));
      return;
    }

    toast({ tone: "success", title: t("picture.removed") });
    router.refresh();
  }

  return (
    <div className={styles.field}>
      {preview}
      <div className={styles.body}>
        <span className={styles.label}>{label}</span>
        <div className={styles.actions}>
          <Button type="button" size="sm" loading={busy === "upload"} disabled={busy !== null} onClick={() => input.current?.click()}>
            {hasPicture ? t("picture.change") : t("picture.upload")}
          </Button>
          {hasPicture ? (
            <Button type="button" size="sm" appearance="subtle" loading={busy === "remove"} disabled={busy !== null} onClick={onRemove}>
              {t("picture.remove")}
            </Button>
          ) : null}
        </div>
        <p className={styles.hint}>{t("picture.hint")}</p>
        {error ? (
          <p className={styles.error} role="alert">
            {error}
          </p>
        ) : null}
        <input ref={input} type="file" accept={ACCEPT} className={styles.input} onChange={onPick} aria-label={label} tabIndex={-1} />
      </div>
    </div>
  );
}
