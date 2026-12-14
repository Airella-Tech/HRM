package com.airella.hrm.rag.service;

import com.airella.hrm.rag.entity.DocumentFileType;

/** An upload that passed every check. Only this object is passed to the rest of the pipeline. */
public record ValidatedUpload(String fileName, DocumentFileType type, byte[] bytes) {
}
