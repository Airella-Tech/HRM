
package com.airella.hrm.rag.retrieval;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** Retrieval settings (M2.2). Defaults work without any change; override under rag.retrieval in application.yml. */
@Component
@ConfigurationProperties(prefix = "rag.retrieval")
@Getter
@Setter
public class RagRetrievalProperties {

    /** How many chunks to return. */
    private int topK = 5;

    /** Hard upper limit, so nobody can ask for the whole database. */
    private int maxTopK = 10;

    /** Chunks less similar than this (0 to 1, cosine) are dropped. Tune with real questions. */
    private double minSimilarity = 0.55;
}