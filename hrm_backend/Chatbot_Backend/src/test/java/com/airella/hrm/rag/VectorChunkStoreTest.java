package com.airella.hrm.rag;

import com.airella.hrm.rag.entity.AccessScope;
import com.airella.hrm.rag.exception.VectorStoreUnavailableException;
import com.airella.hrm.rag.service.TextChunk;
import com.airella.hrm.rag.service.VectorChunkStore;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.PreparedStatement;
import java.sql.Types;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class VectorChunkStoreTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final VectorChunkStore store = new VectorChunkStore(jdbc);

    @Test
    void refusesToSaveWhenPgvectorIsNotSetUp() {
        assertThatThrownBy(() -> store.saveChunks(UUID.randomUUID(), 1L, AccessScope.ALL_EMPLOYEES,
                List.of(new TextChunk(0, "text", null, null)), List.of(new float[]{1f})))
                .isInstanceOf(VectorStoreUnavailableException.class).hasMessageContaining("pgvector");
        verify(jdbc, never()).batchUpdate(anyString(), any(BatchPreparedStatementSetter.class));
    }

    @Test
    void savesEveryChunkWithItsVectorMetadataAndAccessScope() throws Exception {
        store.setAvailable(true);
        UUID docId = UUID.randomUUID();
        store.saveChunks(docId, 7L, AccessScope.HR_ONLY,
                List.of(new TextChunk(0, "Annual leave text", "Annual Leave", 3),
                        new TextChunk(1, "More text", null, null)),
                List.of(new float[]{0.5f, 0.25f}, new float[]{1f, 0f}));

        org.mockito.ArgumentCaptor<String> sql = org.mockito.ArgumentCaptor.forClass(String.class);
        org.mockito.ArgumentCaptor<BatchPreparedStatementSetter> setter =
                org.mockito.ArgumentCaptor.forClass(BatchPreparedStatementSetter.class);
        verify(jdbc).batchUpdate(sql.capture(), setter.capture());

        assertThat(sql.getValue()).contains("INSERT INTO rag_chunks").contains("CAST(? AS vector)");
        assertThat(setter.getValue().getBatchSize()).isEqualTo(2);

        PreparedStatement first = mock(PreparedStatement.class);
        setter.getValue().setValues(first, 0);
        verify(first).setObject(2, docId);
        verify(first).setInt(3, 0);
        verify(first).setInt(4, 3);
        verify(first).setString(5, "Annual Leave");
        verify(first).setString(6, "Annual leave text");
        verify(first).setLong(7, 7L);
        verify(first).setString(8, "HR_ONLY");
        verify(first).setString(9, "[0.5,0.25]");

        PreparedStatement second = mock(PreparedStatement.class);
        setter.getValue().setValues(second, 1);
        verify(second).setNull(4, Types.INTEGER);
        verify(second).setNull(5, Types.VARCHAR);
    }

    @Test
    void chunkAndVectorCountsMustMatch() {
        store.setAvailable(true);
        assertThatThrownBy(() -> store.saveChunks(UUID.randomUUID(), null, AccessScope.ALL_EMPLOYEES,
                List.of(new TextChunk(0, "text", null, null)), List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void countsChunksOfADocument() {
        UUID id = UUID.randomUUID();
        org.mockito.Mockito.when(jdbc.queryForObject(anyString(), eq(Integer.class), eq(id))).thenReturn(4);
        assertThat(store.countChunks(id)).isEqualTo(4);
    }
}
