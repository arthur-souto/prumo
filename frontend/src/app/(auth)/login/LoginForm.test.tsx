import { screen } from "@testing-library/react";
import { afterEach, describe, expect, it, vi } from "vitest";
import { mockFetch } from "@/test/fetch";
import { router } from "@/test/navigation";
import { renderWithProviders } from "@/test/render";
import { RegisterForm } from "../register/RegisterForm";
import { LoginForm } from "./LoginForm";

afterEach(() => router.reset());

describe("coming back after logging in", () => {
  it("login goes to the page the person came from", async () => {
    mockFetch([{ method: "POST", path: "/api/auth/login", body: { ok: true } }]);
    const { user } = renderWithProviders(<LoginForm next="/convites/tok-1" />);

    await user.type(screen.getByLabelText(/Email/), "ada@example.com");
    await user.type(screen.getByLabelText(/Password/), "s3cret-pass");
    await user.click(screen.getByRole("button", { name: "Log in" }));

    await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/convites/tok-1"));
  });

  it("login without a destination goes home", async () => {
    mockFetch([{ method: "POST", path: "/api/auth/login", body: { ok: true } }]);
    const { user } = renderWithProviders(<LoginForm />);

    await user.type(screen.getByLabelText(/Email/), "ada@example.com");
    await user.type(screen.getByLabelText(/Password/), "s3cret-pass");
    await user.click(screen.getByRole("button", { name: "Log in" }));

    await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith("/"));
  });

  it.each([
    [true, "/convites/tok-1"],
    [false, "/login?next=%2Fconvites%2Ftok-1"],
  ])("sign up goes back too (logged in: %s), or to a login that keeps the destination", async (loggedIn, destination) => {
    mockFetch([{ method: "POST", path: "/api/auth/register", body: { ok: true, loggedIn } }]);
    const { user } = renderWithProviders(<RegisterForm next="/convites/tok-1" />);

    await user.type(screen.getByLabelText(/Full name/), "Ada");
    await user.type(screen.getByLabelText(/email/i), "ada@example.com");
    await user.type(screen.getByLabelText(/Password/), "s3cret-pass");
    await user.click(screen.getByRole("button", { name: "Sign up" }));

    await vi.waitFor(() => expect(router.replace).toHaveBeenCalledWith(destination));
  });
});
