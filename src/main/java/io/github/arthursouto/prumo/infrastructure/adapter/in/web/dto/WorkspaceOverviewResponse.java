package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.application.port.in.result.MemberFace;
import io.github.arthursouto.prumo.application.port.in.result.WorkspaceOverview;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.UUID;

@Schema(description = "A workspace with what its card on the home page shows")
public record WorkspaceOverviewResponse(WorkspaceResponse workspace, Stories stories, List<Member> members) {

    public record Stories(
            long total,
            @Schema(description = "Stories in the done column, or in the last one when the board has no done column")
            long done
    ) {
    }

    public record Member(UUID id, String name, String avatarUrl) {

        static Member from(MemberFace face) {
            return new Member(face.id(), face.name(), face.avatarUrl());
        }
    }

    public static WorkspaceOverviewResponse from(WorkspaceOverview overview, UUID viewerId) {
        return new WorkspaceOverviewResponse(
                WorkspaceResponse.from(overview.workspace(), viewerId),
                new Stories(overview.totalStories(), overview.doneStories()),
                overview.members().stream().map(Member::from).toList()
        );
    }
}
