import { backendFetch } from "./backend";

export async function isGithubLoginAvailable() {
  try {
    const response = await backendFetch("/api/v1/public/auth-providers");

    return !response.ok || ((await response.json()) as { github?: boolean }).github !== false;
  } catch {
    return true;
  }
}
