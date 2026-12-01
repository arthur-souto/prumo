package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.exceptions.InviteRejection;
import io.github.arthursouto.prumo.application.exceptions.InviteUnavailableException;
import io.github.arthursouto.prumo.application.port.in.AcceptInviteUseCase;
import io.github.arthursouto.prumo.application.port.in.GetInviteByTokenUseCase;
import io.github.arthursouto.prumo.application.port.in.command.AcceptInviteCommand;
import io.github.arthursouto.prumo.application.port.in.command.GetInviteByTokenQuery;
import io.github.arthursouto.prumo.application.port.in.result.AcceptedInvite;
import io.github.arthursouto.prumo.application.port.in.result.InvitePreview;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.workspace.InviteState;
import io.github.arthursouto.prumo.domain.model.workspace.WorkspaceRole;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class InviteControllerTest {

    @Mock
    private GetInviteByTokenUseCase getInvite;

    @Mock
    private AcceptInviteUseCase acceptInvite;

    private MockMvc mockMvc;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InviteController(getInvite, acceptInvite))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private UsernamePasswordAuthenticationToken principal() {
        return new UsernamePasswordAuthenticationToken(userId.toString(), null, List.of());
    }

    @Test
    void lookupShowsOnlyTheMinimum() throws Exception {
        when(getInvite.execute(new GetInviteByTokenQuery("secret-token"))).thenReturn(
                new InvitePreview("Acme", WorkspaceRole.ADMIN, "Owner", InviteState.PENDING, Instant.parse("2026-12-08T12:00:00Z")));

        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"secret-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceName").value("Acme"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.invitedByName").value("Owner"))
                .andExpect(jsonPath("$.state").value("PENDING"))
                .andExpect(jsonPath("$.expiresAt").exists())
                .andExpect(jsonPath("$.workspaceId").doesNotExist())
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void anUnknownTokenIsAGeneric404ThatNeverEchoesTheToken() throws Exception {
        when(getInvite.execute(any())).thenThrow(new ResourceNotFoundException("Invite not found"));

        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"guess-123\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Invite not found"))
                .andExpect(content().string(not(containsString("guess-123"))));
    }

    @Test
    void aMissingTokenIsRejectedBeforeTheUseCase() throws Exception {
        mockMvc.perform(post("/api/v1/public/invites/lookup").contentType(MediaType.APPLICATION_JSON).content("{\"token\":\" \"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/invites/accept").principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(getInvite, acceptInvite);
    }

    @Test
    void acceptReturnsTheWorkspaceToOpen() throws Exception {
        UUID workspaceId = UUID.randomUUID();
        when(acceptInvite.execute(new AcceptInviteCommand(userId, "secret-token"))).thenReturn(new AcceptedInvite(workspaceId, WorkspaceRole.MEMBER, false));

        mockMvc.perform(post("/api/v1/invites/accept").principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"secret-token\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workspaceId").value(workspaceId.toString()))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.alreadyMember").value(false));
    }

    @Test
    void eachRefusalCarriesItsCode() throws Exception {
        when(acceptInvite.execute(any()))
                .thenThrow(new InviteUnavailableException(InviteRejection.EXPIRED, "The invite has expired"))
                .thenThrow(new InviteUnavailableException(InviteRejection.REVOKED, "The invite was revoked"))
                .thenThrow(new InviteUnavailableException(InviteRejection.ALREADY_USED, "The invite was already used"))
                .thenThrow(new InviteUnavailableException(InviteRejection.EMAIL_MISMATCH, "The invite is for another e-mail"));

        String[][] expected = {{"409", "EXPIRED"}, {"409", "REVOKED"}, {"409", "ALREADY_USED"}, {"403", "EMAIL_MISMATCH"}};
        for (String[] pair : expected) {
            mockMvc.perform(post("/api/v1/invites/accept").principal(principal()).contentType(MediaType.APPLICATION_JSON).content("{\"token\":\"t\"}"))
                    .andExpect(status().is(Integer.parseInt(pair[0])))
                    .andExpect(jsonPath("$.code").value(pair[1]));
        }
    }
}
