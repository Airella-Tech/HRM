package com.airella.hrm.rag.retrieval;

import com.airella.hrm.rag.service.CompanyIdResolver;
import com.airella.hrm.rag.service.EmbeddingService;
import com.airella.hrm.rag.service.VectorChunkStore;
import com.airella.hrm.security.UserContext;
import com.airella.hrm.tools.AuditService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * M2.6: proves the access rules in the real SQL query, using a throwaway pgvector database.
 * Every chunk has the SAME vector, so every chunk is a perfect match. The only thing that can
 * keep a chunk out of the results is the access filter we are testing.
 * Skipped automatically when Docker is not running.
 * (The tables below mirror the columns the query uses; keep them in step with rag-schema.sql.)
 */
@Testcontainers(disabledWithoutDocker = true)
class RetrievalIsolationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg17").asCompatibleSubstituteFor("postgres"));

    static JdbcTemplate jdbc;

    private final UserContext employee = new UserContext("jwt", 7L, "e@test.com", "EMPLOYEE");
    private final UserContext hr = new UserContext("jwt", 2L, "hr@test.com", "HR_MANAGER");
    private final UserContext admin = new UserContext("jwt", 1L, "a@test.com", "ADMIN");

    @BeforeAll
    static void createSchema() {
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()));
        jdbc.execute("CREATE EXTENSION IF NOT EXISTS vector");
        jdbc.execute("""
                CREATE TABLE rag_documents (
                    id uuid PRIMARY KEY, title text, original_filename text,
                    status text, company_id bigint, access_scope text)""");
        jdbc.execute("""
                CREATE TABLE rag_chunks (
                    id uuid PRIMARY KEY, document_id uuid REFERENCES rag_documents(id),
                    page_number int, heading text, content text,
                    company_id bigint, access_scope text, embedding vector(3))""");
    }

    @BeforeEach
    void seed() {
        jdbc.execute("TRUNCATE rag_chunks, rag_documents CASCADE");
        addDoc("A general", "READY", 1L, "ALL_EMPLOYEES");
        addDoc("A hr", "READY", 1L, "HR_ONLY");
        addDoc("A admin", "READY", 1L, "ADMIN_ONLY");
        addDoc("B general", "READY", 2L, "ALL_EMPLOYEES");
        addDoc("B hr", "READY", 2L, "HR_ONLY");
        addDoc("A processing", "PROCESSING", 1L, "ALL_EMPLOYEES");
        addDoc("A failed", "FAILED", 1L, "ALL_EMPLOYEES");
        addDoc("No company", "READY", null, "ALL_EMPLOYEES");
    }

    private void addDoc(String title, String status, Long companyId, String scope) {
        UUID docId = UUID.randomUUID();
        jdbc.update("INSERT INTO rag_documents (id, title, original_filename, status, company_id, access_scope) "
                + "VALUES (?, ?, ?, ?, ?, ?)", docId, title, title + ".txt", status, companyId, scope);
        jdbc.update("INSERT INTO rag_chunks (id, document_id, page_number, heading, content, company_id, access_scope, embedding) "
                        + "VALUES (?, ?, 1, 'h', 'text of ' || ?, ?, ?, CAST('[1,0,0]' AS vector))",
                UUID.randomUUID(), docId, title, companyId, scope);
    }

    /** Runs the real retrieval query as this user (their company comes from the resolver mock). */
    private List<String> titlesSeenBy(UserContext user, String area, Long companyId) {
        EmbeddingService embedding = mock(EmbeddingService.class);
        when(embedding.embedQuery(anyString())).thenReturn(new float[]{1f, 0f, 0f});
        CompanyIdResolver resolver = mock(CompanyIdResolver.class);
        when(resolver.resolve(user)).thenReturn(companyId);

        RagRetrievalProperties props = new RagRetrievalProperties();
        props.setTopK(10);
        props.setMaxTopK(10);

        DocumentRetrievalService service = new DocumentRetrievalService(jdbc, embedding,
                mock(VectorChunkStore.class), new RagAccessPolicy(), resolver, props, mock(AuditService.class));

        return service.retrieve(user, area, "any question").stream()
                .map(RetrievedChunk::documentTitle).toList();
    }

    @Test
    void employeeSeesOnlyGeneralDocumentsOfTheirOwnCompany() {
        assertThat(titlesSeenBy(employee, "EMPLOYEE", 1L)).containsExactly("A general");
    }

    @Test
    void employeeClaimingTheHrOrAdminAreaStillSeesOnlyGeneralDocuments() {
        assertThat(titlesSeenBy(employee, "HR", 1L)).containsExactly("A general");
        assertThat(titlesSeenBy(employee, "ADMIN", 1L)).containsExactly("A general");
    }

    @Test
    void hrManagerSeesGeneralAndHrDocumentsInTheHrAreaButNeverAdminOnly() {
        assertThat(titlesSeenBy(hr, "HR", 1L)).containsExactlyInAnyOrder("A general", "A hr");
        assertThat(titlesSeenBy(hr, "ADMIN", 1L)).doesNotContain("A admin");
    }

    @Test
    void hrManagerInTheEmployeeAreaSeesOnlyGeneralDocuments() {
        assertThat(titlesSeenBy(hr, "EMPLOYEE", 1L)).containsExactly("A general");
    }

    @Test
    void adminSeesAllThreeScopesInTheAdminArea() {
        assertThat(titlesSeenBy(admin, "ADMIN", 1L))
                .containsExactlyInAnyOrder("A general", "A hr", "A admin");
    }

    @Test
    void companyBNeverSeesCompanyADocuments() {
        assertThat(titlesSeenBy(hr, "HR", 2L)).containsExactlyInAnyOrder("B general", "B hr");
        assertThat(titlesSeenBy(employee, "EMPLOYEE", 2L)).containsExactly("B general");
    }

    @Test
    void companyAUsersNeverSeeCompanyBDocuments() {
        assertThat(titlesSeenBy(admin, "ADMIN", 1L)).noneMatch(t -> t.startsWith("B "));
    }

    @Test
    void documentsThatAreNotReadyAreNeverReturned() {
        assertThat(titlesSeenBy(admin, "ADMIN", 1L))
                .doesNotContain("A processing", "A failed");
    }

    @Test
    void usersWithoutACompanyOnlySeeDocumentsWithoutACompany() {
        // Today's JWT has no companyId, so this is the real situation in the running system.
        assertThat(titlesSeenBy(employee, "EMPLOYEE", null)).containsExactly("No company");
        assertThat(titlesSeenBy(employee, "EMPLOYEE", 1L)).doesNotContain("No company");
    }
}