"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useSyncExternalStore, useTransition } from "react";
import { Alert } from "@/components/ui/Alert";
import { Button } from "@/components/ui/Button";
import { Lozenge } from "@/components/ui/Lozenge";
import { useToast } from "@/components/ui/Toast";
import { useI18n } from "@/i18n/client";
import type { McpOverview } from "@/lib/board-types";
import { copyText } from "@/lib/clipboard";
import styles from "../workspaces/[id]/workspace.module.css";
import { AgentNetwork } from "./AgentNetwork";
import layout from "./agents.module.css";

const REFRESH_MS = 15_000;

const noSubscription = () => () => {};

export function AgentsView({ overview }: { overview: McpOverview | null }) {
  const router = useRouter();
  const toast = useToast();
  const { t } = useI18n();
  const [refreshing, startRefresh] = useTransition();
  // the address agents use is wherever this page was opened; the server render does not know it
  const origin = useSyncExternalStore(noSubscription, () => window.location.origin, () => "");
  const endpoint = `${origin}/mcp`;

  // the diagram follows agents as they connect, while someone is looking at it
  useEffect(() => {
    const timer = window.setInterval(() => {
      if (document.visibilityState === "visible") router.refresh();
    }, REFRESH_MS);
    return () => window.clearInterval(timer);
  }, [router]);

  async function copy() {
    const copied = await copyText(Promise.resolve(endpoint));
    toast({ tone: copied ? "success" : "danger", title: t(copied ? "mcp.copied" : "mcp.copyFailed") });
  }

  return (
    <div className={layout.sections}>
      <section className={styles.card}>
        <h2 className={styles.cardTitle}>{t("mcp.connect")}</h2>
        <div className={layout.connect}>
          <div className={styles.row}>
            <div className={styles.rowMain}>
              <span className={styles.rowMeta}>{t("mcp.address")}</span>
              <code data-testid="mcp-endpoint">{endpoint}</code>
            </div>
            <Button appearance="subtle" onClick={copy}>
              {t("mcp.copy")}
            </Button>
          </div>
          <p className={styles.hint}>
            <Link href="/settings">{t("mcp.createToken")}</Link> · <Link href="/docs#mcp">{t("mcp.howTo")}</Link>
          </p>
        </div>
      </section>

      {overview === null ? (
        <Alert>{t("mcp.unavailable")}</Alert>
      ) : (
        <>
          <section className={styles.card}>
            <h2 className={styles.cardTitle}>{t("mcp.connections")}</h2>
            <div className={styles.stack}>
              <AgentNetwork connections={overview.connections} />
              <div className={styles.actions}>
                <Button appearance="subtle" loading={refreshing} onClick={() => startRefresh(() => router.refresh())}>
                  {t("mcp.refresh")}
                </Button>
              </div>
            </div>
          </section>

          <section className={styles.card}>
            <h2 className={styles.cardTitle}>{t("mcp.tools", { count: overview.tools.length })}</h2>
            <div className={layout.tools}>
              {overview.tools.map((tool) => (
                <div key={tool.name} className={styles.row}>
                  <div className={styles.rowMain}>
                    <code className={styles.rowTitle}>{tool.name}</code>
                    <span className={styles.rowMeta} lang="en">
                      {tool.description}
                    </span>
                    {tool.parameters.length > 0 ? (
                      <span className={styles.rowMeta}>
                        {t("mcp.parameters", {
                          list: tool.parameters.map((parameter) => `${parameter.name}${parameter.required ? "" : "?"}`).join(", "),
                        })}
                      </span>
                    ) : null}
                  </div>
                  {tool.readOnly ? <Lozenge tone="blue">{t("mcp.readOnly")}</Lozenge> : null}
                </div>
              ))}
            </div>
          </section>
        </>
      )}
    </div>
  );
}
