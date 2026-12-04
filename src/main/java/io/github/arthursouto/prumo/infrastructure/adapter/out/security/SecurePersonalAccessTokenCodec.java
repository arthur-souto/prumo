package io.github.arthursouto.prumo.infrastructure.adapter.out.security;

import io.github.arthursouto.prumo.application.port.out.PersonalAccessTokenCodecPort;
import io.github.arthursouto.prumo.domain.model.auth.PersonalAccessToken;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public class SecurePersonalAccessTokenCodec implements PersonalAccessTokenCodecPort {

    private static final int TOKEN_BYTES = 32;
    private static final String HASH_ALGORITHM = "SHA-256";

    private final SecureRandom secureRandom = new SecureRandom();

    @Override
    public String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return PersonalAccessToken.PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    @Override
    public String hash(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance(HASH_ALGORITHM);
            return HexFormat.of().formatHex(digest.digest(rawToken.getBytes(StandardCharsets.UTF_8)));
        }
        catch(NoSuchAlgorithmException exception) {
            throw new IllegalStateException("Error while hashing the token", exception);
        }
    }
}
