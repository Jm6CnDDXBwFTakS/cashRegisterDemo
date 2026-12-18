package com.example.cashregister.app.rest;

import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;

import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests {@link ChangeExceptionHandler#handleInvalidInput(InvalidInputExceptionBase)} directly, to control the cause
 * chain's exact shape: a cause without a message, which a request cannot easily produce, and a cause whose message an
 * earlier message in the chain already contains, which a request over the size limit also produces (see
 * {@code ChangeControllerTests.calculateChange_tooLarge_badRequest_test}).
 */
public class ChangeExceptionHandlerTests {
    /**
     * A cause without a message, e.g. a bare {@link IllegalStateException}, is left out of the detail.
     */
    @Test
    public void handleInvalidInput_causeWithoutMessage_leftOut_test() {
        final MockInvalidInputException exception =
                new MockInvalidInputException("outer", new IllegalStateException());

        final ChangeExceptionHandler handler = new ChangeExceptionHandler();
        final ProblemDetail problemDetail = handler.handleInvalidInput(exception);

        MatcherAssert.assertThat(problemDetail.getStatus(), equalTo(400));
        MatcherAssert.assertThat(problemDetail.getDetail(), equalTo("outer"));
    }

    /**
     * A cause whose message an earlier message in the chain already contains is left out, e.g. {@code why}, which the
     * middle cause's {@code what: why} contains; one no earlier message contains is added, e.g. {@code what: why}.
     */
    @Test
    public void handleInvalidInput_repeatedMessage_leftOut_test() {
        final IllegalStateException innermost = new IllegalStateException("why");
        final IllegalArgumentException middle = new IllegalArgumentException("what: why", innermost);
        final MockInvalidInputException exception = new MockInvalidInputException("outer", middle);

        final ChangeExceptionHandler handler = new ChangeExceptionHandler();
        final ProblemDetail problemDetail = handler.handleInvalidInput(exception);

        MatcherAssert.assertThat(problemDetail.getDetail(), equalTo("outer: what: why"));
    }

    /**
     * An invalid input exception with the given message and cause.
     */
    private static final class MockInvalidInputException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param message The message.
         * @param cause The cause.
         */
        MockInvalidInputException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}
