import type { Board, Member } from "./board-types";

export type StoryProgress = { total: number; done: number };

export type MemberFace = Pick<Member, "id" | "name" | "avatarUrl">;

export function storyProgress(board: Board | null): StoryProgress | null {
  if (!board) return null;

  const columns = [...board.columns].sort((a, b) => a.position - b.position);
  const doneColumn = columns.find((column) => column.kind === "DONE") ?? columns.at(-1);

  return { total: board.stories.length, done: board.stories.filter((story) => story.columnId === doneColumn?.id).length };
}

export function totalProgress(all: (StoryProgress | null)[]): StoryProgress | null {
  return all.reduce<StoryProgress | null>(
    (sum, progress) => (sum && progress ? { total: sum.total + progress.total, done: sum.done + progress.done } : null),
    { total: 0, done: 0 },
  );
}

export function percentDone({ total, done }: StoryProgress) {
  return total === 0 ? 0 : Math.floor((done / total) * 100);
}
