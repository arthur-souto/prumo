"use client";

import { useRouter } from "next/navigation";
import { useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/Alert";
import { Button } from "@/components/ui/Button";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Select } from "@/components/ui/Select";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useI18n } from "@/i18n/client";
import { dateLocale } from "@/i18n/core";
import type { PersonalAccessToken, TokenScope } from "@/lib/board-types";
import { sendJson } from "@/lib/client";
import { copyText } from "@/lib/clipboard";
import { formatDate } from "@/lib/workspace-types";
import styles from "../workspaces/[id]/workspace.module.css";

type Created = { token: string; details: PersonalAccessToken };

type Expiry = "30" | "90" | "never";

export function PersonalAccessTokenSettings({ tokens }: { tokens: PersonalAccessToken[] }) {
  const router = useRouter();
  const toast = useToast();
  const { t, locale } = useI18n();
  const [name, setName] = useState("");
  const [scope, setScope] = useState<TokenScope>("READ");
  const [expiry, setExpiry] = useState<Expiry>("90");
  const [created, setCreated] = useState<string>();
  const [revoking, setRevoking] = useState<PersonalAccessToken>();
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  const date = (iso: string | null) => (iso ? formatDate(iso, dateLocale(locale)) : t("personalTokens.never"));

  async function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBusy(true);
    setError(undefined);
    const result = await sendJson<Created>("/api/users/me/tokens", "POST", {
      name,
      scope,
      expiresInDays: expiry === "never" ? null : Number(expiry),
    });
    setBusy(false);

    if (!result.ok || !result.data) {
      setError(errorMessage(t, result.code, result.reason));
      return;
    }

    setCreated(result.data.token);
    setName("");
    router.refresh();
  }

  async function copy(token: string) {
    const copied = await copyText(Promise.resolve(token));
    toast({ tone: copied ? "success" : "danger", title: t(copied ? "personalTokens.copied" : "personalTokens.copyFailed") });
  }

  async function revoke() {
    if (!revoking) {
      return;
    }

    setBusy(true);
    const result = await sendJson(`/api/users/me/tokens/${encodeURIComponent(revoking.id)}`, "DELETE");
    setBusy(false);
    setRevoking(undefined);

    if (!result.ok) {
      setError(errorMessage(t, result.code, result.reason));
      return;
    }

    router.refresh();
  }

  return (
    <section className={styles.card}>
      <h2 className={styles.cardTitle}>{t("personalTokens.title")}</h2>
      <div className={styles.stack}>
        <p className={styles.hint}>{t("personalTokens.lead")}</p>
        {error ? <Alert>{error}</Alert> : null}

        {created ? (
          <div className={styles.stack} role="status">
            <p className={styles.hint}>{t("personalTokens.copyNow")}</p>
            <code data-testid="new-token">{created}</code>
            <div className={styles.inline}>
              <Button appearance="subtle" onClick={() => copy(created)}>
                {t("personalTokens.copy")}
              </Button>
              <Button appearance="subtle" onClick={() => setCreated(undefined)}>
                {t("personalTokens.done")}
              </Button>
            </div>
          </div>
        ) : null}

        <form className={styles.inline} onSubmit={create}>
          <TextField
            label={t("personalTokens.name")}
            value={name}
            maxLength={80}
            onChange={(event) => setName(event.target.value)}
            required
          />
          <Select aria-label={t("personalTokens.scope")} value={scope} onChange={(event) => setScope(event.target.value as TokenScope)}>
            <option value="READ">{t("personalTokens.scopeRead")}</option>
            <option value="WRITE">{t("personalTokens.scopeWrite")}</option>
          </Select>
          <Select
            aria-label={t("personalTokens.expiry")}
            value={expiry}
            onChange={(event) => setExpiry(event.target.value as Expiry)}
          >
            <option value="30">{t("personalTokens.days30")}</option>
            <option value="90">{t("personalTokens.days90")}</option>
            <option value="never">{t("personalTokens.noExpiry")}</option>
          </Select>
          <Button type="submit" appearance="primary" loading={busy} className={styles.noWrap}>
            {t("personalTokens.create")}
          </Button>
        </form>

        {tokens.length === 0 ? <p className={styles.hint}>{t("personalTokens.empty")}</p> : null}
        {tokens.map((token) => (
          <div key={token.id} className={styles.row}>
            <span className={styles.rowTitle}>
              {token.name} · …{token.hint} · {token.scope === "READ" ? t("personalTokens.scopeRead") : t("personalTokens.scopeWrite")}
            </span>
            <span className={styles.hint}>
              {t("personalTokens.details", {
                created: date(token.createdAt),
                lastUsed: date(token.lastUsedAt),
                expires: date(token.expiresAt),
              })}
            </span>
            {token.revokedAt ? (
              <span className={styles.hint}>{t("personalTokens.revoked")}</span>
            ) : (
              <Button appearance="subtle" onClick={() => setRevoking(token)}>
                {t("personalTokens.revoke")}
              </Button>
            )}
          </div>
        ))}
      </div>

      <ConfirmDialog
        open={revoking !== undefined}
        title={t("personalTokens.revokeTitle")}
        description={t("personalTokens.revokeDescription", { name: revoking?.name ?? "" })}
        confirmLabel={t("personalTokens.revoke")}
        cancelLabel={t("personalTokens.cancel")}
        busy={busy}
        onConfirm={revoke}
        onCancel={() => setRevoking(undefined)}
      />
    </section>
  );
}
