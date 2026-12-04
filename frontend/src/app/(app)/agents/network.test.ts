import { describe, expect, it } from "vitest";
import { connectionStatus, keyed, networkLayout, NODE_HEIGHT, type Connection } from "./network";

const NOW = Date.parse("2026-12-04T12:00:00Z");
const connection = (over: Partial<Connection> = {}): Connection => ({
  clientName: "claude-code", clientVersion: null, tokenName: "laptop", tokenActive: true, lastConnectedAt: "2026-12-04T11:00:00Z", ...over,
});

describe("connectionStatus", () => {
  it("tells recent, idle and revoked apart", () => {
    expect(connectionStatus(connection(), NOW)).toBe("recent");
    expect(connectionStatus(connection({ lastConnectedAt: "2026-12-01T11:00:00Z" }), NOW)).toBe("idle");
    expect(connectionStatus(connection({ tokenActive: false }), NOW)).toBe("revoked");
  });
});

describe("keyed", () => {
  it("keeps a node's key when it reconnects, and separates tokens with the same name", () => {
    const [before] = keyed([connection()]);
    const [after] = keyed([connection({ lastConnectedAt: "2026-12-04T11:59:00Z" })]);

    expect(after.key).toBe(before.key);
    expect(new Set(keyed([connection(), connection()]).map((node) => node.key)).size).toBe(2);
  });
});

describe("networkLayout", () => {
  it.each([1, 2, 3, 7, 20, 41])("places %i agents around the centre without overlap", (count) => {
    const { height, positions } = networkLayout(count);

    expect(positions).toHaveLength(count);
    for (const side of [positions.filter((p) => p.x < 50), positions.filter((p) => p.x > 50)]) {
      side.forEach((position, index) => {
        expect(position.y).toBeGreaterThanOrEqual(NODE_HEIGHT / 2);
        expect(position.y).toBeLessThanOrEqual(height - NODE_HEIGHT / 2);
        if (index > 0) expect(position.y - side[index - 1].y).toBeGreaterThan(NODE_HEIGHT);
      });
    }
  });
});
