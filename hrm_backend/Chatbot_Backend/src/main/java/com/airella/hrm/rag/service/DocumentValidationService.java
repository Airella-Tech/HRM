package com.airella.hrm.rag.service;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.entity.DocumentFileType;
import com.airella.hrm.rag.exception.DocumentValidationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Locale;

/**
 * M1.1 - checks an upload before anything is processed: not empty, size limit, allowed type.
 * The type is decided from the file extension AND the real file content (magic bytes), never from the
 * Content-Type header, because the client controls that header.
 */
@Service
public class DocumentValidationService {

    private final RagProperties props;

    public DocumentValidationService(RagProperties props) {
        this.props = props;
    }

    public ValidatedUpload validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new DocumentValidationException("The uploaded file is empty.");
        }
        long max = props.getUpload().getMaxFileSizeBytes();
        if (file.getSize() > max) {
            throw new DocumentValidationException(
                    "The file is too large. The maximum size is " + (max / (1024 * 1024)) + " MB.");
        }
        String fileName = cleanFileName(file.getOriginalFilename());
        DocumentFileType type = typeFromExtension(fileName);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new DocumentValidationException("The uploaded file could not be read.");
        }
        return validateBytes(fileName, type, bytes);
    }

    /** Separate from validate(MultipartFile) so it can be unit tested with plain bytes. */
    ValidatedUpload validateBytes(String fileName, DocumentFileType type, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new DocumentValidationException("The uploaded file is empty.");
        }
        switch (type) {
            case PDF -> {
                if (!startsWith(bytes, '%', 'P', 'D', 'F', '-')) {
                    throw new DocumentValidationException("The file is not a valid PDF.");
                }
            }
            case DOCX -> {
                // A .docx is a zip archive; legacy .doc files are not supported.
                if (!startsWith(bytes, 'P', 'K', 3, 4)) {
                    throw new DocumentValidationException(
                            "The file is not a valid .docx document (old .doc files are not supported).");
                }
            }
            case TXT -> {
                for (byte b : bytes) {
                    if (b == 0) {
                        throw new DocumentValidationException("The file is not a plain text file.");
                    }
                }
            }
        }
        return new ValidatedUpload(fileName, type, bytes);
    }

    private static boolean startsWith(byte[] bytes, int... prefix) {
        if (bytes.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((bytes[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }

    static DocumentFileType typeFromExtension(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) return DocumentFileType.PDF;
        if (lower.endsWith(".docx")) return DocumentFileType.DOCX;
        if (lower.endsWith(".txt")) return DocumentFileType.TXT;
        throw new DocumentValidationException("Unsupported file type. Upload a PDF, DOCX or TXT file.");
    }

    /** Keeps only the file name (no folders) and removes control characters. */
    static String cleanFileName(String original) {
        if (original == null || original.isBlank()) {
            throw new DocumentValidationException("The uploaded file has no name.");
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        if (name.isEmpty()) {
            throw new DocumentValidationException("The uploaded file has no name.");
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }
}
