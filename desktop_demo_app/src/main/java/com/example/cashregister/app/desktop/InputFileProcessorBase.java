package com.example.cashregister.app.desktop;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.calc.CalculateChangeWorkflowRunner;
import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.input.InputStreamParserBase;
import com.example.cashregister.core.input.InputStreamTranslatorPath;

import javax.swing.JFrame;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/**
 * The base of the input file processors, one per input format: {@link TangoInputFileProcessor} for Tango text and
 * {@link JsonInputFileProcessor} for JSON. Each calculates the change for a file, writes the results to files in the
 * temp directory, and shows them in a window.
 * <p>
 * Why a template method: the steps and their order are the same for every format, and the order matters (the output
 * locale is read before any output file is opened, see {@link #processInputFile(Path)}), so they live here once. A
 * subclass passes its format's parser, calculator and frame creator to the constructor, and implements only
 * {@link #writeResults(Path, List, Path, Locale)}, the one step that differs: e.g. Tango writes two files, JSON one.
 */
abstract class InputFileProcessorBase {
    /**
     * Parses the input file's format, e.g. {@link com.example.cashregister.tango.TangoInputParser}.
     */
    private final InputStreamParserBase inputParser;

    /**
     * Calculates each row, e.g. {@link com.example.cashregister.tango.TangoChangeCalculator}.
     */
    private final ChangeCalculatorBase changeCalculator;

    /**
     * Creates the window that shows the files, e.g. {@link TangoOutputFrameCreator}.
     */
    private final OutputFrameCreatorBase outputFrameCreator;

    /**
     * Runs the parser and the calculator over the input file.
     */
    private final CalculateChangeWorkflowRunner workflowRunner;

    /**
     * Opens the input file as a stream for the parser.
     */
    private final InputStreamTranslatorPath inputTranslator;

    /**
     * The application's temp directory, where the results files are written.
     */
    private final TempDirComponent tempDirComponent;

    /**
     * The settings of this Spring context; the output locale the results are written in comes from here.
     */
    private final CashRegisterProperties cashRegisterProperties;

    /**
     * Creates the base part of a subclass; only subclasses call it. The first three arguments are the subclass's
     * format, the others are the same for every format.
     *
     * @param inputParser See {@link #inputParser}.
     * @param changeCalculator See {@link #changeCalculator}.
     * @param outputFrameCreator See {@link #outputFrameCreator}.
     * @param workflowRunner See {@link CalculateChangeWorkflowRunner}.
     * @param inputTranslator See {@link InputStreamTranslatorPath}.
     * @param tempDirComponent See {@link TempDirComponent}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    protected InputFileProcessorBase(
            final InputStreamParserBase inputParser,
            final ChangeCalculatorBase changeCalculator,
            final OutputFrameCreatorBase outputFrameCreator,
            final CalculateChangeWorkflowRunner workflowRunner,
            final InputStreamTranslatorPath inputTranslator,
            final TempDirComponent tempDirComponent,
            final CashRegisterProperties cashRegisterProperties) {
        this.inputParser = inputParser;
        this.changeCalculator = changeCalculator;
        this.outputFrameCreator = outputFrameCreator;
        this.workflowRunner = workflowRunner;
        this.inputTranslator = inputTranslator;
        this.tempDirComponent = tempDirComponent;
        this.cashRegisterProperties = cashRegisterProperties;
    }

    /**
     * Calculates the change for the file, writes the results with {@link #writeResults(Path, List, Path, Locale)},
     * and shows them in a window.
     *
     * @param inputFile The file to process, e.g. {@code good_input.txt}.
     */
    final void processInputFile(final Path inputFile) {
        final List<CalculateChangeResult> resultList = this.workflowRunner.runWorkflow(
                inputFile,
                this.inputTranslator,
                this.inputParser,
                this.changeCalculator);

        final Path tempDir = this.tempDirComponent.getTempDir();
        /* read before the writer opens its files: getOutputLocale() throws for a missing, blank or ill-formed
            configured tag, and the writer would then be left open, as its close is set up only in writeResults */
        final Locale outputLocale = this.cashRegisterProperties.getOutputLocale();
        final CreateOutputFrameArgs args = this.writeResults(inputFile, resultList, tempDir, outputLocale);

        showOutputFrame(this.outputFrameCreator, args);
    }

    /**
     * Writes the results to files in {@code tempDir}, and closes them, whether the write succeeds or fails.
     *
     * @param inputFile The input file, for the frame's input pane.
     * @param resultList The results to write.
     * @param tempDir The directory to write the files to.
     * @param outputLocale The locale to write the values in, already read, so a bad configured tag fails before any
     * file is opened.
     *
     * @return The frame's arguments: the input file and the files written.
     */
    abstract CreateOutputFrameArgs writeResults(
            final Path inputFile,
            final List<CalculateChangeResult> resultList,
            final Path tempDir,
            final Locale outputLocale);

    /**
     * Creates the output frame and shows it, both on the Swing event dispatch thread.
     * <p>
     * Why: the processors run on Spring Boot's main thread, and Swing components must be created and shown on the
     * event dispatch thread, which also paints them; see {@link SwingThread}. This waits until the frame is shown.
     * Static, since it uses nothing of a processor.
     *
     * @param outputFrameCreator The creator of the frame, e.g. {@link TangoOutputFrameCreator}.
     * @param args The frame's arguments.
     *
     * @return The frame, now visible.
     */
    static JFrame showOutputFrame(final OutputFrameCreatorBase outputFrameCreator, final CreateOutputFrameArgs args) {
        return SwingThread.callAndWait(() -> {
            final JFrame frame = outputFrameCreator.createFrame(args);
            frame.setVisible(true);
            return frame;
        });
    }
}
