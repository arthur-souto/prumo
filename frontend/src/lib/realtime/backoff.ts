/** First wait before reconnecting, and the longest. */
export const BASE_DELAY_MS = 1_000;
export const MAX_DELAY_MS = 30_000;

/**
 * How long to wait before reconnection attempt number `attempt` (0 for the first): exponential, capped, with jitter
 * between half and the full value, so tabs that lost the server together do not all come back at the same instant.
 */
export function backoffDelay(attempt: number, random: () => number = Math.random) {
  const ceiling = Math.min(MAX_DELAY_MS, BASE_DELAY_MS * 2 ** Math.max(0, attempt));
  return Math.round(ceiling / 2 + random() * (ceiling / 2));
}
