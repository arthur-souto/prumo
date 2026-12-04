import { closestCenter, closestCorners, type CollisionDetection } from "@dnd-kit/core";

const PREFIX = "column:";

/** A column is dragged under its own id: the plain column id is already where cards are dropped. */
export function columnDragId(columnId: string) {
  return `${PREFIX}${columnId}`;
}

export function draggedColumnId(id: string | number) {
  const value = String(id);

  return value.startsWith(PREFIX) ? value.slice(PREFIX.length) : undefined;
}

/** Columns only land among columns, and cards never land on a column's drag target. */
export const boardCollisions: CollisionDetection = (args) => {
  const column = draggedColumnId(args.active.id) !== undefined;
  const droppableContainers = args.droppableContainers.filter((container) => (draggedColumnId(container.id) !== undefined) === column);

  return (column ? closestCenter : closestCorners)({ ...args, droppableContainers });
};
