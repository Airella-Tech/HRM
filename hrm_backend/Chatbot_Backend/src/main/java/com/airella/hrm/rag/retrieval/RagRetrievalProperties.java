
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

        /** Chunks less similar than this (0 to 1, cosine) are dropped. Measured: right answers ~0.70+, unrelated ~0.55 or less. */
    private double minSimilarity = 0.62;

    /** Also drop chunks scoring more than this below the best match, so weak neighbours are not sent to the AI. */
    private double maxScoreGap = 0.06;
}