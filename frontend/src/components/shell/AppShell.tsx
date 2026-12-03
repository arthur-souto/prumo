"use client";

import { usePathname, useRouter } from "next/navigation";
import { useEffect, useMemo, useState, type ReactNode } from "react";
import { useT } from "@/i18n/client";
import { PERMISSION_DENIED_EVENT } from "@/lib/client";
import { can } from "@/lib/permissions";
import { PermissionsProvider } from "@/lib/permissions-context";
import { RealtimeProvider } from "@/lib/realtime/RealtimeProvider";
import { PresenceProvider } from "@/lib/realtime/presence";
import { Sidebar, type NavKey, type WorkspaceRef } from "./Sidebar";
import { Topbar, type Crumb } from "./Topbar";
import styles from "./shell.module.css";

const COLLAPSE_KEY = "prumo_sidebar_collapsed";
const WORKSPACE_PATH = /^\/workspaces\/([^/]+)(?:\/([^/]+))?/;

type AppShellProps = {
  user: { id?: string; name: string; email: string; avatarUrl?: string | null };
  workspaces: WorkspaceRef[];
  children: ReactNode;
};

export function AppShell({ user, workspaces, children }: AppShellProps) {
  const t = useT();
  const pathname = usePathname();
  const router = useRouter();
  const [collapsed, setCollapsed] = useState(false);
  const [menuOpen, setMenuOpen] = useState(false);

  const { workspace, active, crumbs, scroll } = useMemo(() => {
    const match = WORKSPACE_PATH.exec(pathname);

    if (!match) {
      const section = pathname.startsWith("/settings") ? "settings" : pathname.startsWith("/docs") ? "docs" : "home";
      const label = { settings: t("settings.title"), docs: t("docs.title"), home: t("nav.workspaces") }[section];

      return {
        workspace: null,
        active: section as NavKey,
        crumbs: [{ label }] as Crumb[],
        scroll: true,
      };
    }

    const found = workspaces.find((candidate) => candidate.id === match[1]) ?? null;
    const section = match[2];
    /* A subtask opens from the board, so it keeps the board entry highlighted (but, unlike the board, its page scrolls). */
    const key: NavKey =
      section === "board" || section === "backlog" || section === "sprints" || section === "repositories" || section === "members"
        ? section
        : section === "subtasks"
          ? "board"
          : "workspaceSettings";
    const title = t(`nav.${key}`);

    return {
      workspace: found,
      active: key,
      crumbs: [
        { label: t("nav.workspaces"), href: "/" },
        ...(found ? [{ label: found.name, href: `/workspaces/${found.id}/board` }] : []),
        { label: title },
      ] as Crumb[],
      scroll: section !== "board",
    };
  }, [pathname, workspaces, t]);

  useEffect(() => {
    try {
      setCollapsed(localStorage.getItem(COLLAPSE_KEY) === "1");
    } catch {
      /* storage unavailable: start expanded */
    }
  }, []);

  useEffect(() => {
    setMenuOpen(false);
  }, [pathname]);

  /* A refused action means the role changed since the page loaded: refetch it so the interface shows the new permissions. */
  useEffect(() => {
    const refresh = () => router.refresh();

    window.addEventListener(PERMISSION_DENIED_EVENT, refresh);
    return () => window.removeEventListener(PERMISSION_DENIED_EVENT, refresh);
  }, [router]);

  useEffect(() => {
    if (!menuOpen) return;

    function onKey(event: KeyboardEvent) {
      if (event.key === "Escape") setMenuOpen(false);
    }

    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [menuOpen]);

  function toggle() {
    setCollapsed((current) => {
      try {
        localStorage.setItem(COLLAPSE_KEY, current ? "0" : "1");
      } catch {
        /* the toggle still works for this visit */
      }
      return !current;
    });
  }

  return (
    <Live workspaceId={workspace?.id} userId={user.id}>
      <div className={`${styles.app} ${collapsed ? styles.collapsed : ""} ${menuOpen ? styles.menuOpen : ""} ${styles.appFill}`}>
        <Topbar
          user={user}
          workspaceId={workspace?.id}
          role={workspace?.role}
          canCreate={!workspace || can(workspace.permissions, "EDIT_STORIES")}
          crumbs={crumbs}
          onOpenMenu={() => setMenuOpen(true)}
        />
        <div className={styles.body}>
          <Sidebar
            workspaces={workspaces}
            workspace={workspace}
            active={active}
            collapsed={collapsed}
            onToggle={toggle}
            onNavigate={() => setMenuOpen(false)}
          />
          <button type="button" className={styles.scrim} tabIndex={-1} aria-hidden="true" onClick={() => setMenuOpen(false)} />
          <main className={`${styles.main} ${styles.mainFill} ${scroll ? styles.mainScroll : ""}`}>
            <PermissionsProvider permissions={workspace?.permissions ?? []}>{children}</PermissionsProvider>
          </main>
        </div>
      </div>
    </Live>
  );
}

/**
 * Inside a workspace, the whole shell (the top bar's presence avatars included) shares one real-time channel and one
 * presence state for this tab; elsewhere there is none.
 */
function Live({ workspaceId, userId, children }: { workspaceId?: string; userId?: string; children: ReactNode }) {
  if (!workspaceId) return <>{children}</>;

  return (
    <RealtimeProvider key={workspaceId} workspaceId={workspaceId} userId={userId ?? null}>
      <PresenceProvider workspaceId={workspaceId}>{children}</PresenceProvider>
    </RealtimeProvider>
  );
}
