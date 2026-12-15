package com.airella.hrm.rag.service;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.exception.EmbeddingServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * M1.4 - turns text into vectors with the Gemini embedding model (default gemini-embedding-001).
 *
 * The chat model (Flash) cannot create embeddings, so this calls the Gemini embedding REST API directly
 * with the same GEMINI_API_KEY. Documents use task type RETRIEVAL_DOCUMENT and questions use
 * RETRIEVAL_QUERY; Member 2 must call embedQuery() so questions and chunks use the same model and size.
 * The API key is only sent in the x-goog-api-key header and is never logged.
 */
@Service
public class EmbeddingService {

    private static final Logger log = LoggerFactory.getLogger(EmbeddingService.class);

    private final RagProperties props;
    private final RestClient client;
    private final String apiKey;

    @Autowired
    public EmbeddingService(RagProperties props,
                            RestClient.Builder builder,
                            @Value("${spring.ai.google.genai.api-key:}") String chatApiKey) {
        this(props, buildClient(props, builder),
                props.getEmbedding().getApiKey() != null && !props.getEmbedding().getApiKey().isBlank()
                        ? props.getEmbedding().getApiKey() : chatApiKey);
    }

    /** Also used by tests with a RestClient bound to a mock server. */
    public EmbeddingService(RagProperties props, RestClient client, String apiKey) {
        this.props = props;
        this.client = client;
        this.apiKey = apiKey;
    }

    private static RestClient buildClient(RagProperties props, RestClient.Builder builder) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration timeout = Duration.ofSeconds(props.getEmbedding().getTimeoutSeconds());
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return builder.clone()
                .baseUrl(props.getEmbedding().getBaseUrl())
                .requestFactory(factory)
                .build();
    }

    public String modelName() {
        return props.getEmbedding().getModel();
    }

    public int dimensions() {
        return props.getEmbedding().getDimensions();
    }

    /** Vectors for document chunks, in the same order as the input. */
    public List<float[]> embedDocuments(List<String> texts) {
        return embedAll(texts, "RETRIEVAL_DOCUMENT");
    }

    /** Vector for a user question (used by Member 2's search). */
    public float[] embedQuery(String text) {
        return embedAll(List.of(text), "RETRIEVAL_QUERY").get(0);
    }

    private List<float[]> embedAll(List<String> texts, String taskType) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new EmbeddingServiceException(
                    "GEMINI_API_KEY is not configured, so documents cannot be embedded.");
        }
        List<float[]> out = new ArrayList<>(texts.size());
        int batch = Math.max(1, Math.min(100, props.getEmbedding().getBatchSize()));
        for (int i = 0; i < texts.size(); i += batch) {
            out.addAll(embedBatch(texts.subList(i, Math.min(texts.size(), i + batch)), taskType));
        }
        return out;
    }

    private List<float[]> embedBatch(List<String> texts, String taskType) {
        RagProperties.Embedding cfg = props.getEmbedding();
        List<Map<String, Object>> requests = new ArrayList<>();
        for (String text : texts) {
            requests.add(Map.of(
                    "model", "models/" + cfg.getModel(),
                    "content", Map.of("parts", List.of(Map.of("text", text))),
                    "taskType", taskType,
                    "outputDimensionality", cfg.getDimensions()));
        }
        Map<String, Object> body = Map.of("requests", requests);

        int attempts = Math.max(1, cfg.getMaxRetries());
        for (int attempt = 1; ; attempt++) {
            try {
                JsonNode response = client.post()
                        .uri("/models/{model}:batchEmbedContents", cfg.getModel())
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(body)
                        .retrieve()
                        .body(JsonNode.class);
                return parse(response, texts.size());
            } catch (RestClientResponseException ex) {
                int status = ex.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                log.warn("Embedding request failed with HTTP {} (attempt {}/{})", status, attempt, attempts);
                if (!retryable || attempt >= attempts) throw mapStatus(status, ex);
            } catch (ResourceAccessException ex) {
                log.warn("Embedding service not reachable (attempt {}/{}): {}", attempt, attempts, ex.getMessage());
                if (attempt >= attempts) {
                    throw new EmbeddingServiceException(
                            "The embedding service could not be reached. Please try again.", ex);
                }
            }
            pause(cfg.getRetryBackoffMs() * (1L << (attempt - 1)));
        }
    }

    private List<float[]> parse(JsonNode response, int expected) {
        JsonNode embeddings = response == null ? null : response.path("embeddings");
        if (embeddings == null || !embeddings.isArray() || embeddings.size() != expected) {
            throw new EmbeddingServiceException("The embedding service returned an unexpected response.");
        }
        int dims = props.getEmbedding().getDimensions();
        List<float[]> vectors = new ArrayList<>(expected);
        for (JsonNode item : embeddings) {
            JsonNode values = item.path("values");
            if (!values.isArray() || values.size() != dims) {
                throw new EmbeddingServiceException(
                        "The embedding model returned vectors of the wrong size (expected " + dims + ").");
            }
            float[] v = new float[dims];
            for (int i = 0; i < dims; i++) v[i] = (float) values.get(i).asDouble();
            vectors.add(normalize(v));
        }
        return vectors;
    }

    /** Vectors shorter than the model's full size are not unit length, so scale them to length 1. */
    static float[] normalize(float[] v) {
        double sum = 0;
        for (float x : v) sum += (double) x * x;
        double norm = Math.sqrt(sum);
        if (norm == 0) return v;
        for (int i = 0; i < v.length; i++) v[i] = (float) (v[i] / norm);
        return v;
    }

    private EmbeddingServiceException mapStatus(int status, Exception cause) {
        String message = switch (status) {
            case 400 -> "The embedding service rejected the request.";
            case 401, 403 -> "The Gemini API key is missing, invalid or not allowed to use the embedding model.";
            case 404 -> "The embedding model was not found. Check rag.embedding.model.";
            case 429 -> "The Gemini embedding quota was exceeded. Please wait a minute and try again.";
            default -> "The embedding service is temporarily unavailable. Please try again.";
        };
        return new EmbeddingServiceException(message, cause);
    }

    private static void pause(long millis) {
        if (millis <= 0) return;
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new EmbeddingServiceException("The embedding request was interrupted.", ex);
        }
    }
}
