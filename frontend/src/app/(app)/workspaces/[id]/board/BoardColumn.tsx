"use client";

import { useDroppable } from "@dnd-kit/core";
import { SortableContext, useSortable, verticalListSortingStrategy } from "@dnd-kit/sortable";
import { CSS } from "@dnd-kit/utilities";
import { ArrowLeft, ArrowRight, MoreHorizontal, Pencil, Plus, Trash2 } from "lucide-react";
import { Button } from "@/components/ui/Button";
import { DropdownContent, DropdownItem, DropdownMenu, DropdownSeparator, DropdownTrigger } from "@/components/ui/DropdownMenu";
import { IconButton } from "@/components/ui/IconButton";
import { useT } from "@/i18n/client";
import type { Column, Member, Sprint, Story } from "@/lib/board-types";
import { columnDragId } from "./column-drag";
import { StoryCard } from "./StoryCard";
import styles from "./board.module.css";

type BoardColumnProps = {
  column: Column;
  members: Member[];
  sprints: Map<string, Sprint>;
  stories: Story[];
  allCount: number;
  filtering: boolean;
  landedId: string | null;
  /** Cards a colleague just changed (a short highlight) or created (a fade in). */
  highlights?: Record<string, "changed" | "appeared">;
  dragDisabled: boolean;
  canManage: boolean;
  /** Whether the footer offers to create a story here (not for viewers). */
  canCreate: boolean;
  isFirst: boolean;
  isLast: boolean;
  onOpen: (story: Story) => void;
  onCreate: (columnId: string) => void;
  onRename: (column: Column) => void;
  onDelete: (column: Column) => void;
  onShift: (column: Column, direction: -1 | 1) => void;
};

export function BoardColumn({
  column,
  members,
  sprints,
  stories,
  allCount,
  filtering,
  landedId,
  highlights = {},
  dragDisabled,
  canManage,
  canCreate,
  isFirst,
  isLast,
  onOpen,
  onCreate,
  onRename,
  onDelete,
  onShift,
}: BoardColumnProps) {
  const t = useT();
  const { setNodeRef, isOver } = useDroppable({ id: column.id });
  // The column itself moves too, dragged by its name. Keyboard users have "Move left" and "Move right" in its menu.
  const { setNodeRef: setColumnRef, listeners, transform, transition, isDragging } = useSortable({
    id: columnDragId(column.id),
    disabled: !canManage,
  });
  const icon = 16;

  return (
    <section
      ref={setColumnRef}
      style={{ transform: CSS.Translate.toString(transform), transition }}
      className={`${styles.column} ${isOver ? styles.over : ""} ${isDragging ? styles.columnDragging : ""}`}
      aria-label={column.name}
    >
      <header className={styles.columnHeader}>
        <div className={canManage ? styles.columnHandle : undefined} {...(canManage ? listeners : undefined)}>
          <h2 className={styles.columnName}>
            {column.name}
            <span className={styles.count} aria-label={t("board.cardCount", { count: allCount })}>
              {filtering ? `${stories.length}/${allCount}` : allCount}
            </span>
          </h2>
        </div>
        {canManage ? (
          <DropdownMenu>
            <DropdownTrigger>
              <IconButton size="sm" label={t("board.columnMenu")} icon={<MoreHorizontal size={icon} aria-hidden="true" />} />
            </DropdownTrigger>
            <DropdownContent>
              <DropdownItem icon={<Pencil size={icon} aria-hidden="true" />} onSelect={() => onRename(column)}>
                {t("board.rename")}
              </DropdownItem>
              <DropdownItem icon={<ArrowLeft size={icon} aria-hidden="true" />} disabled={isFirst} onSelect={() => onShift(column, -1)}>
                {t("board.moveLeft")}
              </DropdownItem>
              <DropdownItem icon={<ArrowRight size={icon} aria-hidden="true" />} disabled={isLast} onSelect={() => onShift(column, 1)}>
                {t("board.moveRight")}
              </DropdownItem>
              <DropdownSeparator />
              <DropdownItem icon={<Trash2 size={icon} aria-hidden="true" />} danger onSelect={() => onDelete(column)}>
                {t("board.deleteColumn")}
              </DropdownItem>
            </DropdownContent>
          </DropdownMenu>
        ) : null}
      </header>

      <SortableContext items={stories.map((story) => story.id)} strategy={verticalListSortingStrategy}>
        <ul ref={setNodeRef} className={styles.cards}>
          {stories.map((story) => (
            <StoryCard key={story.id} story={story} sprint={story.sprintId ? sprints.get(story.sprintId) : undefined} assignee={members.find((member) => member.id === story.assigneeId)} status={column.name} disabled={dragDisabled} landed={landedId === story.id || highlights[story.id] === "changed"} appeared={highlights[story.id] === "appeared"} onOpen={onOpen} />
          ))}
          {stories.length === 0 ? <li className={styles.emptyColumn}>{filtering ? t("board.noMatchColumn") : t("board.emptyColumn")}</li> : null}
        </ul>
      </SortableContext>

      {canCreate ? (
        <div className={styles.columnFooter}>
          <Button appearance="subtle" size="sm" fullWidth icon={<Plus size={icon} aria-hidden="true" />} onClick={() => onCreate(column.id)}>
            {t("board.createStory")}
          </Button>
        </div>
      ) : null}
    </section>
  );
}
