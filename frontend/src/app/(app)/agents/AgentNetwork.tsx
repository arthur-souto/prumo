"use client";

import { Bot, CodeXml, Gem, MousePointer2, Search, Sparkles, SquareTerminal, Waypoints, X, type LucideIcon } from "lucide-react";
import { useEffect, useState, type CSSProperties } from "react";
import { IconButton } from "@/components/ui/IconButton";
import { useI18n } from "@/i18n/client";
import { dateLocale } from "@/i18n/core";
import { agentLabel } from "@/lib/mcp-clients";
import { connectionStatus, keyed, networkLayout, type Connection, type ConnectionStatus } from "./network";
import styles from "./network.module.css";

const ICONS: Record<string, LucideIcon> = {
  "Claude Code": SquareTerminal,
  Claude: Sparkles,
  Codex: CodeXml,
  Cursor: MousePointer2,
  "Gemini CLI": Gem,
  "VS Code (Copilot)": CodeXml,
  "MCP Inspector": Search,
};

const STATUS_TEXT = { recent: "mcp.statusRecent", idle: "mcp.statusIdle", revoked: "mcp.statusRevoked" } as const;
const STATUS_HINT = { recent: "mcp.hintRecent", idle: "mcp.hintIdle", revoked: "mcp.hintRevoked" } as const;
const STATUSES: ConnectionStatus[] = ["recent", "idle", "revoked"];
const LEAVE_MS = 400;

type Node = { key: string; connection: Connection; leaving?: boolean };

/** The nodes to draw: those of the latest answer, plus the ones that just went away while they fade out. */
function useNodes(connections: Connection[]) {
  const [state, setState] = useState<{ source: Connection[]; nodes: Node[] }>(() => ({ source: connections, nodes: keyed(connections) }));

  if (state.source !== connections) {
    const next: Node[] = keyed(connections);
    const gone = state.nodes
      .filter((node) => !node.leaving && !next.some((other) => other.key === node.key))
      .map((node) => ({ ...node, leaving: true }));
    setState({ source: connections, nodes: [...next, ...gone] });
  }

  const leaving = state.nodes.some((node) => node.leaving);

  useEffect(() => {
    if (!leaving) return;

    const timer = window.setTimeout(
      () => setState((current) => ({ ...current, nodes: current.nodes.filter((node) => !node.leaving) })),
      LEAVE_MS,
    );
    return () => window.clearTimeout(timer);
  }, [leaving]);

  return state.nodes;
}

export function AgentNetwork({ connections }: { connections: Connection[] }) {
  const { t, locale } = useI18n();
  const nodes = useNodes(connections);
  const [hovered, setHovered] = useState<string>();
  const [selectedKey, setSelectedKey] = useState<string>();
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, []);

  const { height, positions } = networkLayout(nodes.length);
  const selected = nodes.find((node) => node.key === selectedKey && !node.leaving);
  const focus = hovered ?? selected?.key;
  const centre = height / 2;

  const dateTime = (iso: string) => new Date(iso).toLocaleString(dateLocale(locale), { dateStyle: "medium", timeStyle: "short" });

  return (
    <div
      className={styles.network}
      onKeyDown={(event) => {
        if (event.key === "Escape") setSelectedKey(undefined);
      }}
    >
      <div className={styles.canvas} style={{ "--height": `${height}px` } as CSSProperties} data-focus={focus ? "" : undefined}>
        <svg className={styles.links} viewBox={`0 0 100 ${height}`} preserveAspectRatio="none" aria-hidden="true">
          {nodes.map((node, index) => {
            const { x, y } = positions[index];
            const middle = (x + 50) / 2;
            // drawn from the agent to the server: the moving dashes follow that direction
            const path = `M ${x} ${y} C ${middle} ${y}, ${middle} ${centre}, 50 ${centre}`;

            return (
              <g
                key={node.key}
                className={styles.link}
                data-status={connectionStatus(node.connection, now)}
                data-focused={focus === node.key ? "" : undefined}
                data-leaving={node.leaving ? "" : undefined}
              >
                <path className={styles.wire} d={path} />
                <path className={styles.flow} d={path} />
              </g>
            );
          })}
        </svg>

        <div className={styles.hub}>
          <span className={styles.pulse} aria-hidden="true" />
          <span className={styles.core}>
            <Waypoints size={26} aria-hidden="true" />
            <strong>MCP</strong>
            <span>Prumo</span>
          </span>
        </div>

        <ul className={styles.nodes} aria-label={t("mcp.connections")}>
          {nodes.map((node, index) => {
            const { connection } = node;
            const status = connectionStatus(connection, now);
            const label = agentLabel(connection.clientName);
            const Icon = ICONS[label] ?? Bot;

            return (
              <li
                key={node.key}
                className={styles.slot}
                style={{ "--x": `${positions[index].x}%`, "--y": `${(positions[index].y / height) * 100}%` } as CSSProperties}
                data-leaving={node.leaving ? "" : undefined}
              >
                <button
                  type="button"
                  className={styles.node}
                  data-status={status}
                  aria-label={`${label}, ${t(STATUS_TEXT[status])}, ${connection.tokenName}`}
                  data-focused={focus === node.key ? "" : undefined}
                  aria-pressed={selected?.key === node.key}
                  disabled={node.leaving}
                  onClick={() => setSelectedKey((current) => (current === node.key ? undefined : node.key))}
                  onMouseEnter={() => setHovered(node.key)}
                  onMouseLeave={() => setHovered(undefined)}
                  onFocus={() => setHovered(node.key)}
                  onBlur={() => setHovered(undefined)}
                >
                  <span className={styles.icon}>
                    <Icon size={18} aria-hidden="true" />
                  </span>
                  <span className={styles.text}>
                    <span className={styles.name}>{label}</span>
                    <span className={styles.status}>
                      <span className={styles.dot} aria-hidden="true" />
                      {t(STATUS_TEXT[status])}
                    </span>
                    <span className={styles.token}>{connection.tokenName}</span>
                  </span>
                </button>
              </li>
            );
          })}
        </ul>
      </div>

      {connections.length === 0 ? (
        <p className={styles.note}>{t("mcp.noConnections")}</p>
      ) : (
        <ul className={styles.legend}>
          {STATUSES.map((status) => (
            <li key={status} data-status={status}>
              <span className={styles.dot} aria-hidden="true" />
              {t(STATUS_TEXT[status])}
            </li>
          ))}
        </ul>
      )}

      {selected ? (
        <section className={styles.details} aria-label={t("mcp.details")} data-status={connectionStatus(selected.connection, now)}>
          <header className={styles.detailsHeader}>
            <h3>{agentLabel(selected.connection.clientName)}</h3>
            <IconButton size="sm" label={t("mcp.closeDetails")} icon={<X size={16} aria-hidden="true" />} onClick={() => setSelectedKey(undefined)} />
          </header>
          <dl className={styles.facts}>
            <dt>{t("mcp.status")}</dt>
            <dd>
              <span className={styles.status}>
                <span className={styles.dot} aria-hidden="true" />
                {t(STATUS_TEXT[connectionStatus(selected.connection, now)])}
              </span>
              <span className={styles.token}>{t(STATUS_HINT[connectionStatus(selected.connection, now)])}</span>
            </dd>
            <dt>{t("mcp.clientName")}</dt>
            <dd>
              <code>{selected.connection.clientName}</code>
            </dd>
            <dt>{t("mcp.version")}</dt>
            <dd>{selected.connection.clientVersion ?? t("mcp.unknownVersion")}</dd>
            <dt>{t("mcp.token")}</dt>
            <dd>{selected.connection.tokenName}</dd>
            <dt>{t("mcp.lastConnected")}</dt>
            <dd>{dateTime(selected.connection.lastConnectedAt)}</dd>
          </dl>
        </section>
      ) : null}
    </div>
  );
}
