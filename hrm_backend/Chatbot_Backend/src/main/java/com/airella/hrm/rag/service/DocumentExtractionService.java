package com.airella.hrm.rag.service;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.exception.DocumentProcessingException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.IBodyElement;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * M1.2 - reads the text out of a PDF, DOCX or TXT file.
 * Headings found in a DOCX (Word "Heading" styles) are written as "# Heading" lines so the chunker can
 * keep them. Scanned PDFs (pictures of text) have no text layer and are rejected with a clear message.
 */
@Service
public class DocumentExtractionService {

    private final RagProperties props;

    public DocumentExtractionService(RagProperties props) {
        this.props = props;
    }

    public List<ExtractedPage> extract(ValidatedUpload upload) {
        List<ExtractedPage> pages = switch (upload.type()) {
            case PDF -> extractPdf(upload.bytes());
            case DOCX -> extractDocx(upload.bytes());
            case TXT -> extractTxt(upload.bytes());
        };
        long total = pages.stream().mapToLong(p -> p.text().length()).sum();
        if (total == 0) {
            throw new DocumentProcessingException(
                    "No readable text was found in the document. Scanned (image-only) documents are not supported.");
        }
        if (total > props.getUpload().getMaxTextChars()) {
            throw new DocumentProcessingException("The document contains too much text to process.");
        }
        return pages;
    }

    List<ExtractedPage> extractPdf(byte[] bytes) {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            int pageCount = doc.getNumberOfPages();
            if (pageCount > props.getUpload().getMaxPages()) {
                throw new DocumentProcessingException(
                        "The PDF has too many pages (maximum " + props.getUpload().getMaxPages() + ").");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<ExtractedPage> pages = new ArrayList<>();
            for (int p = 1; p <= pageCount; p++) {
                stripper.setStartPage(p);
                stripper.setEndPage(p);
                String text = normalize(stripper.getText(doc));
                if (!text.isBlank()) {
                    pages.add(new ExtractedPage(p, text));
                }
            }
            return pages;
        } catch (InvalidPasswordException ex) {
            throw new DocumentProcessingException("The PDF is password protected and cannot be read.");
        } catch (DocumentProcessingException ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw new DocumentProcessingException("The PDF could not be read. It may be damaged.", ex);
        }
    }

    List<ExtractedPage> extractDocx(byte[] bytes) {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            StringBuilder sb = new StringBuilder();
            for (IBodyElement element : doc.getBodyElements()) {
                if (element instanceof XWPFParagraph paragraph) {
                    appendParagraph(sb, paragraph);
                } else if (element instanceof XWPFTable table) {
                    appendTable(sb, table);
                }
            }
            String text = normalize(sb.toString());
            return text.isBlank() ? List.of() : List.of(new ExtractedPage(null, text));
        } catch (IOException | RuntimeException ex) {
            throw new DocumentProcessingException("The DOCX file could not be read. It may be damaged.", ex);
        }
    }

    private static void appendParagraph(StringBuilder sb, XWPFParagraph paragraph) {
        String text = paragraph.getText();
        if (text == null || text.isBlank()) {
            sb.append("\n");
            return;
        }
        String style = paragraph.getStyle();
        boolean heading = style != null && style.toLowerCase().startsWith("heading");
        String name = paragraph.getStyleID();
        if (!heading && name != null) {
            String lower = name.toLowerCase();
            heading = lower.startsWith("heading") || lower.equals("title");
        }
        sb.append("\n");
        sb.append(heading ? "# " + text.trim() : text.trim());
        sb.append("\n\n");
    }

    private static void appendTable(StringBuilder sb, XWPFTable table) {
        sb.append("\n");
        for (XWPFTableRow row : table.getRows()) {
            List<String> cells = new ArrayList<>();
            for (XWPFTableCell cell : row.getTableCells()) {
                String t = cell.getText();
                if (t != null && !t.isBlank()) cells.add(t.trim().replaceAll("\\s+", " "));
            }
            if (!cells.isEmpty()) {
                sb.append(String.join(" | ", cells)).append("\n\n");
            }
        }
    }

    List<ExtractedPage> extractTxt(byte[] bytes) {
        String text;
        try {
            // Strict UTF-8 first; fall back to Windows-1252 for files saved by old editors.
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            text = new String(bytes, java.nio.charset.Charset.forName("windows-1252"));
        }
        if (!text.isEmpty() && text.charAt(0) == '﻿') {
            text = text.substring(1);
        }
        text = normalize(text);
        return text.isBlank() ? List.of() : List.of(new ExtractedPage(null, text));
    }

    /** Unified line endings, no control characters, no runs of blank lines. */
    static String normalize(String raw) {
        if (raw == null) return "";
        String s = raw.replace("\r\n", "\n").replace('\r', '\n').replace(' ', ' ');
        s = s.replaceAll("[\\p{Cntrl}&&[^\n\t]]", "");
        s = s.replaceAll("[ \t]+\n", "\n");
        s = s.replaceAll("\n{3,}", "\n\n");
        return s.strip();
    }
}
