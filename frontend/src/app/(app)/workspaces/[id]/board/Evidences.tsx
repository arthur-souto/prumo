"use client";

import { ChevronLeft, ChevronRight, Download, ExternalLink, ImageOff, ImagePlus, ListChecks, ListTree, Trash2 } from "lucide-react";
import Image from "next/image";
import Link from "next/link";
import { useCallback, useEffect, useRef, useState, type DragEvent } from "react";
import { Avatar } from "@/components/ui/Avatar";
import { Button } from "@/components/ui/Button";
import { IconButton } from "@/components/ui/IconButton";
import { Modal } from "@/components/ui/Modal";
import { Select } from "@/components/ui/Select";
import { Skeleton } from "@/components/ui/Skeleton";
import { useToast } from "@/components/ui/Toast";
import { errorMessage, useI18n } from "@/i18n/client";
import { sendJson, uploadFile } from "@/lib/client";
import { useCan } from "@/lib/permissions-context";
import type { ChecklistItem, Evidence } from "@/lib/board-types";
import styles from "./evidences.module.css";

const ACCEPT = "image/png,image/jpeg,image/webp";

type EvidencesProps = {
  workspaceId: string;
  /** The story or subtask the evidences are of, e.g. `stories/PRU-1`. A story also shows those of its subtasks. */
  scope: `stories/${string}` | `subtasks/${string}`;
  /** The story's saved acceptance criteria, the ones an evidence can be tied to. */
  criteria: ChecklistItem[];
  /** Changes when the story is saved; removing a criterion unties its evidences, so the list is loaded again. */
  version: string;
  /** Called after an upload, removal or (un)tie, which all leave a history entry. */
  onChange?: () => void;
};

/** True when the paste or drop happened in a field the user types in, where an image would not be expected. */
function isEditable(target: EventTarget | null) {
  return target instanceof HTMLElement && (target.isContentEditable || ["INPUT", "TEXTAREA", "SELECT"].includes(target.tagName));
}

function imagesIn(files: FileList | null | undefined) {
  return Array.from(files ?? []);
}

export function Evidences({ workspaceId, scope, criteria, version, onChange }: EvidencesProps) {
  const { t, locale } = useI18n();
  /* Viewers open the evidence; adding it or linking it to a criterion needs EDIT_STORIES. Removal follows `removable`. */
  const canEdit = useCan()("EDIT_STORIES");
  const toast = useToast();
  const base = `/api/workspaces/${workspaceId}`;
  const [owner, itemKey] = scope.split("/");
  const input = useRef<HTMLInputElement>(null);
  const [evidences, setEvidences] = useState<Evidence[] | null>(null);
  const [failed, setFailed] = useState(false);
  const [pending, setPending] = useState(0);
  const [dragging, setDragging] = useState(false);
  const [viewing, setViewing] = useState<number | null>(null);
  const [broken, setBroken] = useState<Set<string>>(new Set());
  const [toDelete, setToDelete] = useState<Evidence | null>(null);
  const [deleting, setDeleting] = useState(false);
  const [linking, setLinking] = useState(false);
  const linkable = criteria.filter((item): item is ChecklistItem & { id: string } => item.id !== null);

  const load = useCallback(
    () =>
      sendJson<Evidence[]>(`${base}/${scope}/evidences`, "GET").then((result) => {
        setFailed(!result.ok);
        if (result.ok && result.data) setEvidences(result.data);
      }),
    [base, scope],
  );
  const source = `${base}/${scope}`;
  const [seenSource, setSeenSource] = useState(source);

  if (seenSource !== source) {
    setSeenSource(source);
    setEvidences(null);
    setViewing(null);
  }

  useEffect(() => {
    void load();
  }, [load]);

  const loaded = useRef(version);
  useEffect(() => {
    if (loaded.current === version) return;
    loaded.current = version;
    void load();
  }, [load, version]);

  const upload = useCallback(
    async (files: File[]) => {
      const images = files.filter((file) => !file.type || file.type.startsWith("image/"));

      for (const file of files.filter((candidate) => !images.includes(candidate))) {
        toast({ tone: "danger", title: t("evidences.notAnImage", { name: file.name }) });
      }

      if (images.length === 0) return;

      setPending(images.length);
      let attached = 0;

      for (const file of images) {
        const result = await uploadFile<Evidence>(`${base}/${scope}/evidences`, file);

        if (result.ok && result.data) {
          attached += 1;
          setEvidences((current) => [...(current ?? []), result.data as Evidence]);
        } else {
          toast({ tone: "danger", title: t("evidences.uploadFailed", { name: file.name, reason: errorMessage(t, result.code, result.reason) }) });
        }

        setPending((current) => current - 1);
      }

      if (attached > 0) {
        onChange?.();
        toast({ tone: "success", title: t("evidences.uploaded", { count: attached }) });
      }
    },
    [base, scope, t, toast, onChange],
  );

  useEffect(() => {
    function onPaste(event: ClipboardEvent) {
      if (!canEdit || isEditable(event.target)) return;

      const files = imagesIn(event.clipboardData?.files).filter((file) => file.type.startsWith("image/"));
      if (files.length === 0) return;

      event.preventDefault();
      void upload(files);
    }

    document.addEventListener("paste", onPaste);
    return () => document.removeEventListener("paste", onPaste);
  }, [upload, canEdit]);

  function onDragOver(event: DragEvent) {
    if (!event.dataTransfer.types.includes("Files")) return;
    event.preventDefault();
    event.dataTransfer.dropEffect = "copy";
    setDragging(true);
  }

  function onDrop(event: DragEvent) {
    if (!event.dataTransfer.types.includes("Files")) return;
    event.preventDefault();
    setDragging(false);
    void upload(imagesIn(event.dataTransfer.files));
  }

  async function remove() {
    if (!toDelete) return;

    setDeleting(true);
    const result = await sendJson<null>(`${base}/evidences/${toDelete.id}`, "DELETE");
    setDeleting(false);

    if (!result.ok) {
      toast({ tone: "danger", title: errorMessage(t, result.code, result.reason) });
      setToDelete(null);
      return;
    }

    setEvidences((current) => (current ?? []).filter((item) => item.id !== toDelete.id));
    setToDelete(null);
    setViewing(null);
    onChange?.();
    toast({ tone: "success", title: t("evidences.deleted") });
  }

  async function link(evidence: Evidence, criterionId: string) {
    setLinking(true);
    const result = criterionId
      ? await sendJson<Evidence>(`${base}/evidences/${evidence.id}/criterion`, "PUT", { criterionId })
      : await sendJson<Evidence>(`${base}/evidences/${evidence.id}/criterion`, "DELETE");
    setLinking(false);

    if (!result.ok || !result.data) {
      toast({ tone: "danger", title: errorMessage(t, result.code, result.reason) });
      return;
    }

    setEvidences((current) => (current ?? []).map((item) => (item.id === evidence.id ? (result.data as Evidence) : item)));
    onChange?.();
    toast({ tone: "success", title: criterionId ? t("evidences.linked") : t("evidences.unlinked") });
  }

  function criterionText(evidence: Evidence) {
    return linkable.find((item) => item.id === evidence.criterionId)?.text ?? null;
  }

  function markBroken(id: string) {
    setBroken((current) => new Set(current).add(id));
  }

  /** The downloaded file's name, without extension (the server adds it from the image type). */
  function fileName(index: number) {
    return t("evidences.fileName", { key: itemKey, index: index + 1 });
  }

  function contentUrl(evidence: Evidence) {
    return `${base}/evidences/${evidence.id}/content`;
  }

  function when(value: string) {
    return new Date(value).toLocaleString(locale, { dateStyle: "short", timeStyle: "short" });
  }

  function size(bytes: number) {
    const [value, unit] = bytes >= 1024 * 1024 ? [bytes / (1024 * 1024), "megabyte"] : [bytes / 1024, "kilobyte"];

    return new Intl.NumberFormat(locale, { style: "unit", unit, maximumFractionDigits: 1 }).format(value);
  }

  /** On a story, the subtask an evidence came from. */
  function originOf(evidence: Evidence) {
    return owner === "stories" ? evidence.subtaskKey : null;
  }

  const list = evidences ?? [];
  const current = viewing === null ? null : (list[viewing] ?? null);

  function step(offset: number) {
    if (viewing === null || list.length === 0) return;
    setViewing((viewing + offset + list.length) % list.length);
  }

  return (
    <section className={styles.section} aria-labelledby={`evidences-${itemKey}`}>
      <div className={styles.header}>
        <h3 id={`evidences-${itemKey}`} className={styles.title}>
          {t("evidences.title")}
          {list.length > 0 ? <span className={styles.count}>{list.length}</span> : null}
        </h3>
        {canEdit ? (
          <Button type="button" size="sm" icon={<ImagePlus size={14} aria-hidden="true" />} onClick={() => input.current?.click()}>
            {t("evidences.add")}
          </Button>
        ) : null}
        {canEdit ? (
        <input
          ref={input}
          type="file"
          accept={ACCEPT}
          multiple
          hidden
          data-testid="evidence-input"
          onChange={(event) => {
            void upload(imagesIn(event.target.files));
            event.target.value = "";
          }}
        />
        ) : null}
      </div>

      <div
        className={`${styles.dropzone} ${dragging ? styles.dragging : ""}`}
        onDragOver={canEdit ? onDragOver : undefined}
        onDragLeave={() => setDragging(false)}
        onDrop={canEdit ? onDrop : undefined}
      >
        {canEdit ? <p className={styles.hint}>{dragging ? t("evidences.dropHere") : t("evidences.dropHint")}</p> : null}

        {failed && evidences === null ? <p className={styles.hint}>{t("evidences.failed")}</p> : null}
        {evidences !== null && list.length === 0 && pending === 0 ? <p className={styles.hint}>{t("evidences.empty")}</p> : null}

        {evidences === null && !failed ? (
          <ul className={styles.grid} aria-hidden="true">
            {[0, 1, 2].map((index) => (
              <li key={index}>
                <Skeleton className={styles.placeholder} height="auto" />
              </li>
            ))}
          </ul>
        ) : null}

        {list.length > 0 || pending > 0 ? (
          <ul className={styles.grid}>
            {list.map((evidence, index) => (
              <li key={evidence.id}>
                <button
                  type="button"
                  className={styles.tile}
                  aria-label={t("evidences.open", { index: index + 1 })}
                  title={criterionText(evidence) ?? undefined}
                  onClick={() => setViewing(index)}
                >
                  {broken.has(evidence.id) ? (
                    <ImageOff size={20} aria-hidden="true" />
                  ) : (
                    <Image className={styles.thumbnail} src={contentUrl(evidence)} alt="" width={160} height={120} unoptimized onError={() => markBroken(evidence.id)} />
                  )}
                </button>
                {originOf(evidence) ? (
                  <span className={styles.criterion}>
                    <ListTree size={12} aria-hidden="true" />
                    <span className={styles.criterionText}>{t("evidences.fromSubtask", { key: originOf(evidence) ?? "" })}</span>
                  </span>
                ) : null}
                {criterionText(evidence) ? (
                  <span className={styles.criterion}>
                    <ListChecks size={12} aria-hidden="true" />
                    <span className={styles.criterionText}>{criterionText(evidence)}</span>
                  </span>
                ) : null}
              </li>
            ))}
            {Array.from({ length: pending }, (_, index) => (
              <li key={`pending-${index}`} aria-hidden="true">
                <Skeleton className={styles.placeholder} height="auto" />
              </li>
            ))}
          </ul>
        ) : null}

        {pending > 0 ? (
          <p className={styles.pending} role="status">
            {t("evidences.uploading", { count: pending })}
          </p>
        ) : null}
      </div>

      <Modal open={current !== null} title={t("evidences.viewerTitle")} size="wide" onClose={() => {
          setViewing(null);
          setToDelete(null);
        }}>
        {current ? (
          <div
            className={styles.viewer}
            onKeyDown={(event) => {
              if (event.key === "ArrowLeft") step(-1);
              if (event.key === "ArrowRight") step(1);
            }}
          >
            <div className={styles.stage}>
              {broken.has(current.id) ? (
                <div className={styles.broken}>
                  <ImageOff size={24} aria-hidden="true" />
                  {t("evidences.brokenImage")}
                </div>
              ) : (
                <Image
                  className={styles.full}
                  width={1600}
                  height={1200}
                  unoptimized
                  loading="eager"
                  src={contentUrl(current)}
                  alt={t("evidences.open", { index: (viewing ?? 0) + 1 })}
                  onError={() => markBroken(current.id)}
                />
              )}
            </div>
            <div className={styles.meta}>
              <Avatar
                name={current.authorName ?? t("evidences.removedUser")}
                seed={current.authorId ?? undefined}
                src={current.authorAvatarUrl}
                size="sm"
              />
              <span>{t("evidences.byAuthor", { name: current.authorName ?? t("evidences.removedUser") })}</span>
              <time dateTime={current.createdAt}>{when(current.createdAt)}</time>
              <span>{size(current.size)}</span>
              {originOf(current) ? (
                <Link className={styles.link} href={`/workspaces/${workspaceId}/subtasks/${originOf(current)}`}>
                  {t("evidences.fromSubtask", { key: originOf(current) ?? "" })}
                </Link>
              ) : null}
              <span className={styles.metaActions}>
                {list.length > 1 ? (
                  <>
                    <IconButton size="sm" label={t("evidences.previous")} icon={<ChevronLeft size={16} aria-hidden="true" />} onClick={() => step(-1)} />
                    <IconButton size="sm" label={t("evidences.next")} icon={<ChevronRight size={16} aria-hidden="true" />} onClick={() => step(1)} />
                  </>
                ) : null}
                <a className={styles.link} href={contentUrl(current)} target="_blank" rel="noreferrer">
                  {t("evidences.openOriginal")} <ExternalLink size={12} aria-hidden="true" />
                </a>
                <a
                  className={styles.iconLink}
                  href={`${contentUrl(current)}?download=${encodeURIComponent(fileName(viewing ?? 0))}`}
                  download
                  aria-label={t("evidences.download")}
                  title={t("evidences.download")}
                >
                  <Download size={14} aria-hidden="true" />
                </a>
                {current.removable ? (
                  <IconButton size="sm" label={t("evidences.delete")} icon={<Trash2 size={14} aria-hidden="true" />} onClick={() => setToDelete(current)} />
                ) : null}
              </span>
            </div>
            <label className={styles.linkField}>
              <span>{t("evidences.criterion")}</span>
              <Select
                value={current.criterionId && linkable.some((item) => item.id === current.criterionId) ? current.criterionId : ""}
                disabled={linking || !canEdit}
                onChange={(event) => void link(current, event.target.value)}
              >
                <option value="">{t("evidences.noCriterion")}</option>
                {linkable.map((item) => (
                  <option key={item.id} value={item.id}>
                    {item.text}
                  </option>
                ))}
              </Select>
              {linkable.length === 0 ? <span className={styles.hint}>{t("evidences.noCriteriaYet")}</span> : null}
            </label>
            {toDelete?.id === current.id ? (
              // asked here, inside the viewer: a separate confirmation dialog would open behind this native modal and
              // could not be clicked
              <div className={styles.confirmDelete} role="alertdialog" aria-label={t("evidences.deleteTitle")}>
                <div>
                  <strong>{t("evidences.deleteTitle")}</strong>
                  <p>{t("evidences.deleteLead")}</p>
                </div>
                <div className={styles.confirmActions}>
                  <Button type="button" size="sm" appearance="subtle" disabled={deleting} onClick={() => setToDelete(null)}>
                    {t("common.cancel")}
                  </Button>
                  <Button type="button" size="sm" appearance="danger" loading={deleting} onClick={() => void remove()}>
                    {t("evidences.delete")}
                  </Button>
                </div>
              </div>
            ) : null}
            <div className={styles.metaActions}>
              <Button type="button" size="sm" appearance="subtle" onClick={() => setViewing(null)}>
                {t("common.close")}
              </Button>
            </div>
          </div>
        ) : null}
      </Modal>

    </section>
  );
}
