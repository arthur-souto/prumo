package io.github.arthursouto.prumo.application.port.out;

public interface PersonalAccessTokenCodecPort {

    String generate();

    String hash(String rawToken);
}
