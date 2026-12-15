package com.airella.hrm.rag.service;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.exception.DocumentProcessingException;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * M1.3 - splits extracted text into chunks for embedding.
 *
 * Rules:
 *  - A chunk never mixes two sections: a new heading always starts a new chunk.
 *  - A chunk is filled with whole sentences up to rag.chunking.size-chars.
 *  - Inside one section, the next chunk starts with the last sentence(s) of the previous one
 *    (rag.chunking.overlap-chars) so an answer that crosses a boundary is not lost.
 *  - A sentence longer than the limit is cut at word boundaries.
 *  - Each chunk remembers its heading and the page where it starts.
 *
 * Headings are found from "# Heading" lines (DOCX / markdown) or by shape: a short line without
 * sentence punctuation in Title Case, ALL CAPS or numbered ("2. Leave Entitlement").
 */
@Service
public class DocumentChunkingService {

    private static final Pattern SENTENCE_END =
            Pattern.compile("(?<=[.!?])\\s+(?=[\\p{Lu}\\p{N}\"“'(\\[])");
    private static final Pattern BULLET = Pattern.compile("^([-•*–·]|\\d+[.)]|[a-zA-Z][.)])\\s+.*");
    private static final Pattern NUMBER_PREFIX = Pattern.compile("^(\\d+(\\.\\d+)*[.)]?|[A-Za-z][.)])\\s+");
    private static final Set<String> SMALL_WORDS = Set.of(
            "a", "an", "and", "or", "of", "the", "to", "in", "for", "on", "at", "by", "with", "from", "as", "vs");

    private final RagProperties props;

    public DocumentChunkingService(RagProperties props) {
        this.props = props;
    }

    private record Segment(String text, Integer page, String heading, boolean newParagraph) {
    }

    public List<TextChunk> chunk(List<ExtractedPage> pages) {
        int size = Math.max(200, props.getChunking().getSizeChars());
        int overlap = Math.max(0, Math.min(props.getChunking().getOverlapChars(), size / 2));
        int minChars = Math.max(0, props.getChunking().getMinChars());

        List<Segment> segments = toSegments(pages);

        List<List<Segment>> groups = new ArrayList<>();   // segments of each emitted chunk
        List<Integer> overlapCounts = new ArrayList<>();  // how many leading segments are repeated overlap
        List<Segment> cur = new ArrayList<>();
        int curLen = 0;
        int curOverlap = 0;
        String curHeading = null;

        for (Segment original : segments) {
            for (Segment piece : splitLong(original, size)) {
                if (!cur.isEmpty() && !Objects.equals(piece.heading(), curHeading)) {
                    groups.add(cur);
                    overlapCounts.add(curOverlap);
                    cur = new ArrayList<>();
                    curLen = 0;
                    curOverlap = 0;
                }
                int add = piece.text().length() + 1;
                if (!cur.isEmpty() && curLen + add > size) {
                    groups.add(cur);
                    overlapCounts.add(curOverlap);
                    List<Segment> tail = overlapTail(cur, overlap);
                    int tailLen = length(tail);
                    if (tailLen + add > size) {
                        tail = new ArrayList<>();
                        tailLen = 0;
                    }
                    cur = new ArrayList<>(tail);
                    curLen = tailLen;
                    curOverlap = tail.size();
                }
                cur.add(piece);
                curLen += add;
                curHeading = piece.heading();
            }
        }
        if (!cur.isEmpty()) {
            groups.add(cur);
            overlapCounts.add(curOverlap);
        }

        List<TextChunk> chunks = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++) {
            List<Segment> segs = groups.get(g);
            String content = join(segs, 0);
            if (content.isBlank()) continue;
            boolean isLast = g == groups.size() - 1;
            if (isLast && !chunks.isEmpty()) {
                // Merge a tiny last piece into the previous chunk of the same section.
                String newText = join(segs, overlapCounts.get(g));
                TextChunk prev = chunks.get(chunks.size() - 1);
                if (!newText.isBlank() && newText.length() < minChars
                        && Objects.equals(prev.heading(), segs.get(0).heading())
                        && prev.content().length() + newText.length() + 1 <= size * 5 / 4) {
                    chunks.set(chunks.size() - 1, new TextChunk(
                            prev.index(), prev.content() + " " + newText, prev.heading(), prev.pageNumber()));
                    continue;
                }
            }
            chunks.add(new TextChunk(chunks.size(), content, segs.get(0).heading(), segs.get(0).page()));
        }

        if (chunks.size() > props.getChunking().getMaxChunksPerDocument()) {
            throw new DocumentProcessingException(
                    "The document is too large to process (more than "
                            + props.getChunking().getMaxChunksPerDocument() + " sections).");
        }
        return chunks;
    }

    // ---------------------------------------------------------------- segments

    private List<Segment> toSegments(List<ExtractedPage> pages) {
        List<Segment> out = new ArrayList<>();
        String heading = null;
        for (ExtractedPage page : pages) {
            StringBuilder para = new StringBuilder();
            for (String line : page.text().split("\n", -1)) {
                String t = line.strip();
                if (t.isEmpty()) {
                    flush(para, page.pageNumber(), heading, out);
                } else if (t.startsWith("# ") && t.length() > 2) {
                    flush(para, page.pageNumber(), heading, out);
                    heading = cleanHeading(t.substring(2));
                } else if (looksLikeHeading(t)) {
                    flush(para, page.pageNumber(), heading, out);
                    heading = cleanHeading(t);
                } else if (BULLET.matcher(t).matches()) {
                    flush(para, page.pageNumber(), heading, out);
                    para.append(t);
                } else {
                    if (para.length() > 0) para.append(' ');
                    para.append(t);
                }
            }
            flush(para, page.pageNumber(), heading, out);
        }
        return out;
    }

    private void flush(StringBuilder para, Integer page, String heading, List<Segment> out) {
        if (para.length() == 0) return;
        String[] sentences = SENTENCE_END.split(para.toString().strip());
        boolean first = true;
        for (String s : sentences) {
            String text = s.strip();
            if (text.isEmpty()) continue;
            out.add(new Segment(text, page, heading, first));
            first = false;
        }
        para.setLength(0);
    }

    private static String cleanHeading(String raw) {
        String h = raw.strip();
        while (h.endsWith(":")) h = h.substring(0, h.length() - 1).strip();
        return h.length() > 200 ? h.substring(0, 200) : h;
    }

    static boolean looksLikeHeading(String line) {
        if (line.length() > 100) return false;
        char last = line.charAt(line.length() - 1);
        if (last == '.' || last == '!' || last == '?' || last == ',' || last == ';') return false;
        if (line.matches("^[-•*–·]\\s.*")) return false;
        String body = NUMBER_PREFIX.matcher(line).replaceFirst("");
        if (body.isBlank() || line.split("\\s+").length > 12) return false;
        if (!body.matches(".*\\p{L}.*")) return false;
        return isAllCaps(body) || isTitleCase(body);
    }

    private static boolean isAllCaps(String s) {
        return s.equals(s.toUpperCase(Locale.ROOT)) && s.matches(".*\\p{Lu}.*");
    }

    private static boolean isTitleCase(String s) {
        String[] words = s.split("\\s+");
        for (int i = 0; i < words.length; i++) {
            String w = words[i].replaceAll("^[^\\p{L}\\p{N}]+", "");
            if (w.isEmpty()) continue;
            if (i > 0 && SMALL_WORDS.contains(w.toLowerCase(Locale.ROOT))) continue;
            if (!Character.isUpperCase(w.codePointAt(0)) && !Character.isDigit(w.codePointAt(0))) {
                return false;
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- helpers

    /** A sentence longer than the chunk size is cut at word boundaries. */
    private static List<Segment> splitLong(Segment seg, int size) {
        if (seg.text().length() <= size) return List.of(seg);
        List<Segment> parts = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (String word : seg.text().split("\\s+")) {
            while (word.length() > size) {   // one huge "word" such as a long URL
                if (sb.length() > 0) {
                    parts.add(new Segment(sb.toString(), seg.page(), seg.heading(), first && parts.isEmpty()));
                    sb.setLength(0);
                }
                parts.add(new Segment(word.substring(0, size), seg.page(), seg.heading(), parts.isEmpty() && seg.newParagraph()));
                word = word.substring(size);
            }
            if (sb.length() + word.length() + 1 > size && sb.length() > 0) {
                parts.add(new Segment(sb.toString(), seg.page(), seg.heading(), parts.isEmpty() && seg.newParagraph()));
                sb.setLength(0);
            }
            if (sb.length() > 0) sb.append(' ');
            sb.append(word);
            first = false;
        }
        if (sb.length() > 0) {
            parts.add(new Segment(sb.toString(), seg.page(), seg.heading(), parts.isEmpty() && seg.newParagraph()));
        }
        return parts;
    }

    private static List<Segment> overlapTail(List<Segment> segs, int overlapChars) {
        List<Segment> tail = new ArrayList<>();
        if (overlapChars <= 0) return tail;
        int len = 0;
        for (int i = segs.size() - 1; i >= 0; i--) {
            int add = segs.get(i).text().length() + 1;
            if (len + add > overlapChars) break;
            tail.add(0, segs.get(i));
            len += add;
        }
        return tail;
    }

    private static int length(List<Segment> segs) {
        int len = 0;
        for (Segment s : segs) len += s.text().length() + 1;
        return len;
    }

    private static String join(List<Segment> segs, int from) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < segs.size(); i++) {
            Segment s = segs.get(i);
            if (sb.length() > 0) sb.append(s.newParagraph() ? "\n" : " ");
            sb.append(s.text());
        }
        return sb.toString().strip();
    }
}
