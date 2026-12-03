package io.github.arthursouto.prumo.application.port.in.result;

import java.util.UUID;

public record MemberFace(UUID id, String name, String avatarUrl) {
}
