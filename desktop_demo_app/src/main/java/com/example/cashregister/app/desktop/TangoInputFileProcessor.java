package com.example.cashregister.app.desktop;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.InputStreamTranslatorPath;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.tango.TangoChangeCalculator;
import com.example.cashregister.tango.TangoInputParser;
import com.example.cashregister.tango.TangoResultsWriter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Processes a Tango text file, e.g. one with the line {@code 2.12,3.00}: calculates each line with
 * {@link TangoChangeCalculator}, writes the change output and error summary and the error details to two files, and
 * shows the input and both files in a window. The steps are in {@link InputFileProcessorBase#processInputFile(Path)}.
 */
@Component(TangoInputFileProcessor.QUALIFIER)
final class TangoInputFileProcessor extends InputFileProcessorBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.TangoInputFileProcessor";

    /**
     * Creates the results writer; see {@link TangoResultsWriter.Factory}.
     */
    private final TangoResultsWriter.Factory resultsWriterFactory;

    /**
     * Autowired constructor.
     *
     * @param inputParser See {@link TangoInputParser}.
     * @param changeCalculator See {@link TangoChangeCalculator}.
     * @param outputFrameCreator See {@link TangoOutputFrameCreator}.
     * @param resultsWriterFactory See {@link TangoResultsWriter.Factory}.
     * @param workflowRunner See {@link CalculateChangeWorkflowRunner}.
     * @param inputTranslator See {@link InputStreamTranslatorPath}.
     * @param tempDirComponent See {@link TempDirComponent}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    @Autowired
    private TangoInputFileProcessor(
            final TangoInputParser inputParser,
            final TangoChangeCalculator changeCalculator,
            final TangoOutputFrameCreator outputFrameCreator,
            final TangoResultsWriter.Factory resultsWriterFactory,
            final CalculateChangeWorkflowRunner workflowRunner,
            final InputStreamTranslatorPath inputTranslator,
            final TempDirComponent tempDirComponent,
            final CashRegisterProperties cashRegisterProperties) {
        super(inputParser, changeCalculator, outputFrameCreator, workflowRunner, inputTranslator, tempDirComponent,
                cashRegisterProperties);
        this.resultsWriterFactory = resultsWriterFactory;
    }

    /**
     * Writes the results to two files: the change output and error summary,
     * {@link TangoResultsWriter#DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME}, and the error details,
     * {@link TangoResultsWriter#DEFAULT_ERROR_DETAILS_FILENAME}.
     *
     * @param inputFile The Tango input file.
     * @param resultList The results to write.
     * @param tempDir The directory to write the files to.
     * @param outputLocale The locale to write the values in.
     *
     * @return The frame's arguments: the input file, the change output and error summary file as the output file,
     * and the error details file as the error file.
     */
    @Override
    CreateOutputFrameArgs writeResults(
            final Path inputFile,
            final List<CalculateChangeResult> resultList,
            final Path tempDir,
            final Locale outputLocale) {
        final Path changeOutputAndErrorSummaryFile =
                tempDir.resolve(TangoResultsWriter.DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME);
        final Path errorDetailsFile = tempDir.resolve(TangoResultsWriter.DEFAULT_ERROR_DETAILS_FILENAME);
        final TangoResultsWriter writer =
                this.resultsWriterFactory.create(changeOutputAndErrorSummaryFile, errorDetailsFile);
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        Closing.runThenClose(
                () -> {
                    writer.write(resultList, outputLocale);
                },
                writer::close);

        final CreateOutputFrameArgs args = CreateOutputFrameArgs.builder()
                .inputFile(inputFile)
                .outputFile(changeOutputAndErrorSummaryFile)
                .errorFile(errorDetailsFile)
                .build()
                ;
        return args;
    }
}
