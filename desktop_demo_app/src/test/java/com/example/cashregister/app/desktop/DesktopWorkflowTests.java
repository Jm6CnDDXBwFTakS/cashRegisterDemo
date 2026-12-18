package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.resources.SpringResourceUtils;
import org.apache.commons.io.FileUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.awt.FileDialog;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Tests {@code DesktopWorkflow.run}. Runs in a Spring context from {@link MockTestConfig}, where the file dialog is a
 * mock; each test copies the test input files to a temp directory. Some have the dialog return one of them; the rest
 * pass {@code --inputFile} arguments or have the dialog return no file, as when the user cancels.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class DesktopWorkflowTests {
    /**
     * A valid JSON input file, {@code valid_single_input.json}, in {@link #inputFilesDir}.
     */
    private Path inputJsonFile;
    /**
     * A valid Tango input file, {@code good_input.txt}, in {@link #inputFilesDir}.
     */
    private Path inputTangoFile;
    /**
     * A directory with copies of the test input files ({@code good_input.txt}, {@code valid_single_input.json}), made
     * for each test and deleted after it.
     */
    private Path inputFilesDir;
    /**
     * The frames open before each test; the tests that process a file open a real output frame, which
     * {@link #tearDown()} disposes of.
     */
    private OpenedFrames openedFrames;
    /**
     * The workflow under test.
     */
    @Autowired
    private DesktopWorkflow desktopWorkflow;
    /**
     * The file dialog mock; the tests set which files it returns.
     */
    @Autowired
    private FileDialog fileDialog;
    /**
     * Resets the file dialog mock after each test.
     */
    @Autowired
    private MockTestConfig mockTestConfig;
    /**
     * Copies the test input files into {@link #inputFilesDir}.
     */
    @Autowired
    private SpringResourceUtils springResourceUtils;
    /**
     * Spied on, so a test can check which processor {@code run} handed the chosen file to; Spring resets the spies
     * after each test.
     */
    @MockitoSpyBean
    private TangoInputFileProcessor tangoInputFileProcessor;
    /**
     * See {@link #tangoInputFileProcessor}.
     */
    @MockitoSpyBean
    private JsonInputFileProcessor jsonInputFileProcessor;
    /**
     * Spied on, so a test can check which directory {@code run} hands on to be deleted at shutdown; its real method
     * still runs.
     */
    @MockitoSpyBean
    private TempDirComponent tempDirComponent;

    /**
     * Records the frames open before the test, so only the ones it opens are disposed of, then copies the Tango and
     * JSON input files to a new temp directory and keeps the paths of the copies, so the tests can pick one for the
     * mocked file dialog.
     */
    @BeforeEach
    public void setUp() {
        this.openedFrames = OpenedFrames.recordExisting();
        this.inputFilesDir = this.springResourceUtils.copyLocationPatternArrayToTempDir(
                "/com/example/cashregister/app/desktop/input/good_input.txt",
                "/com/example/cashregister/app/desktop/input/valid_single_input.json");
        this.inputTangoFile = this.inputFilesDir.resolve("good_input.txt");
        this.inputJsonFile = this.inputFilesDir.resolve("valid_single_input.json");
    }

    /**
     * Disposes of the output frames the test opened, so they neither stay on the screen nor, when closed by hand, end
     * the test JVM through their {@code EXIT_ON_CLOSE}; deletes the copied input files; and resets the file dialog
     * mock, which lives in the shared Spring context, so the next test starts clean (Spring resets the spies itself).
     *
     * @throws InterruptedException When interrupted while waiting for the event dispatch thread.
     * @throws InvocationTargetException When disposing of a frame fails.
     */
    @AfterEach
    public void tearDown() throws InterruptedException, InvocationTargetException {
        try {
            this.openedFrames.disposeNewFrames();
        }
        finally {
            FileUtils.deleteQuietly(this.inputFilesDir.toFile());
            this.mockTestConfig.resetMocks();
        }
    }

    /**
     * A chosen file that does not end in {@code .json} is processed, once, as a Tango file, and not as JSON. See
     * resource file {@code /com/example/cashregister/app/desktop/input/good_input.txt} in this module.
     */
    @Test
    public void run_withTangoFile_test() {
        this.dialogReturns(this.inputTangoFile);
        this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
        verify(this.tangoInputFileProcessor).processInputFile(this.inputTangoFile);
        verify(this.jsonInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * A chosen file that ends in {@code .json} is processed, once, as JSON, and not as a Tango file. See resource file
     * {@code /com/example/cashregister/app/desktop/input/valid_single_input.json} in this module.
     */
    @Test
    public void run_withJsonFile_test() {
        this.dialogReturns(this.inputJsonFile);
        this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
        verify(this.jsonInputFileProcessor).processInputFile(this.inputJsonFile);
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * The {@code .json} extension is matched in any case: a file named {@code VALID.JSON}, as some systems write
     * names, is processed as JSON, not as a Tango file, which would fail on every line.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void run_withUpperCaseJsonExtension_test() throws IOException {
        final Path upperCaseJsonFile = this.inputFilesDir.resolve("VALID.JSON");
        Files.copy(this.inputJsonFile, upperCaseJsonFile);
        final DefaultApplicationArguments applicationArguments =
                new DefaultApplicationArguments("--inputFile=" + upperCaseJsonFile);
        this.desktopWorkflow.run(applicationArguments);
        verify(this.jsonInputFileProcessor).processInputFile(upperCaseJsonFile);
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * An {@code --inputFile} without a value, e.g. {@code --inputFile} or {@code --inputFile=}, is invalid input,
     * reported before anything is processed, rather than treated as no option, which would open the file dialog.
     *
     * @param argument The command line argument.
     */
    @ParameterizedTest
    @ValueSource(strings = {"--inputFile", "--inputFile=", "--inputFile= "})
    public void run_InputFileArgumentValueMissingException_test(final String argument) {
        final DefaultApplicationArguments applicationArguments = new DefaultApplicationArguments(argument);
        final DesktopWorkflow.InputFileArgumentValueMissingException exception = assertThrows(
                DesktopWorkflow.InputFileArgumentValueMissingException.class, () -> {
                    this.desktopWorkflow.run(applicationArguments);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
        verify(this.jsonInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * With no {@code --inputFile}, the sample input files are copied to a new directory, and that directory is kept
     * after {@code run} returns, since the output frame shows the chosen file; it is handed to
     * {@link TempDirComponent#deleteAtShutdown(Path)} instead, to be deleted when the application closes, rather than
     * deleted as soon as the frame opens.
     */
    @Test
    public void run_samplesKeptUntilShutdown_test() {
        this.dialogReturns(this.inputTangoFile);
        this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
        final ArgumentCaptor<Path> directoryCaptor = ArgumentCaptor.forClass(Path.class);
        verify(this.tempDirComponent).deleteAtShutdown(directoryCaptor.capture());
        final Path samplesDirectory = directoryCaptor.getValue();
        try {
            MatcherAssert.assertThat(Files.isDirectory(samplesDirectory), is(true));
        }
        finally {
            FileUtils.deleteQuietly(samplesDirectory.toFile());
        }
    }

    /**
     * When the user cancels the file chooser, nothing is shown, so the copied sample input files are deleted at once
     * rather than kept until shutdown.
     * <p>
     * Which directory the samples were copied to: the one the file dialog was opened in. {@link #tearDown()} resets
     * the dialog mock after each test, so the {@code setDirectory} call captured is this test's own.
     */
    @Test
    public void run_cancelled_samplesNotKept_test() {
        Mockito.doReturn(new File[0])
                .when(this.fileDialog)
                .getFiles()
                ;
        this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
        verify(this.tempDirComponent, never()).deleteAtShutdown(any());
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
        final ArgumentCaptor<String> directoryCaptor = ArgumentCaptor.forClass(String.class);
        verify(this.fileDialog, atLeastOnce()).setDirectory(directoryCaptor.capture());
        final Path samplesDirectory = Path.of(directoryCaptor.getValue());
        MatcherAssert.assertThat(Files.exists(samplesDirectory), is(false));
    }

    /**
     * Two {@code --inputFile} arguments fail with
     * {@link DesktopWorkflow.MultipleInputFileArgumentsProvidedException}.
     */
    @Test
    public void run_MultipleInputFileArgumentsProvidedException_test() {
        final DefaultApplicationArguments applicationArguments =
                new DefaultApplicationArguments("--inputFile=anything1", "--inputFile=anything2");
        assertThrows(DesktopWorkflow.MultipleInputFileArgumentsProvidedException.class, () -> {
            this.desktopWorkflow.run(applicationArguments);
        });
    }

    /**
     * An {@code --inputFile} that is not a valid path (here with a NUL character) is invalid input, reported before
     * anything is processed.
     */
    @Test
    public void run_InputFileInvalidPathException_test() {
        final DefaultApplicationArguments applicationArguments =
                new DefaultApplicationArguments("--inputFile=a\u0000b");
        final DesktopWorkflow.InputFileInvalidPathException exception = assertThrows(
                DesktopWorkflow.InputFileInvalidPathException.class, () -> {
                    this.desktopWorkflow.run(applicationArguments);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * A processor that fails for a reason that is not the user's fault gives a {@code DesktopWorkflowException}, not
     * its invalid input counterpart, with the failure as its cause.
     */
    @Test
    public void run_processorFails_DesktopWorkflowException_test() {
        this.dialogReturns(this.inputTangoFile);
        final IllegalStateException failure = new IllegalStateException("test failure");
        Mockito.doThrow(failure)
                .when(this.tangoInputFileProcessor)
                .processInputFile(any())
                ;
        final DesktopWorkflow.DesktopWorkflowException exception = assertThrows(
                DesktopWorkflow.DesktopWorkflowException.class,
                () -> {
                    this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
                });
        MatcherAssert.assertThat(exception.getCause(), sameInstance(failure));
        MatcherAssert.assertThat(exception, not(instanceOf(InvalidInputExceptionBase.class)));
    }

    /**
     * Makes the file dialog return the given file, as if the user had chosen it.
     *
     * @param file The file, e.g. {@link #inputTangoFile}.
     */
    private void dialogReturns(final Path file) {
        final File[] chosenFiles = {file.toFile()};
        Mockito.doReturn(chosenFiles)
                .when(this.fileDialog)
                .getFiles()
                ;
    }
}
