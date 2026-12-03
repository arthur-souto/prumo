package io.github.arthursouto.prumo.domain.model.evidence;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * An image attached to a story, or to one of its subtasks, as proof of work, optionally tied to one of the story's
 * acceptance criteria. The file itself
 * lives in the evidence storage under {@code storageKey}, a relative and opaque key; the database never holds a URL or
 * an absolute path. {@code optimized} tells whether the file already went through the conversion to a lighter format,
 * converted or kept as it was; uploads go through it right away, older files are converted later.
 */
public final class Evidence {

    private final UUID id;
    private final UUID workspaceId;
    private final UUID storyId;
    private final UUID subtaskId;
    private UUID criterionId;
    private final String storageKey;
    private final String contentType;
    private final long size;
    private final String sha256;
    private final UUID authorId;
    private final Instant createdAt;
    private final boolean optimized;

    private Evidence(UUID id,
                     UUID workspaceId,
                     UUID storyId,
                     UUID subtaskId,
                     UUID criterionId,
                     String storageKey,
                     String contentType,
                     long size,
                     String sha256,
                     UUID authorId,
                     Instant createdAt,
                     boolean optimized) {
        this.id = id;
        this.workspaceId = workspaceId;
        this.storyId = storyId;
        this.subtaskId = subtaskId;
        this.criterionId = criterionId;
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.size = size;
        this.sha256 = sha256;
        this.authorId = authorId;
        this.createdAt = createdAt;
        this.optimized = optimized;
    }

    public static Evidence create(UUID workspaceId,
                                  UUID storyId,
                                  UUID subtaskId,
                                  UUID criterionId,
                                  String storageKey,
                                  String contentType,
                                  long size,
                                  String sha256,
                                  UUID authorId) {
        return new Evidence(UUID.randomUUID(), workspaceId, storyId, subtaskId, criterionId, storageKey, contentType, size, sha256, authorId, Instant.now(), true);
    }

    public static Evidence restore(UUID id,
                                   UUID workspaceId,
                                   UUID storyId,
                                   UUID subtaskId,
                                   UUID criterionId,
                                   String storageKey,
                                   String contentType,
                                   long size,
                                   String sha256,
                                   UUID authorId,
                                   Instant createdAt,
                                   boolean optimized) {
        return new Evidence(id, workspaceId, storyId, subtaskId, criterionId, storageKey, contentType, size, sha256, authorId, createdAt, optimized);
    }

    /** Ties the evidence to one of its story's acceptance criteria, or unties it with null. Returns true when it changed. */
    public boolean linkTo(UUID criterionId) {
        if (Objects.equals(this.criterionId, criterionId)) {
            return false;
        }

        this.criterionId = criterionId;
        return true;
    }

    public boolean isUploadedBy(UUID userId) {
        return authorId != null && authorId.equals(userId);
    }

    public UUID getId() {
        return id;
    }

    public UUID getWorkspaceId() {
        return workspaceId;
    }

    public UUID getStoryId() {
        return storyId;
    }

    public UUID getSubtaskId() {
        return subtaskId;
    }

    public UUID getCriterionId() {
        return criterionId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSize() {
        return size;
    }

    public String getSha256() {
        return sha256;
    }

    public UUID getAuthorId() {
        return authorId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public boolean isOptimized() {
        return optimized;
    }
}
