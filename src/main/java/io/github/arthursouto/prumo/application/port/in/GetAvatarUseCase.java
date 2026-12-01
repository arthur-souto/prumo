package io.github.arthursouto.prumo.application.port.in;

import io.github.arthursouto.prumo.application.port.in.command.GetAvatarQuery;
import io.github.arthursouto.prumo.application.port.out.result.StoredAvatar;

/** A picture, for any signed-in person: its id is random and only reaches who sees the person or the workspace. */
public interface GetAvatarUseCase {

    StoredAvatar execute(GetAvatarQuery query);
}
