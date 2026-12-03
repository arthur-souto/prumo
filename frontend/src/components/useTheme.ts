"use client";

import { useCallback, useEffect } from "react";
import { useStoredValue } from "@/lib/use-stored-value";
import { THEME_STORAGE_KEY, isThemeChoice, resolveTheme, type ThemeChoice } from "@/lib/theme";

function apply(choice: ThemeChoice) {
  const dark = matchMedia("(prefers-color-scheme: dark)").matches;
  document.documentElement.dataset.theme = resolveTheme(choice, dark);
}

export function useTheme() {
  const [stored, store] = useStoredValue(THEME_STORAGE_KEY);
  const choice: ThemeChoice = isThemeChoice(stored) ? stored : "system";

  useEffect(() => {
    if (choice !== "system") return;

    const query = matchMedia("(prefers-color-scheme: dark)");
    const listener = () => apply("system");
    query.addEventListener("change", listener);

    return () => query.removeEventListener("change", listener);
  }, [choice]);

  const select = useCallback(
    (next: ThemeChoice) => {
      apply(next);
      store(next);
    },
    [store],
  );

  return { choice, select };
}
