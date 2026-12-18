package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.resources.SpringResourceUtils;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The desktop demo's workflow, run once: finds the input file, from {@code --inputFile} or from a file dialog over
 * copies of the sample files, and hands it to the processor for its kind, which calculates the change and shows the
 * results frame.
 * <p>
 * Why apart from {@code DesktopRunner}, the application's {@link org.springframework.boot.ApplicationRunner}: Spring
 * Boot runs every runner when a context starts, so tests turn that runner off and call this class themselves, with
 * the arguments and dialog answers they choose. Example:
 * {@code desktopWorkflow.run(new DefaultApplicationArguments("--inputFile=sample.json"))}.
 */
@Component(DesktopWorkflow.QUALIFIER)
public final class DesktopWorkflow {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.app.desktop.DesktopWorkflow";
    /**
     * Logs that no input file was chosen; see {@link #run(ApplicationArguments)}.
     */
    private static final Logger LOGGER = LoggerFactory.getLogger(DesktopWorkflow.class);
    /**
     * The name of the command line option that names the input file, e.g. {@code --inputFile=input.txt}; without it,
     * the file dialog asks for one.
     */
    private static final String INPUT_FILE_OPTION_NAME = "inputFile";
    /**
     * The sample Tango input files the file dialog offers, from this module's resources, e.g.
     * {@code samples/tango/sample_input.txt}.
     */
    private static final String SAMPLE_TANGO_INPUT_PATTERN = "/samples/tango/**/*.txt";
    /**
     * The sample JSON input files the file dialog offers, from this module's resources, e.g.
     * {@code samples/json/sample_USD_1.json}.
     */
    private static final String SAMPLE_JSON_INPUT_PATTERN = "/samples/json/**/*.json";
    /**
     * The file name ending that selects {@link JsonInputFileProcessor}, matched in lower case, so {@code SAMPLE.JSON}
     * is JSON too; any other file is a Tango file.
     */
    private static final String JSON_FILE_EXTENSION = ".json";

    /**
     * See {@link TangoInputFileProcessor}.
     */
    private final TangoInputFileProcessor tangoInputFileProcessor;

    /**
     * See {@link JsonInputFileProcessor}.
     */
    private final JsonInputFileProcessor jsonInputFileProcessor;

    /**
     * See {@link FileChooser}.
     */
    private final FileChooser fileChooser;

    /**
     * Copies the sample input files out of the resources, so the file dialog can show them.
     */
    private final SpringResourceUtils springResourceUtils;

    /**
     * See {@link TempDirComponent}; deletes the sample input files at shutdown.
     */
    private final TempDirComponent tempDirComponent;

    /**
     * Autowired constructor.
     *
     * @param tangoInputFileProcessor See {@link TangoInputFileProcessor}.
     * @param jsonInputFileProcessor See {@link JsonInputFileProcessor}.
     * @param fileChooser See {@link FileChooser}.
     * @param springResourceUtils See {@link SpringResourceUtils}.
     * @param tempDirComponent See {@link TempDirComponent}.
     */
    @Autowired
    private DesktopWorkflow(
            final TangoInputFileProcessor tangoInputFileProcessor,
            final JsonInputFileProcessor jsonInputFileProcessor,
            final FileChooser fileChooser,
            final SpringResourceUtils springResourceUtils,
            final TempDirComponent tempDirComponent) {
        this.tangoInputFileProcessor = tangoInputFileProcessor;
        this.jsonInputFileProcessor = jsonInputFileProcessor;
        this.fileChooser = fileChooser;
        this.springResourceUtils = springResourceUtils;
        this.tempDirComponent = tempDirComponent;
    }

    /**
     * Processes an input file and shows the results: the file given with {@code --inputFile}, e.g.
     * {@code --inputFile=/path/to/input.txt}, or else one the user picks with a file chooser, which opens on the sample
     * input files, copied to a temp directory. Files which end with {@code ".json"}, in any case, e.g.
     * {@code SAMPLE.JSON}, are processed via {@link JsonInputFileProcessor}; all other files via
     * {@link TangoInputFileProcessor}.
     * <p>
     * If the user cancels the file chooser, this logs {@code "no input file chosen; exiting"} at INFO and returns
     * normally: cancelling is a choice, not an error, so it should not end the application with a stack trace. (The
     * shipped {@code logback-spring.xml} logs WARN and above, so by default the application just exits.)
     * <p>
     * The copied sample input files are kept until the application shuts down, when {@link TempDirComponent} deletes
     * them, since the output frame shows the chosen one, and the user may open it from there; they are deleted at once
     * only when nothing is shown, i.e. when the user cancels or processing fails.
     *
     * @param args The application arguments passed to this Spring Boot application.
     *
     * @throws MultipleInputFileArgumentsProvidedException When {@code --inputFile} is given more than once.
     * @throws InputFileArgumentValueMissingException When {@code --inputFile} is given without a value, e.g.
     * {@code --inputFile} or {@code --inputFile=}.
     * @throws InputFileInvalidPathException When {@code --inputFile} is not a valid path, e.g. it contains a NUL
     * character.
     * @throws DesktopWorkflowInvalidInputException When processing fails because of the user's input; its cause says
     * why, e.g. an {@link InputFileDoesNotExistException}.
     * @throws DesktopWorkflowException When processing fails for any other reason; its cause says why.
     * @see JsonInputFileProcessor
     * @see TangoInputFileProcessor
     */
    public void run(final ApplicationArguments args) {
        final Optional<Path> inputFileArgument = findInputFileArgument(args);
        try {
            if (inputFileArgument.isPresent()) {
                final Path inputFile = inputFileArgument.get();
                this.runWithArgument(inputFile);
            }
            else {
                this.runWithFileDialog();
            }
        }
        /* split by cause, so the type of the thrown exception alone says whose fault it is; see
            InvalidInputExceptionBase */
        catch (final InvalidInputExceptionBase exception) {
            throw new DesktopWorkflowInvalidInputException(exception);
        }
        catch (final Exception exception) {
            throw new DesktopWorkflowException(exception);
        }
    }

    /**
     * Processes the file given with {@code --inputFile}. The user's own file, so nothing is deleted afterwards.
     *
     * @param inputFile The input file, e.g. {@code input.txt}.
     */
    private void runWithArgument(final Path inputFile) {
        this.processInputFile(inputFile);
    }

    /**
     * Copies the sample input files to a temp directory, lets the user pick one in the file dialog, and processes it.
     * The copies are kept until shutdown once the output frame shows the chosen one, and deleted at once otherwise,
     * i.e. when the user cancels or processing fails; see {@link #run(ApplicationArguments)}.
     */
    private void runWithFileDialog() {
        final Path samplesDirectory = this.springResourceUtils.copyLocationPatternArrayToTempDir(
                SAMPLE_TANGO_INPUT_PATTERN,
                SAMPLE_JSON_INPUT_PATTERN);
        /* set once the output frame shows a file, so the samples are left to TempDirComponent, not the finally below */
        boolean samplesKeptUntilShutdown = false;
        try {
            final Optional<Path> chosenFile = this.fileChooser.chooseFile(samplesDirectory);
            if (chosenFile.isEmpty()) {
                LOGGER.info("no input file chosen; exiting");
                return;
            }
            final Path inputFile = chosenFile.get();
            this.processInputFile(inputFile);
            /* the frame is up and shows the chosen file, so keep the samples until shutdown, not just this method */
            this.tempDirComponent.deleteAtShutdown(samplesDirectory);
            samplesKeptUntilShutdown = true;
        }
        finally {
            if (! samplesKeptUntilShutdown) {
                FileUtils.deleteQuietly(samplesDirectory.toFile());
            }
        }
    }

    /**
     * Reads the input file named with {@code --inputFile}, if the option is given.
     * <p>
     * Why {@link ApplicationArguments#containsOption(String)}, not a check for a non-empty value list:
     * {@code --inputFile} with no {@code =value} gives an empty list, which must be an error, not a silent switch to
     * the file dialog.
     *
     * @param args The application arguments, e.g. {@code --inputFile=input.txt}.
     *
     * @return The input file, e.g. {@code input.txt}; empty when {@code --inputFile} is not given.
     *
     * @throws MultipleInputFileArgumentsProvidedException When {@code --inputFile} is given more than once.
     * @throws InputFileArgumentValueMissingException When {@code --inputFile} is given without a value.
     * @throws InputFileInvalidPathException When the value is not a valid path.
     */
    private static Optional<Path> findInputFileArgument(final ApplicationArguments args) {
        if (! args.containsOption(INPUT_FILE_OPTION_NAME)) {
            return Optional.empty();
        }
        final List<String> inputFileOptionValueList = args.getOptionValues(INPUT_FILE_OPTION_NAME);
        if (inputFileOptionValueList.size() > 1) {
            throw new MultipleInputFileArgumentsProvidedException();
        }
        /* "--inputFile" alone gives no value at all, "--inputFile=" an empty one */
        final String inputFileOptionValue = inputFileOptionValueList.isEmpty()
                ? null
                : inputFileOptionValueList.getFirst();
        if (StringUtils.isBlank(inputFileOptionValue)) {
            throw new InputFileArgumentValueMissingException();
        }
        try {
            final Path inputFile = Paths.get(inputFileOptionValue);
            return Optional.of(inputFile);
        }
        catch (final InvalidPathException exception) {
            throw new InputFileInvalidPathException(exception);
        }
    }

    /**
     * Hands the input file to the processor for its kind: {@link JsonInputFileProcessor} for a name that ends in
     * {@link #JSON_FILE_EXTENSION}, in any case, else {@link TangoInputFileProcessor}.
     *
     * @param inputFile The input file, e.g. {@code good_input.txt}.
     *
     * @throws InputFileDoesNotExistException When the input file does not exist.
     */
    private void processInputFile(final Path inputFile) {
        if (Files.notExists(inputFile)) {
            throw new InputFileDoesNotExistException(inputFile);
        }
        final String fileName = inputFile.getFileName().toString();
        final String lowerCaseFileName = fileName.toLowerCase(Locale.ROOT);
        if (lowerCaseFileName.endsWith(JSON_FILE_EXTENSION)) {
            this.jsonInputFileProcessor.processInputFile(inputFile);
        }
        else {
            this.tangoInputFileProcessor.processInputFile(inputFile);
        }
    }

    /**
     * Thrown by {@link #run(ApplicationArguments)} when {@code --inputFile} is given more than once, e.g.
     * {@code --inputFile=a.txt --inputFile=b.txt}.
     */
    public static final class MultipleInputFileArgumentsProvidedException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        private MultipleInputFileArgumentsProvidedException() {
            super("only one input file argument may be provided");
        }
    }

    /**
     * Thrown by {@link #run(ApplicationArguments)} when {@code --inputFile} is given without a value, e.g.
     * {@code --inputFile} or {@code --inputFile=}; rather than opening the file dialog, as when the option is left out,
     * since the user meant to name a file.
     */
    public static final class InputFileArgumentValueMissingException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        private InputFileArgumentValueMissingException() {
            super("the input file argument needs a value, e.g. --inputFile=input.txt");
        }
    }

    /**
     * Thrown by {@link #run(ApplicationArguments)} when {@code --inputFile} is not a valid path, e.g. it contains a
     * NUL character. Wrapped, so the user gets the project's invalid input exception, with the argument named in its
     * message, instead of the JDK's {@link InvalidPathException} from {@link Paths#get(String, String...)}.
     */
    public static final class InputFileInvalidPathException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        private InputFileInvalidPathException(final InvalidPathException cause) {
            super("the input file argument is not a valid path", cause);
        }
    }

    /**
     * Thrown by {@link #processInputFile(Path)} when the input file does not exist, and wrapped by
     * {@link #run(ApplicationArguments)} in a {@link DesktopWorkflowInvalidInputException}. The message names the
     * file's absolute path, e.g. {@code input file does not exist: /home/user/missing.txt}.
     */
    public static final class InputFileDoesNotExistException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        private InputFileDoesNotExistException(final Path inputFile) {
            super("input file does not exist: " + inputFile.toAbsolutePath());
        }
    }

    /**
     * Thrown by {@link #run(ApplicationArguments)} when processing fails because of the user's input; its cause says
     * why, e.g. an {@link InputFileDoesNotExistException}.
     */
    public static final class DesktopWorkflowInvalidInputException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        private DesktopWorkflowInvalidInputException(final Throwable cause) {
            super("could not process the input file", cause);
        }
    }

    /**
     * Thrown by {@link #run(ApplicationArguments)} when copying the sample input, choosing the input file, or
     * processing it fails for a reason that is not the user's fault; its cause says which.
     */
    public static final class DesktopWorkflowException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private DesktopWorkflowException(final Throwable cause) {
            super("could not run the desktop demo: copying the sample input, choosing a file, or processing it failed;"
                    + " the cause says which", cause);
        }
    }
}
