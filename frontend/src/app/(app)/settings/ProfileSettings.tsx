"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { PictureField } from "@/components/PictureField";
import { Alert } from "@/components/ui/Alert";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useT } from "@/i18n/client";
import { sendJson } from "@/lib/client";
import styles from "../workspaces/[id]/workspace.module.css";

type ProfileSettingsProps = {
  name: string;
  email: string;
  avatarUrl: string | null;
};

export function ProfileSettings({ name, email, avatarUrl }: ProfileSettingsProps) {
  const t = useT();
  const router = useRouter();
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();
  const [fields, setFields] = useState<Record<string, string>>({});

  async function onSave(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    setSaving(true);
    setError(undefined);
    setFields({});

    const result = await sendJson("/api/users/me", "PUT", { name: data.get("name") });
    setSaving(false);

    if (result.ok) {
      toast({ tone: "success", title: t("profile.saved") });
      router.refresh();
      return;
    }

    setFields(result.fields);
    setError(Object.keys(result.fields).length === 0 ? errorMessage(t, result.code, result.reason) : undefined);
  }

  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("profile.title")}</h2>
      <PictureField
        url="/api/users/me/avatar"
        hasPicture={avatarUrl !== null}
        label={t("profile.picture")}
        preview={<Avatar name={name} seed={email} src={avatarUrl} size="xl" />}
      />
      {error ? <Alert>{error}</Alert> : null}
      <form className={styles.form} onSubmit={onSave} key={name}>
        <TextField label={t("profile.name")} name="name" defaultValue={name} maxLength={150} error={fields.name} required autoComplete="name" />
        <TextField label={t("profile.email")} value={email} readOnly hint={t("profile.emailHint")} />
        <div className={styles.actions}>
          <Button type="submit" appearance="primary" loading={saving}>
            {t("profile.save")}
          </Button>
        </div>
      </form>
    </section>
  );
}
