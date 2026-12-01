import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { mockFetch, sentBody } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { ProfileSettings } from "./ProfileSettings";
import { PasswordSettings } from "./PasswordSettings";

afterEach(() => router.reset());

function png(size = 10) {
  return new File([new Uint8Array(size)], "me.png", { type: "image/png" });
}

describe("ProfileSettings", () => {
  it("saves the name and shows the e-mail as read only", async () => {
    const fetch = mockFetch([{ method: "PUT", path: "/api/users/me", body: { name: "Ada Lovelace" } }]);
    const { user } = renderWithProviders(<ProfileSettings name="Ada" email="ada@example.com" avatarUrl={null} />);

    expect(screen.getByLabelText("E-mail")).toHaveAttribute("readonly");
    expect(screen.getByText("The e-mail identifies your account and cannot be changed.")).toBeInTheDocument();

    await user.clear(screen.getByLabelText(/^Name/));
    await user.type(screen.getByLabelText(/^Name/), "Ada Lovelace");
    await user.click(screen.getByRole("button", { name: "Save profile" }));

    expect(await screen.findByText("Profile saved")).toBeInTheDocument();
    expect(sentBody(fetch)).toEqual({ name: "Ada Lovelace" });
    expect(router.refresh).toHaveBeenCalled();
  });

  it("shows the field error from the backend", async () => {
    mockFetch([{ method: "PUT", path: "/api/users/me", status: 400, body: { code: "fixFields", fields: { name: "must not be blank" } } }]);
    const { user } = renderWithProviders(<ProfileSettings name="Ada" email="ada@example.com" avatarUrl={null} />);

    await user.click(screen.getByRole("button", { name: "Save profile" }));

    expect(await screen.findByText("must not be blank")).toBeInTheDocument();
  });

  it("uploads a picture and refreshes the page", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/users/me/avatar", body: { avatarUrl: "/api/v1/avatars/a" } }]);
    const { user } = renderWithProviders(<ProfileSettings name="Ada" email="ada@example.com" avatarUrl={null} />);

    expect(screen.getByRole("button", { name: "Upload picture" })).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Remove" })).not.toBeInTheDocument();

    await user.upload(screen.getByLabelText("Your picture"), png());

    expect(await screen.findByText("Picture saved")).toBeInTheDocument();
    expect(fetch.mock.calls[0][1]?.body).toBeInstanceOf(FormData);
    expect(router.refresh).toHaveBeenCalled();
  });

  it("refuses a picture over 2 MB without sending it, and explains a rejected type", async () => {
    const fetch = mockFetch([{ method: "POST", path: "/api/users/me/avatar", status: 415, body: { code: "unsupportedType" } }]);
    const { user } = renderWithProviders(<ProfileSettings name="Ada" email="ada@example.com" avatarUrl={null} />);

    await user.upload(screen.getByLabelText("Your picture"), png(2 * 1024 * 1024 + 1));

    expect(await screen.findByText("The picture is larger than 2 MB.")).toBeInTheDocument();
    expect(fetch).not.toHaveBeenCalled();

    await user.upload(screen.getByLabelText("Your picture"), png());

    expect(await screen.findByText("Only PNG, JPEG and WebP images are accepted.")).toBeInTheDocument();
  });

  it("shows the current picture and removes it", async () => {
    mockFetch([{ method: "DELETE", path: "/api/users/me/avatar", body: { avatarUrl: null } }]);
    const { user } = renderWithProviders(<ProfileSettings name="Ada" email="ada@example.com" avatarUrl="/api/v1/avatars/a" />);

    expect(screen.getByRole("img", { name: "Ada" })).toHaveAttribute("src", "/api/v1/avatars/a");

    await user.click(screen.getByRole("button", { name: "Remove" }));

    expect(await screen.findByText("Picture removed")).toBeInTheDocument();
    expect(router.refresh).toHaveBeenCalled();
  });
});

describe("PasswordSettings", () => {
  async function fill(user: ReturnType<typeof renderWithProviders>["user"], current: string, next: string, confirm = next) {
    await user.type(screen.getByLabelText(/^Current password/), current);
    await user.type(screen.getByLabelText(/^New password/), next);
    await user.type(screen.getByLabelText(/^Confirm the new password/), confirm);
    await user.click(screen.getByRole("button", { name: "Change password" }));
  }

  it("changes the password and sends the person to the login", async () => {
    const fetch = mockFetch([{ method: "PUT", path: "/api/users/me/password", status: 204 }]);
    const { user } = renderWithProviders(<PasswordSettings hasPassword />);

    await fill(user, "old-pass", "brand-new-pass");

    await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/login"));
    expect(sentBody(fetch)).toEqual({ currentPassword: "old-pass", newPassword: "brand-new-pass" });
    expect(screen.getByText("Password changed. Sign in again with the new one.")).toBeInTheDocument();
  });

  it("checks the confirmation before sending", async () => {
    const fetch = mockFetch([]);
    const { user } = renderWithProviders(<PasswordSettings hasPassword />);

    await fill(user, "old-pass", "brand-new-pass", "other-pass");

    expect(screen.getByText("The passwords do not match.")).toBeInTheDocument();
    expect(fetch).not.toHaveBeenCalled();
  });

  it("says when the current password is wrong", async () => {
    mockFetch([{ method: "PUT", path: "/api/users/me/password", status: 400, body: { code: "fixFields", fields: { currentPassword: "The current password is wrong" } } }]);
    const { user } = renderWithProviders(<PasswordSettings hasPassword />);

    await fill(user, "wrong-pass", "brand-new-pass");

    expect(await screen.findByText("The current password is wrong.")).toBeInTheDocument();
    expect(router.replace).not.toHaveBeenCalled();
  });

  it("explains that a GitHub account has no password", () => {
    renderWithProviders(<PasswordSettings hasPassword={false} />);

    expect(screen.getByText("You sign in with GitHub, so this account has no password to change.")).toBeInTheDocument();
    expect(screen.queryByRole("button", { name: "Change password" })).not.toBeInTheDocument();
  });
});
