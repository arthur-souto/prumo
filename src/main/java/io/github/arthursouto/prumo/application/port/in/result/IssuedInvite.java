package io.github.arthursouto.prumo.application.port.in.result;

/** An invite and the plain token of its link. This is the only place the plain token ever exists. */
public record IssuedInvite(InviteView invite, String token) {

    @Override
    public String toString() {
        return "IssuedInvite[invite=" + invite + ", token=***]";
    }
}
