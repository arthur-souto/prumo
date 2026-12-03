"use client";

import { LogOut, UserMinus } from "lucide-react";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { Alert } from "@/components/ui/Alert";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { ConfirmDialog } from "@/components/ui/ConfirmDialog";
import { Lozenge } from "@/components/ui/Lozenge";
import { Select } from "@/components/ui/Select";
import { Skeleton } from "@/components/ui/Skeleton";
import { useToast } from "@/components/ui/Toast";
import { dateLocale, type Translate } from "@/i18n/core";
import { errorMessage, useI18n } from "@/i18n/client";
import type { Member, Repository } from "@/lib/board-types";
import { sendJson, type ApiResult } from "@/lib/client";
import { useCan } from "@/lib/permissions-context";
import type { WorkspaceRole } from "@/lib/workspace-types";
import { formatDate } from "@/lib/workspace-types";
import { RoleHistory } from "./RoleHistory";
import styles from "./members.module.css";

const ROLES: WorkspaceRole[] = ["OWNER", "ADMIN", "MEMBER", "VIEWER"];
/** The roles an admin can give: never OWNER, which only comes from creating the workspace. */
const ASSIGNABLE: WorkspaceRole[] = ["ADMIN", "MEMBER", "VIEWER"];
/** Rules the server explains with a stable code; anything else falls back to the generic messages. */
const RULES = ["OWNER_PROTECTED", "OWNER_CANNOT_LEAVE", "LAST_ADMIN"] as const;

type MembersTableProps = {
  workspaceId: string;
  workspaceName: string;
  userId: string;
  /** The viewer's role, only to tell the owner (who cannot leave) apart. What they may do comes from the permissions. */
  role: WorkspaceRole;
};

function failure(t: Translate, result: ApiResult<unknown>) {
  const rule = RULES.find((code) => code === result.reason);
  return rule ? t(`members.rules.${rule}`) : errorMessage(t, result.code, result.reason);
}

/**
 * The members of the workspace, with e-mail, role and join date. With MANAGE_MEMBERS (owners and admins) each role is
 * a selector and people can be removed (never the owner, never themselves: that is leaving); everyone else sees the
 * role as a badge. Anyone but the owner leaves the workspace. The server decides; this only hides what it would refuse
 * and shows its reasons.
 */
export function MembersTable({ workspaceId, workspaceName, userId, role }: MembersTableProps) {
  const { t, locale } = useI18n();
  const toast = useToast();
  const router = useRouter();
  const base = `/api/workspaces/${workspaceId}/members`;
  const [members, setMembers] = useState<Member[]>([]);
  const [repositories, setRepositories] = useState<Repository[]>([]);
  const [status, setStatus] = useState<"loading" | "ready" | "failed">("loading");
  const [removing, setRemoving] = useState<Member>();
  const [leaving, setLeaving] = useState(false);
  const [busy, setBusy] = useState(false);
  const [changing, setChanging] = useState<string>();
  const [historyVersion, setHistoryVersion] = useState(0);
  const [error, setError] = useState<string>();
  const [announcement, setAnnouncement] = useState("");
  const canManage = useCan()("MANAGE_MEMBERS");

  const load = useCallback(
    () =>
      sendJson<Member[]>(base, "GET").then((result) => {
        if (result.ok && result.data) {
          setMembers(result.data);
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

  useEffect(() => {
    void sendJson<Repository[]>(`/api/workspaces/${workspaceId}/repositories`, "GET").then((result) => {
      if (result.ok && result.data) setRepositories(result.data);
    });
  }, [workspaceId]);

  /** Repositories that sync with this person's token, and stop syncing once they are out of the workspace. */
  function connectedBy(memberId: string) {
    return repositories.filter((repository) => repository.connectedBy === memberId).length;
  }

  function withRepositories(lead: string, key: "members.removeRepositories" | "members.leaveRepositories", memberId: string, name = "") {
    const count = connectedBy(memberId);
    return count === 0 ? lead : `${lead} ${t(key, { count, name })}`;
  }

  async function remove() {
    if (!removing) return;

    const target = removing;
    setBusy(true);
    setError(undefined);
    const result = await sendJson<null>(`${base}/${target.id}`, "DELETE");
    setBusy(false);
    setRemoving(undefined);

    if (!result.ok) {
      setError(failure(t, result));
      await load();
      return;
    }

    setMembers((current) => current.filter((member) => member.id !== target.id));
    setAnnouncement(t("members.removed", { name: target.name }));
    toast({ tone: "success", title: t("members.removed", { name: target.name }) });
    router.refresh();
    await load();
  }

  async function changeRole(member: Member, next: WorkspaceRole) {
    setChanging(member.id);
    setError(undefined);
    const result = await sendJson<Member>(`${base}/${member.id}/role`, "PUT", { role: next });
    setChanging(undefined);

    if (!result.ok) {
      const message = failure(t, result);
      setError(message);
      setAnnouncement(message);
      await load();
      return;
    }

    const done = t("members.roleChanged", { name: member.name, role: t(`workspaces.roles.${next}`) });
    setMembers((current) => current.map((candidate) => (candidate.id === member.id ? { ...candidate, role: next } : candidate)));
    setAnnouncement(done);
    setHistoryVersion((current) => current + 1);
    toast({ tone: "success", title: done });
    /* The change can be the viewer's own (an admin stepping down), so the shell and the pages refetch the permissions. */
    router.refresh();
    await load();
  }

  async function leave() {
    setBusy(true);
    setError(undefined);
    const result = await sendJson<null>(`${base}/me`, "DELETE");

    if (!result.ok) {
      setBusy(false);
      setLeaving(false);
      setError(failure(t, result));
      return;
    }

    toast({ tone: "success", title: t("members.left", { name: workspaceName }) });
    router.push("/");
    router.refresh();
  }

  const sorted = [...members].sort((a, b) => ROLES.indexOf(a.role) - ROLES.indexOf(b.role) || a.name.localeCompare(b.name));

  return (
    <section className={styles.card} aria-labelledby="members-title" aria-busy={status === "loading"}>
      <h2 id="members-title" className={styles.title}>
        {status === "ready" ? t("members.title", { count: members.length }) : t("members.heading")}
      </h2>

      {status === "loading" ? (
        <div className={styles.loading} aria-label={t("members.loading")} role="status">
          <Skeleton height="2.25rem" />
          <Skeleton height="2.25rem" />
          <Skeleton height="2.25rem" />
        </div>
      ) : null}

      {status === "failed" ? (
        <div className={styles.failed}>
          <Alert>{t("members.loadFailed")}</Alert>
          <Button size="sm" onClick={() => void load()}>
            {t("members.retry")}
          </Button>
        </div>
      ) : null}

      {status === "ready" && members.length === 0 ? <p className={styles.empty}>{t("members.empty")}</p> : null}

      {status === "ready" && members.length > 0 ? (
        <div className={styles.tableWrap}>
          <table className={styles.table}>
            <caption className={styles.srOnly}>{t("members.caption", { name: workspaceName })}</caption>
            <thead>
              <tr>
                <th scope="col">{t("members.columns.person")}</th>
                <th scope="col">{t("members.columns.email")}</th>
                <th scope="col">{t("members.columns.role")}</th>
                <th scope="col">{t("members.columns.joined")}</th>
                {canManage ? (
                  <th scope="col">
                    <span className={styles.srOnly}>{t("members.columns.actions")}</span>
                  </th>
                ) : null}
              </tr>
            </thead>
            <tbody>
              {sorted.map((member) => {
                const removable = canManage && member.role !== "OWNER" && member.id !== userId;

                return (
                  <tr key={member.id}>
                    <th scope="row" className={styles.person}>
                      <Avatar name={member.name} seed={member.id} src={member.avatarUrl} size="sm" />
                      <span className={styles.name}>
                        {member.name}
                        {member.id === userId ? <span className={styles.you}> {t("members.you")}</span> : null}
                      </span>
                    </th>
                    <td className={styles.email}>
                      <a href={`mailto:${member.email}`}>{member.email}</a>
                    </td>
                    <td>
                      {canManage && member.role !== "OWNER" ? (
                        <Select
                          compact
                          aria-label={t("members.roleFor", { name: member.name })}
                          value={member.role}
                          disabled={changing !== undefined}
                          aria-busy={changing === member.id}
                          onChange={(event) => void changeRole(member, event.target.value as WorkspaceRole)}
                        >
                          {ASSIGNABLE.map((candidate) => (
                            <option key={candidate} value={candidate}>
                              {t(`workspaces.roles.${candidate}`)}
                            </option>
                          ))}
                        </Select>
                      ) : (
                        <Lozenge tone={member.role === "OWNER" ? "blue" : "neutral"}>
                          {t(`workspaces.roles.${member.role}`)}
                          {canManage ? <span className={styles.srOnly}> ({t("members.roleOwnerHint")})</span> : null}
                        </Lozenge>
                      )}
                    </td>
                    <td>
                      <time dateTime={member.joinedAt}>{formatDate(member.joinedAt, dateLocale(locale))}</time>
                    </td>
                    {canManage ? (
                      <td className={styles.actions}>
                        {removable ? (
                          <Button
                            size="sm"
                            appearance="subtle"
                            icon={<UserMinus size={14} aria-hidden="true" />}
                            aria-label={t("members.remove", { name: member.name })}
                            onClick={() => setRemoving(member)}
                          >
                            {t("members.removeShort")}
                          </Button>
                        ) : null}
                      </td>
                    ) : null}
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      ) : null}

      {error ? <Alert>{error}</Alert> : null}
      <p className={styles.srOnly} role="status" aria-live="polite">
        {announcement}
      </p>

      {canManage ? <RoleHistory workspaceId={workspaceId} version={historyVersion} /> : null}

      <div className={styles.leave}>
        {role === "OWNER" ? (
          <p className={styles.leaveHint}>{t("members.ownerCannotLeave")}</p>
        ) : (
          <>
            <p className={styles.leaveHint}>{t("members.leaveHint")}</p>
            <Button appearance="danger" icon={<LogOut size={14} aria-hidden="true" />} onClick={() => setLeaving(true)}>
              {t("members.leave")}
            </Button>
          </>
        )}
      </div>

      <ConfirmDialog
        open={removing !== undefined}
        title={t("members.removeTitle", { name: removing?.name ?? "" })}
        description={withRepositories(t("members.removeLead", { name: removing?.name ?? "" }), "members.removeRepositories", removing?.id ?? "", removing?.name)}
        confirmLabel={t("members.removeShort")}
        busy={busy}
        onConfirm={() => void remove()}
        onCancel={() => setRemoving(undefined)}
      />
      <ConfirmDialog
        open={leaving}
        title={t("members.leaveTitle", { name: workspaceName })}
        description={withRepositories(t("members.leaveLead"), "members.leaveRepositories", userId)}
        confirmLabel={t("members.leave")}
        busy={busy}
        onConfirm={() => void leave()}
        onCancel={() => setLeaving(false)}
      />
    </section>
  );
}
