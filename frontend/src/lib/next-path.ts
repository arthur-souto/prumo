/**
 * A path on this site to go back to after logging in, or "/". Anything that could leave the site is refused: other
 * origins, protocol-relative URLs ("//host") and backslashes, which some browsers read as slashes ("/\host").
 */
export function safeRedirectPath(value: string | null | undefined) {
  return value && value.startsWith("/") && !value.startsWith("//") && !/[\\\u0000-\u001f]/.test(value) ? value : "/";
}

/** The login or register page that comes back to `next` afterwards. */
export function withNext(page: "/login" | "/register", next: string) {
  return next === "/" ? page : `${page}?next=${encodeURIComponent(next)}`;
}
