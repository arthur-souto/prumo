"use client";

import { createContext, useCallback, useContext, type ReactNode } from "react";
import { can, type Permission } from "./permissions";

const PermissionsContext = createContext<readonly Permission[]>([]);

/** The permissions of the workspace being viewed, for every client component below it. */
export function PermissionsProvider({ permissions, children }: { permissions: readonly Permission[]; children: ReactNode }) {
  return <PermissionsContext.Provider value={permissions}>{children}</PermissionsContext.Provider>;
}

/** `can(permission)` for the current workspace. Outside a workspace (no provider) it grants nothing. */
export function useCan() {
  const permissions = useContext(PermissionsContext);
  return useCallback((permission: Permission) => can(permissions, permission), [permissions]);
}
