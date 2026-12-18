package com.example.cashregister.app.rest;

import com.example.cashregister.core.output.CalculateChangeResultsWriter;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.io.Writer;

import static org.hamcrest.core.StringContains.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests that a failure of the application, as opposed to invalid input, is answered with 500 and a fixed detail. A real
 * failure is hard to cause on purpose, so the results writer factory is a Mockito mock ({@link MockitoBean} replaces
 * the bean in this test's Spring context) whose {@code create} throws.
 */
@SpringBootTest(classes = RestApplication.class)
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
public class ChangeControllerFailureTests {
    /**
     * Runs requests through the application's filters and controllers, without a server.
     */
    @Autowired
    private MockMvc mockMvc;

    /**
     * A mock in place of the real factory, so a test can make writing the answer fail as a server-side failure would.
     */
    @MockitoBean
    private CalculateChangeResultsWriter.Factory resultsWriterFactory;

    /**
     * The writer factory fails with a project exception that is not invalid input: 500, with
     * {@link ChangeExceptionHandler#FAILURE_DETAIL}, and not the exception's own message, which goes to the server
     * log instead. The answer matches the example in the OpenAPI description,
     * {@link ChangeApiExamples#INTERNAL_SERVER_ERROR_BODY}, field for field ({@link JsonCompareMode#STRICT}: no
     * missing and no extra fields), so the example cannot drift from the real answer. {@link OutputCaptureExtension}
     * captures the console, where the log is written.
     *
     * @param capturedOutput The console output captured during the test.
     *
     * @throws Exception Not expected; the test fails if it is thrown.
     */
    @Test
    public void calculateChange_writerFails_internalServerError_test(final CapturedOutput capturedOutput)
            throws Exception {
        doThrow(new MockFailureException())
                .when(this.resultsWriterFactory)
                .create(any(Writer.class))
                ;
        final String requestBody =
                "{\"currency\":\"USD\",\"inputLocale\":\"en-US\",\"owedAndTenderedList\":[{\"owed\":\"1.00\","
                        + "\"tendered\":\"2.00\"}]}";

        this.mockMvc
                .perform(post(ChangeController.BASE_PATH + ChangeController.CHANGE_PATH)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(content().json(ChangeApiExamples.INTERNAL_SERVER_ERROR_BODY, JsonCompareMode.STRICT))
                ;

        final String loggedOutput = capturedOutput.getAll();
        MatcherAssert.assertThat(loggedOutput, containsString("change calculation failed"));
        MatcherAssert.assertThat(loggedOutput, containsString(MockFailureException.MESSAGE));
    }

    /**
     * A project exception that is not invalid input, standing in for a real failure, e.g. a writer that cannot write.
     */
    private static final class MockFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * The message: a server-side detail that goes to the log, not to the client.
         */
        private static final String MESSAGE = "a server-side detail the client must not see";

        /**
         * Creates the exception, with {@link #MESSAGE}.
         */
        MockFailureException() {
            super(MESSAGE);
        }
    }
}
