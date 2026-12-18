package com.example.cashregister.app.desktop;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.InputStreamTranslatorPath;
import com.example.cashregister.core.input.JsonInputParser;
import com.example.cashregister.core.output.CalculateChangeResultsWriter;
import com.example.cashregister.core.shared.io.Closing;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * Processes a file in the JSON input format: calculates each row with {@link ChangeCalculatorFewest}, writes the
 * results to one file in the JSON output format, and shows the input and that file in a window. One output file, not
 * two as for Tango, since each JSON result holds its own errors. The steps are in
 * {@link InputFileProcessorBase#processInputFile(Path)}.
 */
@Component(JsonInputFileProcessor.QUALIFIER)
final class JsonInputFileProcessor extends InputFileProcessorBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.desktop.JsonInputFileProcessor";

    /**
     * Creates the results writer; see {@link CalculateChangeResultsWriter.Factory}.
     */
    private final CalculateChangeResultsWriter.Factory resultsWriterFactory;

    /**
     * Autowired constructor.
     *
     * @param inputParser See {@link JsonInputParser}.
     * @param changeCalculator See {@link ChangeCalculatorFewest}.
     * @param outputFrameCreator See {@link JsonOutputFrameCreator}.
     * @param resultsWriterFactory See {@link CalculateChangeResultsWriter.Factory}.
     * @param workflowRunner See {@link CalculateChangeWorkflowRunner}.
     * @param inputTranslator See {@link InputStreamTranslatorPath}.
     * @param tempDirComponent See {@link TempDirComponent}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    @Autowired
    private JsonInputFileProcessor(
            final JsonInputParser inputParser,
            final ChangeCalculatorFewest changeCalculator,
            final JsonOutputFrameCreator outputFrameCreator,
            final CalculateChangeResultsWriter.Factory resultsWriterFactory,
            final CalculateChangeWorkflowRunner workflowRunner,
            final InputStreamTranslatorPath inputTranslator,
            final TempDirComponent tempDirComponent,
            final CashRegisterProperties cashRegisterProperties) {
        super(inputParser, changeCalculator, outputFrameCreator, workflowRunner, inputTranslator, tempDirComponent,
                cashRegisterProperties);
        this.resultsWriterFactory = resultsWriterFactory;
    }

    /**
     * Writes the results to one file, {@link CalculateChangeResultsWriter#DEFAULT_OUTPUT_FILENAME}.
     *
     * @param inputFile The JSON input file.
     * @param resultList The results to write.
     * @param tempDir The directory to write the file to.
     * @param outputLocale The locale to write the values in.
     *
     * @return The frame's arguments: the input file and the output file; no error file.
     */
    @Override
    CreateOutputFrameArgs writeResults(
            final Path inputFile,
            final List<CalculateChangeResult> resultList,
            final Path tempDir,
            final Locale outputLocale) {
        final Path outputFile = tempDir.resolve(CalculateChangeResultsWriter.DEFAULT_OUTPUT_FILENAME);
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputFile);
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        Closing.runThenClose(
                () -> {
                    writer.write(resultList, outputLocale);
                },
                writer::close);

        final CreateOutputFrameArgs args = CreateOutputFrameArgs.builder()
                .inputFile(inputFile)
                .outputFile(outputFile)
                .build()
                ;
        return args;
    }
}
