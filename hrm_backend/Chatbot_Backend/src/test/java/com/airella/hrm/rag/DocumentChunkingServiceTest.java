package com.airella.hrm.rag;

import com.airella.hrm.rag.config.RagProperties;
import com.airella.hrm.rag.exception.DocumentProcessingException;
import com.airella.hrm.rag.service.DocumentChunkingService;
import com.airella.hrm.rag.service.ExtractedPage;
import com.airella.hrm.rag.service.TextChunk;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DocumentChunkingServiceTest {

    private DocumentChunkingService service(int size, int overlap, int min, int maxChunks) {
        RagProperties props = new RagProperties();
        props.getChunking().setSizeChars(size);
        props.getChunking().setOverlapChars(overlap);
        props.getChunking().setMinChars(min);
        props.getChunking().setMaxChunksPerDocument(maxChunks);
        return new DocumentChunkingService(props);
    }

    @Test
    void eachSectionBecomesItsOwnChunkWithItsHeading() {
        String text = """
                Employee Leave Policy

                Annual Leave

                Employees are entitled to annual leave according to the company's approved leave policy.

                Casual Leave

                Employees may request casual leave according to the applicable HR guidelines.
                """;
        List<TextChunk> chunks = service(1000, 150, 10, 100).chunk(List.of(new ExtractedPage(1, text)));

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).heading()).isEqualTo("Annual Leave");
        assertThat(chunks.get(0).content()).contains("annual leave").doesNotContain("casual leave");
        assertThat(chunks.get(1).heading()).isEqualTo("Casual Leave");
        assertThat(chunks.get(1).content()).contains("casual leave");
        assertThat(chunks).extracting(TextChunk::index).containsExactly(0, 1);
        assertThat(chunks).extracting(TextChunk::pageNumber).containsOnly(1);
    }

    @Test
    void embeddingTextStartsWithTheHeading() {
        List<TextChunk> chunks = service(1000, 150, 10, 100).chunk(List.of(
                new ExtractedPage(null, "# Work From Home\n\nStaff may work from home two days a week.")));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).heading()).isEqualTo("Work From Home");
        assertThat(chunks.get(0).embeddingText()).startsWith("Work From Home\n");
        assertThat(chunks.get(0).pageNumber()).isNull();
    }

    @Test
    void longSectionIsSplitIntoSeveralChunksWithOverlapAndNoSentenceCutInTheMiddle() {
        StringBuilder sb = new StringBuilder("Medical Leave\n\n");
        for (int i = 1; i <= 30; i++) {
            sb.append("Sentence number ").append(i).append(" explains the medical leave rule in detail. ");
        }
        List<TextChunk> chunks = service(300, 100, 10, 100).chunk(List.of(new ExtractedPage(1, sb.toString())));

        assertThat(chunks.size()).isGreaterThan(3);
        for (int i = 0; i < chunks.size(); i++) {
            TextChunk c = chunks.get(i);
            assertThat(c.content().length()).isLessThanOrEqualTo(300);
            assertThat(c.heading()).isEqualTo("Medical Leave");
            assertThat(c.content()).endsWith("in detail.");       // whole sentences only
            assertThat(c.content()).startsWith("Sentence number");
            if (i > 0) {
                // overlap: the next chunk repeats the last sentence of the previous one
                String lastSentence = chunks.get(i - 1).content()
                        .substring(chunks.get(i - 1).content().lastIndexOf("Sentence number"));
                assertThat(c.content()).startsWith(lastSentence);
            }
        }
    }

    @Test
    void chunkRemembersThePageWhereItStarts() {
        List<TextChunk> chunks = service(1000, 150, 10, 100).chunk(List.of(
                new ExtractedPage(1, "Attendance Rules\n\nStaff must clock in before nine."),
                new ExtractedPage(2, "Overtime Rules\n\nOvertime must be approved in advance.")));

        assertThat(chunks).hasSize(2);
        assertThat(chunks.get(0).pageNumber()).isEqualTo(1);
        assertThat(chunks.get(1).pageNumber()).isEqualTo(2);
        assertThat(chunks.get(1).heading()).isEqualTo("Overtime Rules");
    }

    @Test
    void aVeryLongSentenceIsCutAtWordBoundaries() {
        String longSentence = ("word ".repeat(400)).trim() + ".";
        List<TextChunk> chunks = service(300, 0, 10, 100).chunk(List.of(new ExtractedPage(1, longSentence)));

        assertThat(chunks.size()).isGreaterThan(1);
        assertThat(chunks).allSatisfy(c -> assertThat(c.content().length()).isLessThanOrEqualTo(300));
    }

    @Test
    void tinyLastPieceIsMergedIntoThePreviousChunkOfTheSameSection() {
        StringBuilder sb = new StringBuilder("Dress Code\n\n");
        sb.append("This first sentence is a little bit longer than the others in this section of the policy. ");
        sb.append("This second sentence also takes up some room in the very same section of the policy. ");
        sb.append("Done.");
        List<TextChunk> chunks = service(200, 0, 50, 100).chunk(List.of(new ExtractedPage(1, sb.toString())));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).content()).endsWith("Done.");
    }

    @Test
    void textWithoutHeadingsStillProducesChunks() {
        List<TextChunk> chunks = service(1000, 150, 10, 100).chunk(List.of(
                new ExtractedPage(null, "employees should keep their work area tidy. report problems to hr.")));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).heading()).isNull();
    }

    @Test
    void numberedHeadingsAreRecognisedButNumberedSentencesAreNot() {
        List<TextChunk> chunks = service(1000, 150, 10, 100).chunk(List.of(new ExtractedPage(1,
                "2. Leave Entitlement\n\nEvery employee gets leave.\n\n1. Submit the form to your manager.\n")));

        assertThat(chunks).hasSize(1);
        assertThat(chunks.get(0).heading()).isEqualTo("2. Leave Entitlement");
        assertThat(chunks.get(0).content()).contains("Submit the form");
    }

    @Test
    void blankPagesGiveNoChunks() {
        assertThat(service(1000, 150, 10, 100).chunk(List.of(new ExtractedPage(1, "   \n\n  ")))).isEmpty();
    }

    @Test
    void tooManyChunksAreRejected() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 50; i++) sb.append("Section ").append(i).append("\n\nSome text for this section.\n\n");
        assertThatThrownBy(() -> service(1000, 0, 0, 10).chunk(List.of(new ExtractedPage(1, sb.toString()))))
                .isInstanceOf(DocumentProcessingException.class);
    }
}
