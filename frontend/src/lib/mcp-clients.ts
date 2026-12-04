/** How agents name themselves in MCP's clientInfo, matched loosely; an unknown one is shown as it came. */
const KNOWN: [RegExp, string][] = [
  [/claude[-_ ]?code/i, "Claude Code"],
  [/codex/i, "Codex"],
  [/cursor/i, "Cursor"],
  [/gemini/i, "Gemini CLI"],
  [/visual studio code|vscode|copilot/i, "VS Code (Copilot)"],
  [/claude/i, "Claude"],
  [/inspector/i, "MCP Inspector"],
];

export function agentLabel(clientName: string) {
  return KNOWN.find(([pattern]) => pattern.test(clientName))?.[1] ?? clientName;
}
