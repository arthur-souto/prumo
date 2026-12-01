import { render, type RenderOptions } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import type { ReactElement, ReactNode } from "react";
import { Providers } from "@/components/Providers";
import { I18nProvider } from "@/i18n/client";
import { messagesFor, type Locale } from "@/i18n/core";
import { PERMISSIONS, type Permission } from "@/lib/permissions";
import { PermissionsProvider } from "@/lib/permissions-context";

type Options = Omit<RenderOptions, "wrapper"> & { locale?: Locale; permissions?: readonly Permission[] };

/** What each role is granted, as the server sends it in `WorkspaceResponse.permissions`. */
export const ROLE_PERMISSIONS = {
  OWNER: PERMISSIONS,
  ADMIN: PERMISSIONS.filter((permission) => permission !== "DELETE_WORKSPACE"),
  MEMBER: ["VIEW", "COMMENT", "EDIT_STORIES"],
  VIEWER: ["VIEW"],
} satisfies Record<string, readonly Permission[]>;

/**
 * Renders inside the same providers as the app (i18n, toasts, tooltips, the workspace permissions) and returns a
 * user-event session. Defaults to English so assertions read like the UI copy in en.ts, and to the owner's permissions.
 */
export function renderWithProviders(ui: ReactElement, { locale = "en", permissions = ROLE_PERMISSIONS.OWNER, ...options }: Options = {}) {
  function Wrapper({ children }: { children: ReactNode }) {
    return (
      <I18nProvider locale={locale} messages={messagesFor(locale)}>
        <Providers>
          <PermissionsProvider permissions={permissions}>{children}</PermissionsProvider>
        </Providers>
      </I18nProvider>
    );
  }

  return { user: userEvent.setup(), ...render(ui, { wrapper: Wrapper, ...options }) };
}
