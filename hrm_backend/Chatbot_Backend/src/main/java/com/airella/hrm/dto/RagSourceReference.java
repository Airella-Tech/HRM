
package com.airella.hrm.dto;

import java.util.UUID;

public record RagSourceReference(
        UUID documentId,
        String documentTitle,
        String fileName,
        Integer pageNumber,
        String heading,
        double similarity
) {
}
