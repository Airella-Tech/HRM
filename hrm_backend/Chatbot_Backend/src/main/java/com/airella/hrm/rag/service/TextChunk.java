package com.airella.hrm.rag.service;

/** One searchable piece of a document. heading and pageNumber may be null. */
public record TextChunk(int index, String content, String heading, Integer pageNumber) {

    /** The text that is sent to the embedding model: the section heading gives the chunk its context. */
    public String embeddingText() {
        return heading == null || heading.isBlank() ? content : heading + "\n" + content;
    }
}
