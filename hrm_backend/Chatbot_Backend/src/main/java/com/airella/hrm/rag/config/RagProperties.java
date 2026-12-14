package com.airella.hrm.rag.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** All Member 1 (document ingestion) settings. Bound from the "rag" section of application.yml. */
@Component
@ConfigurationProperties(prefix = "rag")
@Getter
@Setter
public class RagProperties {

    /** Turn the whole pipeline off without removing code. */
    private boolean enabled = true;

    private Upload upload = new Upload();
    private Chunking chunking = new Chunking();
    private Embedding embedding = new Embedding();

    @Getter
    @Setter
    public static class Upload {
        private long maxFileSizeBytes = 10L * 1024 * 1024;
        private int maxPages = 500;
        private int maxTextChars = 2_000_000;
    }

    @Getter
    @Setter
    public static class Chunking {
        /** Target maximum characters per chunk (about 250 tokens at 1000). */
        private int sizeChars = 1000;
        /** Characters repeated at the start of the next chunk of the same section. */
        private int overlapChars = 150;
        /** A last chunk shorter than this is merged into the previous one of the same section. */
        private int minChars = 100;
        private int maxChunksPerDocument = 2000;
    }

    @Getter
    @Setter
    public static class Embedding {
        private String apiKey = "";
        private String baseUrl = "https://generativelanguage.googleapis.com/v1beta";
        private String model = "gemini-embedding-001";
        /** Must match the vector(N) column. Changing it later needs a new column/table. */
        private int dimensions = 768;
        private int batchSize = 50;
        private int maxRetries = 3;
        private long retryBackoffMs = 1000;
        private int timeoutSeconds = 30;
    }
}
