"use client";

import { Check, Copy, Link2, RefreshCw, Trash2 } from "lucide-react";
import { useCallback, useEffect, useRef, useState, type FormEvent } from "react";
import { Alert } from "@/components/ui/Alert";
import { Badge } from "@/components/ui/Badge";
import { Button } from "@/components/ui/Button";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Select } from "@/components/ui/Select";
import { TextField } from "@/components/ui/TextField";
import { useToast } from "@/components/ui/Toast";
import { dateLocale } from "@/i18n/core";
import { errorMessage, useI18n } from "@/i18n/client";
import { sendJson } from "@/lib/client";
import { inviteLink, type Invite, type InviteRole, type IssuedInvite } from "@/lib/invite-types";
import { formatDate } from "@/lib/workspace-types";
import styles from "./invites.module.css";
import workspace from "./workspace.module.css";

type Fresh = { inviteId: string; link: string; expiresAt: string };

export function MemberInvites({ workspaceId }: { workspaceId: string }) {
  const { t, locale } = useI18n();
  const toast = useToast();
  const base = `/api/workspaces/${workspaceId}/members/invites`;
  const [invites, setInvites] = useState<Invite[]>([]);
  const [status, setStatus] = useState<"loading" | "ready" | "failed">("loading");
  const [email, setEmail] = useState("");
  const [role, setRole] = useState<InviteRole>("MEMBER");
  const [creating, setCreating] = useState(false);
  const [error, setError] = useState<string>();
  const [fields, setFields] = useState<Record<string, string>>({});
  const [fresh, setFresh] = useState<Fresh>();
  const [copied, setCopied] = useState<"copied" | "failed">();
  const [busyId, setBusyId] = useState<string>();
  const [revoking, setRevoking] = useState<Invite>();
  const [actionError, setActionError] = useState<string>();
  const linkRef = useRef<HTMLInputElement>(null);

  const load = useCallback(
    () =>
      sendJson<Invite[]>(base, "GET").then((result) => {
        if (result.ok && result.data) {
          setInvites(result.data);
          setStatus("ready");
          return;
        }

        setStatus("failed");
      }),
    [base],
  );

  useEffect(() => {
    void load();
  }, [load]);

  function reload() {
    setStatus("loading");
    return load();
  }

  useEffect(() => {
    if (fresh) {
      linkRef.current?.focus();
      linkRef.current?.select();
    }
  }, [fresh]);

  function show(issued: IssuedInvite) {
    setFresh({ inviteId: issued.invite.id, link: inviteLink(window.location.origin, issued.token), expiresAt: issued.invite.expiresAt });
    setCopied(undefined);
  }

  async function onCreate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setCreating(true);
    setError(undefined);
    setFields({});

    const result = await sendJson<IssuedInvite>(base, "POST", { email: email.trim() || null, role });

    setCreating(false);

    if (result.ok && result.data) {
      const issued = result.data;
      setInvites((current) => [issued.invite, ...current]);
      setEmail("");
      show(issued);
      return;
    }

    setFields(result.fields);
    if (Object.keys(result.fields).length === 0) {
      setError(result.code === "conflict" ? t("invites.conflict") : errorMessage(t, result.code));
    }
  }

  async function onReissue(invite: Invite) {
    setBusyId(invite.id);
    setActionError(undefined);

    const result = await sendJson<IssuedInvite>(`${base}/${invite.id}/reissue`, "POST");

    setBusyId(undefined);

    if (result.ok && result.data) {
      const issued = result.data;
      setInvites((current) => current.map((item) => (item.id === issued.invite.id ? issued.invite : item)));
      show(issued);
      return;
    }

    setActionError(result.code === "conflict" ? t("invites.closed") : errorMessage(t, result.code));
    if (result.code === "conflict") void reload();
  }

  async function onRevoke() {
    if (!revoking) return;
    const invite = revoking;
    setBusyId(invite.id);
    setActionError(undefined);

    const result = await sendJson(`${base}/${invite.id}`, "DELETE");

    setBusyId(undefined);
    setRevoking(undefined);

    if (result.ok) {
      setInvites((current) => current.filter((item) => item.id !== invite.id));
      setFresh((current) => (current?.inviteId === invite.id ? undefined : current));
      toast({ tone: "success", title: t("invites.revoked") });
      return;
    }

    setActionError(result.code === "conflict" ? t("invites.closed") : errorMessage(t, result.code));
    if (result.code === "conflict") void reload();
  }

  async function onCopy() {
    if (!fresh) return;

    try {
      await navigator.clipboard.writeText(fresh.link);
      setCopied("copied");
    } catch {
      linkRef.current?.select();
      setCopied("failed");
    }
  }

  const when = (iso: string) => formatDate(iso, dateLocale(locale));

  return (
    <section className={workspace.card} aria-labelledby="invites-title">
      <h2 id="invites-title" className={workspace.cardTitle}>
        {t("invites.title")}
      </h2>
      <p className={styles.lead}>{t("invites.lead")}</p>

      <form className={styles.form} onSubmit={onCreate} noValidate>
        {error ? <Alert>{error}</Alert> : null}
        <div className={styles.fields}>
          <TextField
            label={t("invites.email")}
            name="email"
            type="email"
            autoComplete="off"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            placeholder={t("invites.emailPlaceholder")}
            hint={t("invites.emailHint")}
            error={fields.email}
            maxLength={255}
          />
          <div className={styles.role}>
            <label className={styles.label} htmlFor="invite-role">
              {t("invites.role")}
            </label>
            <Select id="invite-role" name="role" value={role} onChange={(event) => setRole(event.target.value as InviteRole)}>
              <option value="MEMBER">{t("workspaces.roles.MEMBER")}</option>
              <option value="ADMIN">{t("workspaces.roles.ADMIN")}</option>
              <option value="VIEWER">{t("workspaces.roles.VIEWER")}</option>
            </Select>
          </div>
        </div>
        <div className={workspace.actions}>
          <Button type="submit" appearance="primary" loading={creating} icon={<Link2 size={16} aria-hidden="true" />}>
            {t("invites.create")}
          </Button>
        </div>
      </form>

      {fresh ? (
        <div className={styles.fresh}>
          <div className={styles.linkRow}>
            <TextField ref={linkRef} label={t("invites.link")} value={fresh.link} readOnly onFocus={(event) => event.currentTarget.select()} />
            <Button
              type="button"
              appearance="secondary"
              onClick={onCopy}
              icon={copied === "copied" ? <Check size={16} aria-hidden="true" /> : <Copy size={16} aria-hidden="true" />}
            >
              {t("invites.copy")}
            </Button>
          </div>
          <p className={styles.hint}>{t("invites.onlyNow", { date: when(fresh.expiresAt) })}</p>
          <p className={styles.status} aria-live="polite" role="status">
            {copied === "copied" ? t("invites.copied") : copied === "failed" ? t("invites.copyFailed") : ""}
          </p>
        </div>
      ) : null}

      <h3 className={styles.subtitle}>{t("invites.pending")}</h3>
      {actionError ? <Alert>{actionError}</Alert> : null}

      {status === "loading" ? (
        <p className={styles.muted} role="status">
          {t("invites.loading")}
        </p>
      ) : status === "failed" ? (
        <div className={styles.failed}>
          <Alert>{t("invites.failed")}</Alert>
          <Button
            size="sm"
            onClick={() => void reload()}
          >
            {t("common.retry")}
          </Button>
        </div>
      ) : invites.length === 0 ? (
        <p className={styles.muted}>{t("invites.empty")}</p>
      ) : (
        <ul className={styles.list}>
          {invites.map((invite) => {
            const who = invite.email ?? t("invites.anyone");
            const expired = invite.state === "EXPIRED";

            return (
              <li key={invite.id} className={styles.item}>
                <div className={styles.info}>
                  <span className={styles.who}>{who}</span>
                  <span className={styles.meta}>
                    <Badge tone={invite.role === "ADMIN" ? "primary" : "neutral"}>{t(`workspaces.roles.${invite.role}`)}</Badge>
                    {expired ? <Badge tone="warning">{t("invites.expired")}</Badge> : null}
                    <span>{t("invites.invitedBy", { name: invite.invitedByName ?? t("invites.removedUser") })}</span>
                    <span>{t(expired ? "invites.expiredOn" : "invites.expiresOn", { date: when(invite.expiresAt) })}</span>
                  </span>
                </div>
                <div className={styles.itemActions}>
                  <Button
                    size="sm"
                    appearance="subtle"
                    loading={busyId === invite.id && !revoking}
                    disabled={busyId !== undefined}
                    onClick={() => void onReissue(invite)}
                    icon={<RefreshCw size={14} aria-hidden="true" />}
                    aria-label={t("invites.reissueFor", { who })}
                  >
                    {t("invites.reissue")}
                  </Button>
                  <Button
                    size="sm"
                    appearance="subtle"
                    disabled={busyId !== undefined}
                    onClick={() => setRevoking(invite)}
                    icon={<Trash2 size={14} aria-hidden="true" />}
                    aria-label={t("invites.revokeFor", { who })}
                  >
                    {t("invites.revoke")}
                  </Button>
                </div>
              </li>
            );
          })}
        </ul>
      )}

      <ConfirmDialog
        open={revoking !== undefined}
        title={t("invites.revokeTitle")}
        description={t("invites.revokeLead", { who: revoking?.email ?? t("invites.anyone") })}
        confirmLabel={t("invites.revoke")}
        busy={busyId !== undefined}
        onConfirm={() => void onRevoke()}
        onCancel={() => setRevoking(undefined)}
      />
    </section>
  );
}
