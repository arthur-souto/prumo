package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.port.in.GetAvatarUseCase;
import io.github.arthursouto.prumo.application.port.in.command.GetAvatarQuery;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.api.AvatarApi;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.util.UUID;

@RestController
public class AvatarController implements AvatarApi {

    private static final CacheControl IMMUTABLE = CacheControl.maxAge(Duration.ofDays(365)).cachePrivate().immutable();

    private final GetAvatarUseCase getAvatar;

    public AvatarController(GetAvatarUseCase getAvatar) {
        this.getAvatar = getAvatar;
    }

    @Override
    public ResponseEntity<byte[]> get(UUID id) {
        StoredAvatar avatar = getAvatar.execute(new GetAvatarQuery(id));

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(avatar.contentType()))
                .contentLength(avatar.content().length)
                .cacheControl(IMMUTABLE)
                .header("X-Content-Type-Options", "nosniff")
                .body(avatar.content());
    }
}
