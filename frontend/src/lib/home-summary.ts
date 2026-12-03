import type { Member } from "./board-types";
import type { Workspace } from "./workspace-types";

export type StoryProgress = { total: number; done: number };

export type MemberFace = Pick<Member, "id" | "name" | "avatarUrl">;

export type WorkspaceOverview = { workspace: Workspace; stories: StoryProgress; members: MemberFace[] };

export function totalProgress(all: StoryProgress[]): StoryProgress {
  return all.reduce((sum, progress) => ({ total: sum.total + progress.total, done: sum.done + progress.done }), { total: 0, done: 0 });
}

export function percentDone({ total, done }: StoryProgress) {
  return total === 0 ? 0 : Math.floor((done / total) * 100);
}
