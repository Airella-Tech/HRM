package com.airella.hrm.rag;

import com.airella.hrm.dto.ErrorResponse;
import com.airella.hrm.rag.exception.UploadLimitExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;

class UploadLimitExceptionHandlerTest {

    @Test
    void tooLargeUploadGives413WithAClearMessage() {
        ResponseEntity<ErrorResponse> response = new UploadLimitExceptionHandler()
                .tooLarge(new MaxUploadSizeExceededException(10L * 1024 * 1024));

        assertThat(response.getStatusCode().value()).isEqualTo(413);
        assertThat(response.getBody().message()).contains("larger than the allowed");
    }
}
