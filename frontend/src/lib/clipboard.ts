/**
 * The old copy command, for pages without the clipboard API. It copies the selection, but a modal (like the story
 * drawer) pulls focus back into itself and can leave nothing selected, so the text is also handed to the copy event
 * directly, and the field goes inside whatever holds the focus. Only counts as copied if the copy event really ran.
 */
function legacyCopy(text: string) {
  let copied = false;
  const onCopy = (event: ClipboardEvent) => {
    if (!event.clipboardData) return;
    event.clipboardData.setData("text/plain", text);
    event.preventDefault();
    copied = true;
  };

  const host = document.activeElement?.closest("[role='dialog'], dialog") ?? document.body;
  const area = document.createElement("textarea");
  area.value = text;
  area.setAttribute("readonly", "");
  area.style.position = "fixed";
  area.style.opacity = "0";
  host.appendChild(area);
  area.focus();
  area.select();
  document.addEventListener("copy", onCopy);

  try {
    return document.execCommand("copy") && copied;
  } catch {
    return false;
  } finally {
    document.removeEventListener("copy", onCopy);
    area.remove();
  }
}

/**
 * Copies text that may still be loading. Browsers only let a page write to the clipboard during the click, and a
 * fetch in between can end that window (Safari is strict about it), so the write starts right away with a
 * ClipboardItem that waits for the text. Pages opened over plain http on a network address have no clipboard API at
 * all; for them, and for older browsers, the old copy command is tried. Returns whether the text was copied.
 */
export async function copyText(text: Promise<string>): Promise<boolean> {
  // undefined on pages served over plain http from a network address
  const clipboard = navigator.clipboard as Clipboard | undefined;

  if (clipboard?.write && typeof ClipboardItem !== "undefined") {
    try {
      const blob = text.then((value) => new Blob([value], { type: "text/plain" }));
      await clipboard.write([new ClipboardItem({ "text/plain": blob })]);
      return true;
    } catch {
      /* falls back below */
    }
  }

  const value = await text;
  if (clipboard?.writeText) {
    try {
      await clipboard.writeText(value);
      return true;
    } catch {
      /* falls back below */
    }
  }

  return legacyCopy(value);
}
