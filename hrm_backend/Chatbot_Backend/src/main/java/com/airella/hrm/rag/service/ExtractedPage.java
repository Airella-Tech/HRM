package com.airella.hrm.rag.service;

/** Text of one page. DOCX and TXT have no real pages, so they use a single page with pageNumber null. */
public record ExtractedPage(Integer pageNumber, String text) {
}
