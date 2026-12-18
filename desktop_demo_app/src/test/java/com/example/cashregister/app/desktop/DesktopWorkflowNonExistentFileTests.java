package com.example.cashregister.app.desktop;

import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.example.cashregister.core.shared.io.FilesWrapper;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.awt.FileDialog;
import java.io.File;
import java.nio.file.Path;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link DesktopWorkflow#run} when the input file does not exist, whether chosen in the file chooser
 * or given with {@code --inputFile}, or when the file chooser returns no file.
 * <p>
 * Uses {@link com.example.cashregister.app.desktop.MockTestConfig}, in which the {@link FileDialog} is a Mockito mock,
 * so no window opens and each test chooses what the dialog returns.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class DesktopWorkflowNonExistentFileTests {
    /**
     * An empty directory, made for each test, in which the tests name files that do not exist.
     */
    private Path emptyTempDir;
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
     * Creates {@link #emptyTempDir}.
     */
    @Autowired
    private FilesWrapper filesWrapper;
    /**
     * Spied on, so a test can check that {@code run} handed no file to either processor; Spring resets the spies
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
     * Creates an empty temp directory, in which the tests name files that do not exist.
     */
    @BeforeEach
    public void setUp() {
        this.emptyTempDir = this.filesWrapper.createTempDir();
    }

    /**
     * Deletes the temp directory, and resets the file dialog mock, which lives in the shared Spring context, so the
     * next test starts clean.
     */
    @AfterEach
    public void tearDown() {
        FileUtils.deleteQuietly(this.emptyTempDir.toFile());
        this.mockTestConfig.resetMocks();
    }

    /**
     * A chosen file that does not exist gives a {@code DesktopWorkflowInvalidInputException}, whose root cause is
     * an {@code InputFileDoesNotExistException}, and is handed to neither processor.
     */
    @Test
    public void run_nonExistentFile_DesktopWorkflowInvalidInputException_test() {
        this.doMockNonExistentFile();
        final DesktopWorkflow.DesktopWorkflowInvalidInputException exception = assertThrows(
                DesktopWorkflow.DesktopWorkflowInvalidInputException.class,
                () -> {
                    this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
                });
        MatcherAssert.assertThat(exception, instanceOf(InvalidInputExceptionBase.class));
        final Throwable rootCause = ExceptionUtils.getRootCause(exception);
        MatcherAssert.assertThat(rootCause, instanceOf(DesktopWorkflow.InputFileDoesNotExistException.class));
        this.verifyNoFileProcessed();
    }

    /**
     * An {@code --inputFile} that names a file that does not exist gives the same exception as a chosen one, whose root
     * cause names the file, and is handed to neither processor; the file dialog is not opened.
     */
    @Test
    public void run_nonExistentInputFileArgument_DesktopWorkflowInvalidInputException_test() {
        final Path nonExistentFile = this.emptyTempDir.resolve("missing.txt");
        final DefaultApplicationArguments applicationArguments =
                new DefaultApplicationArguments("--inputFile=" + nonExistentFile);
        final DesktopWorkflow.DesktopWorkflowInvalidInputException exception = assertThrows(
                DesktopWorkflow.DesktopWorkflowInvalidInputException.class,
                () -> {
                    this.desktopWorkflow.run(applicationArguments);
                });
        final Throwable rootCause = ExceptionUtils.getRootCause(exception);
        MatcherAssert.assertThat(rootCause, instanceOf(DesktopWorkflow.InputFileDoesNotExistException.class));
        final String expectedMessage = "input file does not exist: " + nonExistentFile.toAbsolutePath();
        MatcherAssert.assertThat(rootCause.getMessage(), equalTo(expectedMessage));
        verify(this.fileDialog, never()).setVisible(true);
        this.verifyNoFileProcessed();
    }

    /**
     * Cancelling the file chooser (no files) is not an error: {@code run} returns normally, without processing a
     * file.
     */
    @Test
    public void run_noFileChosen_test() {
        this.doMockEmptyGetFiles();
        assertDoesNotThrow(() -> {
            this.desktopWorkflow.run(MockTestConfig.EMPTY_APPLICATION_ARGUMENTS);
        });
        this.verifyNoFileProcessed();
    }

    /**
     * Checks that neither processor was handed a file.
     */
    private void verifyNoFileProcessed() {
        verify(this.tangoInputFileProcessor, never()).processInputFile(any());
        verify(this.jsonInputFileProcessor, never()).processInputFile(any());
    }

    /**
     * Makes the file dialog return a file, in {@link #emptyTempDir}, that does not exist.
     */
    private void doMockNonExistentFile() {
        final File nonExistentFile = this.emptyTempDir.resolve("anything").toFile();
        Mockito.doReturn(new File[]{nonExistentFile})
                .when(this.fileDialog)
                .getFiles()
                ;
    }

    /**
     * Makes the file dialog return no files, as when the user cancels it.
     */
    private void doMockEmptyGetFiles() {
        Mockito.doReturn(new File[0])
                .when(this.fileDialog)
                .getFiles()
                ;
    }
}
