package com.airella.hrm.rag;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.exception.EmbeddingServiceException;
import com.airella.hrm.rag.service.EmbeddingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmbeddingServiceTest {

    private static final String URL = "https://example.test/v1beta/models/gemini-embedding-001:batchEmbedContents";

    private RagProperties props;
    private MockRestServiceServer server;
    private EmbeddingService service;

    @BeforeEach
    void setUp() {
        props = new RagProperties();
        props.getEmbedding().setDimensions(3);
        props.getEmbedding().setBatchSize(2);
        props.getEmbedding().setMaxRetries(3);
        props.getEmbedding().setRetryBackoffMs(0);
        RestClient.Builder builder = RestClient.builder().baseUrl("https://example.test/v1beta");
        server = MockRestServiceServer.bindTo(builder).build();
        service = newService("test-key", builder);
    }

    private EmbeddingService newService(String key, RestClient.Builder builder) {
        return new EmbeddingService(props, builder.build(), key);
    }

    private static String response(int count, String values) {
        return "{\"embeddings\":[" + IntStream.range(0, count)
                .mapToObj(i -> "{\"values\":" + values + "}").collect(Collectors.joining(",")) + "]}";
    }

    @Test
    void sendsTheKeyInTheHeaderAndReturnsNormalisedVectors() {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andExpect(jsonPath("$.requests[0].taskType").value("RETRIEVAL_DOCUMENT"))
                .andExpect(jsonPath("$.requests[0].outputDimensionality").value(3))
                .andExpect(jsonPath("$.requests[0].model").value("models/gemini-embedding-001"))
                .andExpect(jsonPath("$.requests[0].content.parts[0].text").value("annual leave"))
                .andRespond(withSuccess(response(1, "[3.0,0.0,4.0]"), MediaType.APPLICATION_JSON));

        List<float[]> vectors = service.embedDocuments(List.of("annual leave"));

        assertThat(vectors).hasSize(1);
        assertThat(vectors.get(0)).containsExactly(0.6f, 0.0f, 0.8f);
        server.verify();
    }

    @Test
    void splitsLargeInputsIntoBatches() {
        // batch size is 2, so three texts need two calls: 2 + 1
        server.expect(requestTo(URL)).andRespond(withSuccess(response(2, "[1,0,0]"), MediaType.APPLICATION_JSON));
        server.expect(requestTo(URL)).andRespond(withSuccess(response(1, "[1,0,0]"), MediaType.APPLICATION_JSON));

        assertThat(service.embedDocuments(List.of("a", "b", "c"))).hasSize(3);
        server.verify();
    }

    @Test
    void questionsUseTheQueryTaskType() {
        server.expect(requestTo(URL))
                .andExpect(jsonPath("$.requests[0].taskType").value("RETRIEVAL_QUERY"))
                .andRespond(withSuccess(response(1, "[0,1,0]"), MediaType.APPLICATION_JSON));

        assertThat(service.embedQuery("how many days of leave?")).hasSize(3);
    }

    @Test
    void retriesWhenTheQuotaIsTemporarilyExceeded() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        server.expect(requestTo(URL)).andRespond(withSuccess(response(1, "[1,0,0]"), MediaType.APPLICATION_JSON));

        assertThat(service.embedDocuments(List.of("a"))).hasSize(1);
        server.verify();
    }

    @Test
    void givesUpAfterTheMaximumNumberOfRetries() {
        server.expect(times(3), requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> service.embedDocuments(List.of("a")))
                .isInstanceOf(EmbeddingServiceException.class).hasMessageContaining("quota");
        server.verify();
    }

    @Test
    void doesNotRetryAnInvalidKey() {
        server.expect(times(1), requestTo(URL)).andRespond(withStatus(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> service.embedDocuments(List.of("a")))
                .isInstanceOf(EmbeddingServiceException.class).hasMessageContaining("API key");
        server.verify();
    }

    @Test
    void rejectsVectorsOfTheWrongSize() {
        server.expect(requestTo(URL)).andRespond(withSuccess(response(1, "[1,0]"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.embedDocuments(List.of("a")))
                .isInstanceOf(EmbeddingServiceException.class).hasMessageContaining("wrong size");
    }

    @Test
    void rejectsAResponseWithTheWrongNumberOfEmbeddings() {
        server.expect(requestTo(URL)).andRespond(withSuccess("{\"embeddings\":[]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.embedDocuments(List.of("a")))
                .isInstanceOf(EmbeddingServiceException.class).hasMessageContaining("unexpected");
    }

    @Test
    void failsClearlyWhenNoApiKeyIsConfigured() {
        EmbeddingService noKey = newService("", RestClient.builder().baseUrl("https://example.test/v1beta"));

        assertThatThrownBy(() -> noKey.embedDocuments(List.of("a")))
                .isInstanceOf(EmbeddingServiceException.class).hasMessageContaining("GEMINI_API_KEY");
    }
}
