"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/Alert";
import { Button } from "@/components/ui/Button";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useT } from "@/i18n/client";
import { sendJson } from "@/lib/client";
import styles from "../workspaces/[id]/workspace.module.css";

/** Changing the password ends every session, this one included, so the person is sent to the login. */
export function PasswordSettings({ hasPassword }: { hasPassword: boolean }) {
  const t = useT();
  const router = useRouter();
  const toast = useToast();
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState<string>();
  const [fields, setFields] = useState<Record<string, string>>({});

  async function onSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const currentPassword = String(data.get("currentPassword") ?? "");
    const newPassword = String(data.get("newPassword") ?? "");
    setError(undefined);

    if (newPassword !== data.get("confirmPassword")) {
      setFields({ confirmPassword: t("password.mismatch") });
      return;
    }

    setFields({});
    setSaving(true);
    const result = await sendJson("/api/users/me/password", "PUT", { currentPassword, newPassword });

    if (result.ok) {
      toast({ tone: "success", title: t("password.changed") });
      router.replace("/login");
      router.refresh();
      return;
    }

    setSaving(false);
    setFields({
      ...(result.fields.currentPassword ? { currentPassword: t("password.wrong") } : {}),
      ...(result.fields.newPassword ? { newPassword: t("password.tooShort") } : {}),
    });
    setError(result.fields.currentPassword || result.fields.newPassword ? undefined : errorMessage(t, result.code, result.reason));
  }

  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("password.title")}</h2>
      {hasPassword ? (
        <>
          <p className={styles.muted}>{t("password.lead")}</p>
          {error ? <Alert>{error}</Alert> : null}
          <form className={styles.form} onSubmit={onSubmit}>
            <TextField label={t("password.current")} name="currentPassword" type="password" autoComplete="current-password" maxLength={72} error={fields.currentPassword} required />
            <TextField label={t("password.new")} name="newPassword" type="password" autoComplete="new-password" minLength={8} maxLength={72} hint={t("password.rule")} error={fields.newPassword} required />
            <TextField label={t("password.confirm")} name="confirmPassword" type="password" autoComplete="new-password" maxLength={72} error={fields.confirmPassword} required />
            <div className={styles.actions}>
              <Button type="submit" appearance="primary" loading={saving}>
                {t("password.submit")}
              </Button>
            </div>
          </form>
        </>
      ) : (
        <p className={styles.muted}>{t("password.githubOnly")}</p>
      )}
    </section>
  );
}
