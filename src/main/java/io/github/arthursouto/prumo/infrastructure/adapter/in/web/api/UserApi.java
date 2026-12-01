package io.github.arthursouto.prumo.infrastructure.adapter.in.web.api;

import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.ChangePasswordRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.UpdateProfileRequest;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Users", description = "Authenticated user data")
@RequestMapping("/api/v1/users")
public interface UserApi {

    @Operation(
            summary = "Current user",
            description = "Returns the user identified by the access token.",
            security = @SecurityRequirement(name = "bearerAuth")
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Authenticated user"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token"),
            @ApiResponse(
                    responseCode = "404",
                    description = "The user of the token no longer exists",
                    content = @Content(
                            mediaType = "application/problem+json",
                            schema = @Schema(implementation = ProblemDetail.class)
                    )
            )
    })
    @GetMapping("/me")
    UserResponse me(@Parameter(hidden = true) Authentication authentication);

    @Operation(summary = "Change my name", description = "The e-mail cannot be changed.", security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile updated"),
            @ApiResponse(responseCode = "400", description = "Invalid name"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token")
    })
    @PutMapping("/me")
    UserResponse updateProfile(@Parameter(hidden = true) Authentication authentication, @Valid @RequestBody UpdateProfileRequest request);

    @Operation(summary = "Change my password",
            description = "Needs the current password. Ends every session of the account, this one included, so the client signs in again.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Password changed"),
            @ApiResponse(responseCode = "400", description = "Invalid fields, or the current password is wrong (field currentPassword)"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid or expired access token"),
            @ApiResponse(responseCode = "422", description = "The account signs in only with GitHub and has no password")
    })
    @PutMapping("/me/password")
    ResponseEntity<Void> changePassword(@Parameter(hidden = true) Authentication authentication, @Valid @RequestBody ChangePasswordRequest request);

    @Operation(summary = "Change my picture",
            description = "PNG, JPEG or WebP up to 2 MB, checked by the file's content. Too large: 413. Not an accepted image: 415.",
            security = @SecurityRequirement(name = "bearerAuth"))
    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    UserResponse changeAvatar(@Parameter(hidden = true) Authentication authentication, @RequestPart("file") MultipartFile file);

    @Operation(summary = "Remove my picture", description = "Goes back to the initials.", security = @SecurityRequirement(name = "bearerAuth"))
    @DeleteMapping("/me/avatar")
    UserResponse removeAvatar(@Parameter(hidden = true) Authentication authentication);
}
