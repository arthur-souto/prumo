package io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto;

import io.github.arthursouto.prumo.domain.model.story.StoryPriority;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

@Schema(description = "Replaces the editable fields of a story, if it is still at the version you read")
public record UpdateStoryRequest(
        @NotBlank @Size(max = 200) String title,
        @Schema(description = "Markdown")
        @Size(max = 20000) String description,
        StoryPriority priority,
        @Min(0) @Max(1000) Integer storyPoints,
        @Size(max = 20) List<@NotBlank @Size(max = 40) String> labels,
        @Size(max = 50) List<@Valid ChecklistItemRequest> acceptanceCriteria,
        @Schema(description = "The story's version the form was last in sync with (the `version` of the story you read). "
                + "If the story changed since, the answer is 409 and nothing is written")
        @NotNull @Min(0) Long version,
        @Schema(description = "The values of the fields as the form last saw them (the story at `version`). With it, an edit "
                + "from an outdated version is merged with what others changed meanwhile: fields only one side changed are "
                + "kept, and 409 lists the fields both changed differently. Without it an outdated edit is just refused")
        @Valid Base base
) {

    @Schema(description = "A story's editable fields as they were when the form was loaded")
    public record Base(
            @NotNull @NotBlank @Size(max = 200) String title,
            @Size(max = 20000) String description,
            @NotNull StoryPriority priority,
            @Min(0) @Max(1000) Integer storyPoints,
            @NotNull @Size(max = 20) List<@NotBlank @Size(max = 40) String> labels,
            @NotNull @Size(max = 50) List<@Valid ChecklistItemRequest> acceptanceCriteria
    ) {
    }
}
