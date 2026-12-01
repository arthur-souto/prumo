package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.IssuedInvite;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "An invite and the token of its link. The token is shown only in this response: the server keeps just its hash")
public record IssuedInviteResponse(
        InviteResponse invite,
        @Schema(description = "Goes in the link the front end builds: <front end address>/convites/<token>") String token
) {

    public static IssuedInviteResponse from(IssuedInvite issued) {
        return new IssuedInviteResponse(InviteResponse.from(issued.invite()), issued.token());
    }

    @Override
    public String toString() {
        return "IssuedInviteResponse[invite=" + invite + ", token=***]";
    }
}
