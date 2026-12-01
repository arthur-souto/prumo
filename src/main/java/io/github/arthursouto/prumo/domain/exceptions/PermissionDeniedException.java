package io.github.arthursouto.prumo.domain.exceptions;

/**
 * A member of the workspace tried something their role does not allow. Answered with 403, the stable code
 * {@value #CODE} and the name of the missing permission, so a client can tell it apart from the other 403 rules.
 */
public class PermissionDeniedException extends ForbiddenException {

    public static final String CODE = "PERMISSION_DENIED";

    private final String permission;

    public PermissionDeniedException(String permission) {
        super(CODE, "Your role in this workspace does not have the " + permission + " permission");
        this.permission = permission;
    }

    public String getPermission() {
        return permission;
    }
}
