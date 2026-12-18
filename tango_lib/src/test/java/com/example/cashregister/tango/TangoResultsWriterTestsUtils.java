package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.input.InputStreamTranslatorResourceName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.StringWriter;
import java.util.Locale;
import java.util.List;

/**
 * Test helpers for the Tango results writer tests: results made by running the test input files through the
 * workflow, and a helper that writes a result to strings. A Spring component, so tests can autowire it.
 */
@Component
class TangoResultsWriterTestsUtils {
    /**
     * Creates the results writers; see {@link TangoResultsWriter.Factory}.
     */
    @Autowired
    private TangoResultsWriter.Factory resultsWriterFactory;

    @Autowired
    private CalculateChangeWorkflowRunner workflowRunner;

    private final InputStreamTranslatorResourceName inputTranslator = new InputStreamTranslatorResourceName();

    @Autowired
    private TangoInputParser inputParser;

    @Autowired
    private TangoChangeCalculator tangoChangeCalculator;

    /**
     * Creates an unsuccessful {@link CalculateChangeResult}, from input where the tendered value is less than the owed
     * value: the first row of {@code unsuccessful_input.txt}.
     *
     * @return The unsuccessful result.
     */
    CalculateChangeResult createUnsuccessfulResult() {
        final String resourceName = "/com/example/cashregister/tango/input/unsuccessful_input.txt";
        final List<CalculateChangeResult> resultList = this.createResultListFromResourceName(resourceName);
        return resultList.get(0);
    }

    /**
     * Creates a successful {@link CalculateChangeResult}: the first row of {@code successful_input.txt}.
     *
     * @return The successful result.
     */
    CalculateChangeResult createSuccessfulResult() {
        final String resourceName = "/com/example/cashregister/tango/input/successful_input.txt";
        final List<CalculateChangeResult> resultList = this.createResultListFromResourceName(resourceName);
        return resultList.get(0);
    }

    /**
     * Runs the resource specified by {@code resourceName} through the calculate change workflow.
     *
     * @param resourceName The resource name for input.
     *
     * @return The list of results.
     *
     * @see #createUnsuccessfulResult()
     * @see #createSuccessfulResult()
     */
    private List<CalculateChangeResult> createResultListFromResourceName(final String resourceName) {
        final List<CalculateChangeResult> resultList = this.workflowRunner.runWorkflow(
                resourceName,
                this.inputTranslator,
                this.inputParser,
                this.tangoChangeCalculator);
        return resultList;
    }

    /**
     * Writes one result in en-US and returns what each output received.
     *
     * @param result The result to write.
     *
     * @return See {@link #writeAndCapture(CalculateChangeResult, Locale)}.
     */
    WrittenOutputs writeAndCapture(final CalculateChangeResult result) {
        return this.writeAndCapture(result, Locale.US);
    }

    /**
     * Writes one result to two {@link StringWriter}s, closes the writer, and returns what each output received.
     *
     * @param result The result to write.
     * @param outputLocale The locale to write in.
     *
     * @return The change output and error summary text and the error details text.
     */
    WrittenOutputs writeAndCapture(final CalculateChangeResult result, final Locale outputLocale) {
        final StringWriter changeOutputAndErrorSummaryWriter = new StringWriter();
        final StringWriter errorDetailsWriter = new StringWriter();
        try (final TangoResultsWriter writer =
                     this.resultsWriterFactory.create(changeOutputAndErrorSummaryWriter, errorDetailsWriter)) {
            writer.write(result, outputLocale);
        }
        final String changeOutputAndErrorSummary = changeOutputAndErrorSummaryWriter.toString();
        final String errorDetails = errorDetailsWriter.toString();
        return new WrittenOutputs(changeOutputAndErrorSummary, errorDetails);
    }

    /**
     * What {@link #writeAndCapture(CalculateChangeResult, Locale)} wrote to each output.
     *
     * @param changeOutputAndErrorSummary The change output and error summary text.
     * @param errorDetails The error details JSON.
     */
    record WrittenOutputs(String changeOutputAndErrorSummary, String errorDetails) {
    }
}
