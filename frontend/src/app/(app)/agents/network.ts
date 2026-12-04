import type { McpOverview } from "@/lib/board-types";

export type Connection = McpOverview["connections"][number];

/** "recent": connected in the last day; "idle": the token still works; "revoked": the token no longer opens anything. */
export type ConnectionStatus = "recent" | "idle" | "revoked";

const RECENT_MS = 24 * 60 * 60 * 1000;

export function connectionStatus(connection: Connection, now: number): ConnectionStatus {
  if (!connection.tokenActive) return "revoked";

  return now - new Date(connection.lastConnectedAt).getTime() < RECENT_MS ? "recent" : "idle";
}

/** One key per agent and token, stable across reconnections, and the nodes in key order so they keep their places. */
export function keyed(connections: Connection[]) {
  const seen = new Map<string, number>();

  return connections
    .map((connection) => {
      const base = `${connection.clientName}\u0000${connection.tokenName}`;
      const count = seen.get(base) ?? 0;
      seen.set(base, count + 1);
      return { key: `${base}\u0000${count}`, connection };
    })
    .sort((a, b) => a.key.localeCompare(b.key));
}

export const NODE_HEIGHT = 64;
const ROW = 92;
const MIN_HEIGHT = 300;
/** Horizontal place of a node in the middle of its column, in percent of the width, and how far the ends bend inwards. */
const EDGE = 14;
const BEND = 9;

/**
 * Places the agents around the centre in two arcs, left and right, filled alternately. Each node has a row of its own on
 * its side, so they never overlap however many there are: the diagram grows taller instead.
 * x is a percentage of the width; y and height are in pixels at the smallest size, and scale up with a taller canvas.
 */
export function networkLayout(count: number) {
  const left = Math.ceil(count / 2);
  const height = Math.max(MIN_HEIGHT, left * ROW + 40);

  const positions = Array.from({ length: count }, (_, index) => {
    const onLeft = index % 2 === 0;
    const inColumn = onLeft ? left : count - left;
    const row = Math.floor(index / 2);
    const fromMiddle = inColumn > 1 ? Math.abs((row / (inColumn - 1)) * 2 - 1) : 0;
    const inset = EDGE + BEND * fromMiddle * fromMiddle;

    return { x: onLeft ? inset : 100 - inset, y: (height / inColumn) * (row + 0.5) };
  });

  return { height, positions };
}
