package io.github.arthursouto.prumo.infrastructure.adapter.in.web.controller;

import io.github.arthursouto.prumo.application.exceptions.EvidenceRejectedException;
import io.github.arthursouto.prumo.application.exceptions.EvidenceRejection;
import io.github.arthursouto.prumo.application.port.in.DeleteEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.GetEvidenceContentUseCase;
import io.github.arthursouto.prumo.application.port.in.GetEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.LinkEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.ListEvidencesUseCase;
import io.github.arthursouto.prumo.application.port.in.UploadEvidenceUseCase;
import io.github.arthursouto.prumo.application.port.in.command.DeleteEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.LinkEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.command.ListEvidencesQuery;
import io.github.arthursouto.prumo.application.port.in.command.UploadEvidenceCommand;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceContent;
import io.github.arthursouto.prumo.application.port.in.result.EvidenceView;
import io.github.arthursouto.prumo.application.port.out.result.StoredFile;
import io.github.arthursouto.prumo.domain.exceptions.ForbiddenException;
import io.github.arthursouto.prumo.domain.exceptions.ResourceNotFoundException;
import io.github.arthursouto.prumo.domain.model.evidence.Evidence;
import io.github.arthursouto.prumo.infrastructure.adapter.in.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.ByteArrayInputStream;
import java.net.URI;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class EvidenceControllerTest {

    @Mock
    private ListEvidencesUseCase listEvidences;

    @Mock
    private GetEvidenceUseCase getEvidence;

    @Mock
    private UploadEvidenceUseCase uploadEvidence;

    @Mock
    private GetEvidenceContentUseCase getEvidenceContent;

    @Mock
    private LinkEvidenceUseCase linkEvidence;

    @Mock
    private DeleteEvidenceUseCase deleteEvidence;

    private MockMvc mockMvc;
    private final UUID userId = UUID.randomUUID();
    private final UUID workspaceId = UUID.randomUUID();
    private final String base = "/api/v1/workspaces/" + workspaceId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new EvidenceController(listEvidences, getEvidence, uploadEvidence, getEvidenceContent, linkEvidence, deleteEvidence))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private UsernamePasswordAuthenticationToken principal() {
        return UsernamePasswordAuthenticationToken.authenticated(userId.toString(), null, List.of());
    }

    private Evidence evidence(UUID author, UUID criterionId) {
        return Evidence.create(workspaceId, UUID.randomUUID(), null, criterionId, "2026/11/" + UUID.randomUUID() + ".png", "image/png", 5, "ab".repeat(32), author);
    }

    private static MockMultipartFile file(String type, byte[] bytes) {
        return new MockMultipartFile("file", "../../evil.png", type, bytes);
    }

    @Test
    void anUploadReturns201WithoutExposingTheStorageKey() throws Exception {
        Evidence created = evidence(userId, null);
        when(uploadEvidence.execute(any())).thenReturn(new EvidenceView(created, "Ada", null, true, null));

        mockMvc.perform(multipart(base + "/stories/PRU-1/evidences").file(file("image/png", new byte[] {1, 2, 3})).principal(principal()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(created.getId().toString()))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.mine").value(true))
                .andExpect(jsonPath("$.storageKey").doesNotExist());

        ArgumentCaptor<UploadEvidenceCommand> command = ArgumentCaptor.forClass(UploadEvidenceCommand.class);
        verify(uploadEvidence).execute(command.capture());
        assertThat(command.getValue().storyKey()).isEqualTo("PRU-1");
        assertThat(command.getValue().criterionId()).isNull();
        assertThat(command.getValue().content().readAllBytes()).containsExactly(1, 2, 3);
    }

    @Test
    void theCriterionCanComeWithTheUpload() throws Exception {
        UUID criterion = UUID.randomUUID();
        when(uploadEvidence.execute(any())).thenReturn(new EvidenceView(evidence(userId, criterion), "Ada", null, true, null));

        mockMvc.perform(multipart(base + "/stories/PRU-1/evidences").file(file("image/png", new byte[] {1})).param("criterionId", criterion.toString())
                        .principal(principal()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criterionId").value(criterion.toString()));

        ArgumentCaptor<UploadEvidenceCommand> command = ArgumentCaptor.forClass(UploadEvidenceCommand.class);
        verify(uploadEvidence).execute(command.capture());
        assertThat(command.getValue().criterionId()).isEqualTo(criterion);
    }

    @Test
    void rejectedUploadsSayWhyWithTheirStatusAndCode() throws Exception {
        when(uploadEvidence.execute(any()))
                .thenThrow(new EvidenceRejectedException(EvidenceRejection.UNSUPPORTED_TYPE, "Only PNG, JPEG and WebP images are accepted"))
                .thenThrow(new EvidenceRejectedException(EvidenceRejection.TOO_LARGE, "The file is larger than 10 bytes"));

        mockMvc.perform(multipart(base + "/stories/PRU-1/evidences").file(file("image/png", new byte[] {1})).principal(principal()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_TYPE"));
        mockMvc.perform(multipart(base + "/stories/PRU-1/evidences").file(file("image/png", new byte[] {1})).principal(principal()))
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("TOO_LARGE"));
    }

    @Test
    void anUploadWithoutTheFilePartIsABadRequest() throws Exception {
        mockMvc.perform(multipart(base + "/stories/PRU-1/evidences").principal(principal()))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(uploadEvidence);
    }

    @Test
    void theImageIsStreamedWithPrivateCachingAndNoSniffing() throws Exception {
        Evidence stored = evidence(userId, null);
        when(getEvidenceContent.execute(any())).thenReturn(EvidenceContent.stream(stored, new StoredFile(new ByteArrayInputStream(new byte[] {9, 8, 7}), 3)));

        mockMvc.perform(get(base + "/evidences/" + stored.getId() + "/content").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().longValue("Content-Length", 3))
                .andExpect(header().string("Cache-Control", containsString("private")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", startsWith("inline")))
                .andExpect(content().bytes(new byte[] {9, 8, 7}));
    }

    @Test
    void aSignedUrlBecomesARedirect() throws Exception {
        Evidence stored = evidence(userId, null);
        when(getEvidenceContent.execute(any())).thenReturn(EvidenceContent.redirect(stored, URI.create("https://bucket.example.com/key?sig=1")));

        mockMvc.perform(get(base + "/evidences/" + stored.getId() + "/content").principal(principal()))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "https://bucket.example.com/key?sig=1"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void listingMarksTheCallersUploadsAsMineAndPassesOnWhatTheyCanRemove() throws Exception {
        when(listEvidences.execute(new ListEvidencesQuery(userId, workspaceId, "PRU-1", null)))
                .thenReturn(List.of(new EvidenceView(evidence(userId, null), "Ada", null, true, null), new EvidenceView(evidence(UUID.randomUUID(), null), null, null, true, null)));

        mockMvc.perform(get(base + "/stories/PRU-1/evidences").principal(principal()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].mine").value(true))
                .andExpect(jsonPath("$[1].mine").value(false))
                .andExpect(jsonPath("$[1].removable").value(true))
                .andExpect(jsonPath("$[1].authorName").doesNotExist());
    }

    @Test
    void tyingNeedsACriterionAndUntyingSendsNone() throws Exception {
        UUID evidenceId = UUID.randomUUID();
        UUID criterion = UUID.randomUUID();
        when(linkEvidence.execute(any())).thenReturn(new EvidenceView(evidence(userId, criterion), "Ada", null, true, null));

        mockMvc.perform(put(base + "/evidences/" + evidenceId + "/criterion").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(base + "/evidences/" + evidenceId + "/criterion").principal(principal())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"criterionId\":\"" + criterion + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(delete(base + "/evidences/" + evidenceId + "/criterion").principal(principal()))
                .andExpect(status().isOk());

        verify(linkEvidence).execute(new LinkEvidenceCommand(userId, workspaceId, evidenceId, criterion));
        verify(linkEvidence).execute(new LinkEvidenceCommand(userId, workspaceId, evidenceId, null));
    }

    @Test
    void removingIs204AndFollowsTheAccessRules() throws Exception {
        UUID evidenceId = UUID.randomUUID();

        mockMvc.perform(delete(base + "/evidences/" + evidenceId).principal(principal()))
                .andExpect(status().isNoContent());
        verify(deleteEvidence).execute(new DeleteEvidenceCommand(userId, workspaceId, evidenceId));

        doThrow(new ForbiddenException("Only the author can change this evidence"))
                .doThrow(new ResourceNotFoundException("Evidence not found"))
                .when(deleteEvidence).execute(any());

        mockMvc.perform(delete(base + "/evidences/" + evidenceId).principal(principal())).andExpect(status().isForbidden());
        mockMvc.perform(delete(base + "/evidences/" + evidenceId).principal(principal())).andExpect(status().isNotFound());
    }
}
