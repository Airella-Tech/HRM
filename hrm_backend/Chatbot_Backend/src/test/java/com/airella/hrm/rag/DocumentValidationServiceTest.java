package com.airella.hrm.rag;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.entity.DocumentFileType;
import com.airella.hrm.rag.exception.DocumentValidationException;
import com.airella.hrm.rag.service.DocumentValidationService;
import com.airella.hrm.rag.service.ValidatedUpload;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentValidationServiceTest {

    private final RagProperties props = new RagProperties();
    private final DocumentValidationService service = new DocumentValidationService(props);

    private static MockMultipartFile file(String name, byte[] bytes) {
        return new MockMultipartFile("file", name, "application/octet-stream", bytes);
    }

    @Test
    void acceptsPdfDocxAndTxtWhenContentMatchesTheExtension() {
        ValidatedUpload pdf = service.validate(file("Handbook.pdf", "%PDF-1.7 data".getBytes(StandardCharsets.US_ASCII)));
        ValidatedUpload docx = service.validate(file("Policy.DOCX", new byte[]{'P', 'K', 3, 4, 1, 2}));
        ValidatedUpload txt = service.validate(file("notes.txt", "Leave policy".getBytes(StandardCharsets.UTF_8)));

        assertThat(pdf.type()).isEqualTo(DocumentFileType.PDF);
        assertThat(docx.type()).isEqualTo(DocumentFileType.DOCX);
        assertThat(txt.type()).isEqualTo(DocumentFileType.TXT);
    }

    @Test
    void rejectsEmptyFile() {
        assertThatThrownBy(() -> service.validate(file("a.pdf", new byte[0])))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("empty");
    }

    @Test
    void rejectsUnsupportedExtension() {
        assertThatThrownBy(() -> service.validate(file("virus.exe", new byte[]{1, 2, 3})))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("Unsupported");
        assertThatThrownBy(() -> service.validate(file("old.doc", new byte[]{1, 2, 3})))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("Unsupported");
    }

    @Test
    void rejectsFileWhoseContentDoesNotMatchItsExtension() {
        assertThatThrownBy(() -> service.validate(file("fake.pdf", "just text".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("PDF");
        assertThatThrownBy(() -> service.validate(file("fake.docx", "just text".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("docx");
        assertThatThrownBy(() -> service.validate(file("binary.txt", new byte[]{'a', 0, 'b'})))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("plain text");
    }

    @Test
    void rejectsFileOverTheSizeLimit() {
        props.getUpload().setMaxFileSizeBytes(10);
        assertThatThrownBy(() -> service.validate(file("big.txt", "this is more than ten bytes".getBytes())))
                .isInstanceOf(DocumentValidationException.class).hasMessageContaining("too large");
    }

    @Test
    void removesFoldersFromTheFileName() {
        ValidatedUpload up = service.validate(file("C:\\Users\\me\\..\\Handbook.txt", "hello".getBytes()));
        assertThat(up.fileName()).isEqualTo("Handbook.txt");
    }

    @Test
    void rejectsMissingFile() {
        assertThatThrownBy(() -> service.validate(null)).isInstanceOf(DocumentValidationException.class);
    }
}
