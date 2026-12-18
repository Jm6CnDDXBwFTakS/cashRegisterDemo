package com.example.cashregister.core.output;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.input.InputStreamTranslatorResourceName;
import com.example.cashregister.core.input.JsonInputParser;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.StringWriter;
import java.io.Writer;
import java.util.Locale;
import java.util.Collections;
import java.util.List;
import java.util.function.Supplier;

import static org.hamcrest.core.IsNull.notNullValue;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;

/**
 * Tests of {@link CalculateChangeResultsWriter} writing results: argument checks, output, and close and write
 * failures.
 * Runs in the Spring context from {@link TestConfig}; failing writers are spies of {@link StringWriter}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeResultsWriterWriteTests {
    /**
     * Creates the results writers; see {@link CalculateChangeResultsWriter.Factory}.
     */
    @Autowired
    private CalculateChangeResultsWriter.Factory resultsWriterFactory;

    @Autowired
    private CalculateChangeWorkflowRunner workflowRunner;

    private final InputStreamTranslatorResourceName inputTranslator = new InputStreamTranslatorResourceName();

    @Autowired
    private JsonInputParser inputParser;

    @Autowired
    private ChangeCalculatorFewest calculatorFewest;

    /**
     * A null result collection is rejected with
     * {@link CalculateChangeResultsWriter.WriteResultCollectionNullException}.
     */
    @Test
    public void write_WriteResultCollectionNullException_test() {
        assertThrows(CalculateChangeResultsWriter.WriteResultCollectionNullException.class, () -> {
            final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(Writer.nullWriter());
            writer.write((List<CalculateChangeResult>) null, Locale.US);
        });
    }

    /**
     * An empty result collection is rejected with
     * {@link CalculateChangeResultsWriter.WriteResultCollectionEmptyException}.
     */
    @Test
    public void write_WriteResultCollectionEmptyException_test() {
        assertThrows(CalculateChangeResultsWriter.WriteResultCollectionEmptyException.class, () -> {
            final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(Writer.nullWriter());
            writer.write(Collections.emptyList(), Locale.US);
        });
    }

    /**
     * A null output locale is rejected with {@link CalculateChangeResultsWriter.WriteOutputLocaleNullException}.
     */
    @Test
    public void write_WriteOutputLocaleNullException_test() {
        final CalculateChangeResult result = this.createSuccessfulResult();
        assertThrows(CalculateChangeResultsWriter.WriteOutputLocaleNullException.class, () -> {
            final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(Writer.nullWriter());
            writer.write(result, null);
        });
    }

    /**
     * A null single result is rejected with {@link CalculateChangeResultsWriter.WriteResultNullException}.
     */
    @Test
    public void write_WriteResultNullException_test() {
        assertThrows(CalculateChangeResultsWriter.WriteResultNullException.class, () -> {
            final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(Writer.nullWriter());
            writer.write((CalculateChangeResult) null, Locale.US);
        });
    }

    /**
     * An unsuccessful result is written, and the output contains the result's UUID.
     */
    @Test
    public void write_withUnsuccessfulResult_test() {
        final CalculateChangeResult result = this.createUnsuccessfulResult();
        final String uuid = result.getUuid().toString();

        final String string = this.writeWrapper(result);
        MatcherAssert.assertThat(string, notNullValue());
        MatcherAssert.assertThat(string, containsString(uuid));
    }

    /**
     * A successful result is written, giving non-null output.
     */
    @Test
    public void write_withSuccessfulResult_test() {
        final CalculateChangeResult result = this.createSuccessfulResult();
        final String string = this.writeWrapper(result);
        MatcherAssert.assertThat(string, notNullValue());
    }

    /**
     * A failure when closing the underlying writer surfaces as {@link CalculateChangeResultsWriter.CloseException},
     * thrown directly: close has only the one thing to do, so there is nothing to collect into a compound exception.
     */
    @Test
    public void close_CloseException_test() {
        assertThrows(CalculateChangeResultsWriter.CloseException.class, () -> {
            final StringWriter exceptionOnClose = this.mockStringWriterCloseException(MockOutputCloseException::new);
            final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(exceptionOnClose);
            writer.close();
        });
    }

    /**
     * A failure when writing the JSON surfaces as
     * {@link CalculateChangeResultsWriter.WriteJsonException}.
     */
    @Test
    public void write_WriteJsonException_test() {
        assertThrows(CalculateChangeResultsWriter.WriteJsonException.class, () -> {
            final StringWriter exceptionOnWrite = this.mockStringWriterWriteException(MockOutputWriteException::new);
            this.writeWrapperValidResults(exceptionOnWrite);
        });
    }

    private CalculateChangeResult createUnsuccessfulResult() {
        final String resourceName = "/com/example/cashregister/core/input/input_sets/unsuccessful_single_input.json";
        final List<CalculateChangeResult> resultList = this.createResultListFromResourceName(resourceName);
        return resultList.get(0);
    }

    private CalculateChangeResult createSuccessfulResult() {
        final String resourceName = "/com/example/cashregister/core/input/input_sets/successful_single_input.json";
        final List<CalculateChangeResult> resultList = this.createResultListFromResourceName(resourceName);
        return resultList.get(0);
    }

    private List<CalculateChangeResult> createResultListFromResourceName(final String resourceName) {
        final List<CalculateChangeResult> resultList = this.workflowRunner.runWorkflow(
                resourceName,
                this.inputTranslator,
                this.inputParser,
                this.calculatorFewest);
        return resultList;
    }

    private String writeWrapper(final CalculateChangeResult result) {
        return this.writeWrapper(result, new StringWriter());
    }

    private String writeWrapper(final CalculateChangeResult result, final StringWriter outputWriter) {
        try (final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter)) {
            writer.write(result, Locale.US);
        }
        return outputWriter.toString();
    }

    private void writeWrapperValidResults(final StringWriter outputWriter) {
        final CalculateChangeResult result = this.createSuccessfulResult();
        this.writeWrapper(result, outputWriter);
    }

    private StringWriter mockStringWriterCloseException(final Supplier<RuntimeException> supplier) {
        final StringWriter mock = spy(StringWriter.class);
        try {
            doThrow(supplier.get())
                    .when(mock)
                    .close()
                    ;
        }
        catch (final Throwable throwable) {
            throw new RuntimeException(throwable);
        }
        return mock;
    }

    private StringWriter mockStringWriterWriteException(final Supplier<RuntimeException> supplier) {
        final StringWriter mock = spy(StringWriter.class);
        doThrow(supplier.get())
                .when(mock)
                .write(any(char[].class), anyInt(), anyInt())
                ;
        return mock;
    }

    private static final class MockOutputWriteException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static final class MockOutputCloseException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
