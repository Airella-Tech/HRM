package com.airella.hrm.rag;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.entity.DocumentFileType;
import com.airella.hrm.rag.exception.DocumentProcessingException;
import com.airella.hrm.rag.service.DocumentExtractionService;
import com.airella.hrm.rag.service.ExtractedPage;
import com.airella.hrm.rag.service.ValidatedUpload;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentExtractionServiceTest {

    private final DocumentExtractionService service = new DocumentExtractionService(new RagProperties());

    private static byte[] pdf(String... pageTexts) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (!text.isEmpty()) {
                    try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                        cs.beginText();
                        cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        cs.newLineAtOffset(50, 700);
                        cs.showText(text);
                        cs.endText();
                    }
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void extractsTextPageByPageFromAPdf() throws Exception {
        List<ExtractedPage> pages = service.extract(new ValidatedUpload(
                "p.pdf", DocumentFileType.PDF, pdf("Annual Leave Policy", "Casual Leave Policy")));

        assertThat(pages).hasSize(2);
        assertThat(pages.get(0).pageNumber()).isEqualTo(1);
        assertThat(pages.get(0).text()).contains("Annual Leave Policy");
        assertThat(pages.get(1).pageNumber()).isEqualTo(2);
        assertThat(pages.get(1).text()).contains("Casual Leave Policy");
    }

    @Test
    void pdfWithoutAnyTextIsRejectedWithAClearMessage() throws Exception {
        assertThatThrownBy(() -> service.extract(new ValidatedUpload(
                "scan.pdf", DocumentFileType.PDF, pdf(""))))
                .isInstanceOf(DocumentProcessingException.class)
                .hasMessageContaining("No readable text");
    }

    @Test
    void damagedPdfIsRejected() {
        assertThatThrownBy(() -> service.extract(new ValidatedUpload(
                "bad.pdf", DocumentFileType.PDF, "%PDF-1.4 this is not a real pdf".getBytes(StandardCharsets.US_ASCII))))
                .isInstanceOf(DocumentProcessingException.class);
    }

    @Test
    void extractsParagraphsHeadingsAndTablesFromADocx() throws Exception {
        byte[] bytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            XWPFParagraph heading = doc.createParagraph();
            heading.setStyle("Heading1");
            heading.createRun().setText("Annual Leave");
            doc.createParagraph().createRun().setText("Employees receive twenty days of annual leave.");
            XWPFTable table = doc.createTable(1, 2);
            table.getRow(0).getCell(0).setText("Grade");
            table.getRow(0).getCell(1).setText("Days");
            doc.write(out);
            bytes = out.toByteArray();
        }

        List<ExtractedPage> pages = service.extract(new ValidatedUpload("p.docx", DocumentFileType.DOCX, bytes));

        assertThat(pages).hasSize(1);
        assertThat(pages.get(0).pageNumber()).isNull();
        assertThat(pages.get(0).text())
                .contains("# Annual Leave")
                .contains("Employees receive twenty days of annual leave.")
                .contains("Grade | Days");
    }

    @Test
    void damagedDocxIsRejected() {
        assertThatThrownBy(() -> service.extract(new ValidatedUpload(
                "bad.docx", DocumentFileType.DOCX, new byte[]{'P', 'K', 3, 4, 0, 0, 0})))
                .isInstanceOf(DocumentProcessingException.class);
    }

    @Test
    void readsUtf8TextAndWindows1252Text() {
        List<ExtractedPage> utf8 = service.extract(new ValidatedUpload(
                "a.txt", DocumentFileType.TXT, "\uFEFFCaf\u00e9 policy\r\n\r\n\r\n\r\nSecond".getBytes(StandardCharsets.UTF_8)));
        assertThat(utf8.get(0).text()).isEqualTo("Caf\u00e9 policy\n\nSecond");

        byte[] legacy = {'C', 'a', 'f', (byte) 0xE9, ' ', 'p', 'o', 'l', 'i', 'c', 'y'};
        List<ExtractedPage> win = service.extract(new ValidatedUpload("b.txt", DocumentFileType.TXT, legacy));
        assertThat(win.get(0).text()).isEqualTo("Caf\u00e9 policy");
    }

    @Test
    void blankTextFileIsRejected() {
        assertThatThrownBy(() -> service.extract(new ValidatedUpload(
                "blank.txt", DocumentFileType.TXT, "  \n \n".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(DocumentProcessingException.class);
    }
}
