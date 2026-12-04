package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreatePersonalAccessTokenRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.CreatedPersonalAccessTokenResponse;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.PersonalAccessTokenResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.List;
import java.util.UUID;

@Tag(name = "Personal access tokens", description = "Tokens for scripts and AI agents. Need a browser session, never a token.")
@RequestMapping("/api/v1/users/me/tokens")
public interface PersonalAccessTokenApi {

    @Operation(summary = "Create a token", description = "The token is in the answer once and is never shown again.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Token created"),
            @ApiResponse(responseCode = "400", description = "Invalid fields"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token"),
            @ApiResponse(responseCode = "403", description = "Called with a personal access token"),
            @ApiResponse(responseCode = "422", description = "Already 20 active tokens")
    })
    @PostMapping
    ResponseEntity<CreatedPersonalAccessTokenResponse> create(@Parameter(hidden = true) Authentication authentication,
                                                              @Valid @RequestBody CreatePersonalAccessTokenRequest request);

    @Operation(summary = "My tokens", description = "Newest first, without the secret.", security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping
    List<PersonalAccessTokenResponse> list(@Parameter(hidden = true) Authentication authentication);

    @Operation(summary = "Revoke a token", description = "Takes effect on the next request.", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Revoked"),
            @ApiResponse(responseCode = "404", description = "No such token among yours")
    })
    @DeleteMapping("/{id}")
    ResponseEntity<Void> revoke(@Parameter(hidden = true) Authentication authentication, @PathVariable UUID id);
}
