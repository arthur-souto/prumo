"use client";

import { useCallback, useSyncExternalStore } from "react";

const listeners = new Set<() => void>();
const unsaved = new Map<string, string>();

function subscribe(listener: () => void) {
  listeners.add(listener);

  return () => {
    listeners.delete(listener);
  };
}

function read(key: string) {
  const kept = unsaved.get(key);
  if (kept !== undefined) return kept;

  try {
    return localStorage.getItem(key);
  } catch {
    return null;
  }
}

/** A value kept in localStorage, or only in memory for this visit when the storage is unavailable. */
export function useStoredValue(key: string) {
  const value = useSyncExternalStore(subscribe, () => read(key), () => null);
  const store = useCallback(
    (next: string) => {
      try {
        localStorage.setItem(key, next);
        unsaved.delete(key);
      } catch {
        unsaved.set(key, next);
      }

      listeners.forEach((listener) => listener());
    },
    [key],
  );

  return [value, store] as const;
}
