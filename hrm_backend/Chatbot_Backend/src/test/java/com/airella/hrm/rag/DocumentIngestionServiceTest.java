package com.airella.hrm.rag;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.dto.RagDocumentResponse;
import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.rag.entity.DocumentFileType;
import com.airella.hrm.rag.entity.DocumentStatus;
import com.airella.hrm.rag.entity.RagDocument;
import com.airella.hrm.rag.exception.DocumentNotFoundException;
import com.airella.hrm.rag.exception.DuplicateDocumentException;
import com.airella.hrm.rag.exception.EmbeddingServiceException;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import com.airella.hrm.rag.repository.RagDocumentRepository;
import com.airella.hrm.rag.service.CompanyIdResolver;
import com.airella.hrm.rag.service.DocumentChunkingService;
import com.airella.hrm.rag.service.DocumentExtractionService;
import com.airella.hrm.rag.service.DocumentIngestionService;
import com.airella.hrm.rag.service.DocumentValidationService;
import com.airella.hrm.rag.service.EmbeddingService;
import com.airella.hrm.rag.service.VectorChunkStore;
import com.airella.hrm.security.UserContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** M1.6 - the whole pipeline with the real validation, extraction and chunking and mocked embedding/storage. */
class DocumentIngestionServiceTest {

    private static final String POLICY = """
            Annual Leave

            Employees are entitled to twenty days of annual leave every year.

            Casual Leave

            Employees may take up to seven days of casual leave every year.
            """;

    private final RagProperties props = new RagProperties();
    private final EmbeddingService embedding = mock(EmbeddingService.class);
    private final VectorChunkStore store = mock(VectorChunkStore.class);
    private final RagDocumentRepository repository = mock(RagDocumentRepository.class);
    private final CompanyIdResolver companyResolver = mock(CompanyIdResolver.class);
    private DocumentIngestionService service;

    private final UserContext hr = new UserContext("jwt", 5L, "hr@test.com", "HR_MANAGER");
    private final UserContext admin = new UserContext("jwt", 6L, "admin@test.com", "ADMIN");
    private final UserContext employee = new UserContext("jwt", 7L, "emp@test.com", "EMPLOYEE");

    @BeforeEach
    void setUp() {
        service = new DocumentIngestionService(props,
                new DocumentValidationService(props), new DocumentExtractionService(props),
                new DocumentChunkingService(props), embedding, store, repository, companyResolver);
        when(companyResolver.resolve(any())).thenReturn(1L);
        when(embedding.modelName()).thenReturn("gemini-embedding-001");
        when(embedding.embedDocuments(anyList())).thenAnswer(inv ->
                ((List<?>) inv.getArgument(0)).stream().map(t -> new float[]{1f, 0f}).toList());
        when(repository.save(any(RagDocument.class))).thenAnswer(inv -> {
            RagDocument d = inv.getArgument(0);
            if (d.getId() == null) d.setId(UUID.randomUUID());
            return d;
        });
        when(repository.findFirstByContentHashAndStatusAndCompanyId(anyString(), any(), any()))
                .thenReturn(Optional.empty());
    }

    private static MockMultipartFile txt(String name, String text) {
        return new MockMultipartFile("file", name, "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void validDocumentIsExtractedChunkedEmbeddedAndStored() {
        RagDocumentResponse response = service.ingest(hr, txt("Leave Policy.txt", POLICY), null, null);

        assertThat(response.status()).isEqualTo("READY");
        assertThat(response.title()).isEqualTo("Leave Policy");
        assertThat(response.fileType()).isEqualTo("TXT");
        assertThat(response.chunkCount()).isEqualTo(2);
        assertThat(response.accessScope()).isEqualTo("ALL_EMPLOYEES");
        assertThat(response.embeddingModel()).isEqualTo("gemini-embedding-001");

        verify(store).requireAvailable();
        verify(store).saveChunks(any(UUID.class), eq(1L), eq(AccessScope.ALL_EMPLOYEES),
                org.mockito.ArgumentMatchers.argThat(chunks -> chunks.size() == 2
                        && "Annual Leave".equals(chunks.get(0).heading())), anyList());

        ArgumentCaptor<RagDocument> saved = ArgumentCaptor.forClass(RagDocument.class);
        verify(repository, org.mockito.Mockito.atLeast(2)).save(saved.capture());
        RagDocument last = saved.getAllValues().get(saved.getAllValues().size() - 1);
        assertThat(last.getStatus()).isEqualTo(DocumentStatus.READY);
        assertThat(last.getUploadedByUserId()).isEqualTo(5L);
        assertThat(last.getFileType()).isEqualTo(DocumentFileType.TXT);
        assertThat(last.getContentHash()).hasSize(64);
    }

    @Test
    void embeddedTextContainsTheSectionHeading() {
        service.ingest(hr, txt("p.txt", POLICY), "Leave Policy 2026", "HR_ONLY");

        ArgumentCaptor<List<String>> texts = ArgumentCaptor.forClass(List.class);
        verify(embedding).embedDocuments(texts.capture());
        assertThat(texts.getValue().get(0)).startsWith("Annual Leave\n");
        assertThat(texts.getValue().get(1)).startsWith("Casual Leave\n");
    }

    @Test
    void employeesCannotUpload() {
        assertThatThrownBy(() -> service.ingest(employee, txt("p.txt", POLICY), null, null))
                .isInstanceOf(AccessDeniedException.class);
        verify(embedding, never()).embedDocuments(anyList());
        verify(repository, never()).save(any());
    }

    @Test
    void onlyAdminsCanUploadAdminOnlyDocuments() {
        assertThatThrownBy(() -> service.ingest(hr, txt("p.txt", POLICY), null, "ADMIN_ONLY"))
                .isInstanceOf(AccessDeniedException.class);

        assertThat(service.ingest(admin, txt("p.txt", POLICY), null, "ADMIN_ONLY").accessScope())
                .isEqualTo("ADMIN_ONLY");
    }

    @Test
    void rejectedFilesAreNeverSavedOrEmbedded() {
        assertThatThrownBy(() -> service.ingest(hr, txt("p.exe", POLICY), null, null))
                .hasMessageContaining("Unsupported");
        assertThatThrownBy(() -> service.ingest(hr,
                new MockMultipartFile("file", "p.txt", "text/plain", new byte[0]), null, null))
                .hasMessageContaining("empty");
        verify(repository, never()).save(any());
        verify(embedding, never()).embedDocuments(anyList());
    }

    @Test
    void theSameFileCannotBeUploadedTwice() {
        RagDocument existing = new RagDocument();
        existing.setTitle("Leave Policy");
        when(repository.findFirstByContentHashAndStatusAndCompanyId(anyString(), eq(DocumentStatus.READY), eq(1L)))
                .thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.ingest(hr, txt("p.txt", POLICY), null, null))
                .isInstanceOf(DuplicateDocumentException.class).hasMessageContaining("Leave Policy");
        verify(embedding, never()).embedDocuments(anyList());
    }

    @Test
    void whenEmbeddingFailsTheDocumentIsMarkedFailedAndNothingIsStored() {
        when(embedding.embedDocuments(anyList())).thenThrow(new EmbeddingServiceException("quota exceeded"));

        assertThatThrownBy(() -> service.ingest(hr, txt("p.txt", POLICY), null, null))
                .isInstanceOf(EmbeddingServiceException.class);

        verify(store, never()).saveChunks(any(), any(), any(), anyList(), anyList());
        ArgumentCaptor<RagDocument> saved = ArgumentCaptor.forClass(RagDocument.class);
        verify(repository, org.mockito.Mockito.atLeast(2)).save(saved.capture());
        RagDocument last = saved.getAllValues().get(saved.getAllValues().size() - 1);
        assertThat(last.getStatus()).isEqualTo(DocumentStatus.FAILED);
        assertThat(last.getErrorMessage()).isEqualTo("quota exceeded");
    }

    @Test
    void whenPgvectorIsMissingTheUploadFailsBeforeAnyEmbeddingQuotaIsUsed() {
        doThrow(new VectorStoreUnavailableException("pgvector missing")).when(store).requireAvailable();

        assertThatThrownBy(() -> service.ingest(hr, txt("p.txt", POLICY), null, null))
                .isInstanceOf(VectorStoreUnavailableException.class);
        verify(embedding, never()).embedDocuments(anyList());
    }

    @Test
    void unexpectedErrorsDoNotLeakDetailsIntoTheStoredMessage() {
        doThrow(new IllegalStateException("jdbc:postgresql://secret-host password")).when(store)
                .saveChunks(any(), any(), any(), anyList(), anyList());

        assertThatThrownBy(() -> service.ingest(hr, txt("p.txt", POLICY), null, null))
                .isInstanceOf(IllegalStateException.class);

        ArgumentCaptor<RagDocument> saved = ArgumentCaptor.forClass(RagDocument.class);
        verify(repository, org.mockito.Mockito.atLeast(2)).save(saved.capture());
        assertThat(saved.getAllValues().get(saved.getAllValues().size() - 1).getErrorMessage())
                .doesNotContain("secret-host");
    }

    @Test
    void statusLookupIsLimitedToHrAndToTheSameCompany() {
        UUID id = UUID.randomUUID();
        RagDocument doc = new RagDocument();
        doc.setId(id);
        doc.setTitle("Policy");
        doc.setOriginalFilename("p.txt");
        doc.setFileType(DocumentFileType.TXT);
        doc.setCompanyId(1L);
        when(repository.findById(id)).thenReturn(Optional.of(doc));

        assertThat(service.getDocument(hr, id).title()).isEqualTo("Policy");
        assertThatThrownBy(() -> service.getDocument(employee, id)).isInstanceOf(AccessDeniedException.class);

        when(companyResolver.resolve(any())).thenReturn(2L);   // a user of another company
        assertThatThrownBy(() -> service.getDocument(hr, id)).isInstanceOf(DocumentNotFoundException.class);
    }
}
