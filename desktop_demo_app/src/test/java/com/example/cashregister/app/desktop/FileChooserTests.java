package com.example.cashregister.app.desktop;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import javax.swing.SwingUtilities;
import java.awt.FileDialog;
import java.io.File;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.hamcrest.core.Is.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link FileChooser}, with the mock {@link FileDialog} from {@link MockTestConfig}.
 */
@SpringBootTest(classes = MockTestConfig.class)
public class FileChooserTests {
    /**
     * The directory the chooser is asked to start in; any directory will do, as the dialog is a mock.
     */
    private static final Path STARTING_PATH = Path.of(".");

    /**
     * The chooser under test.
     */
    @Autowired
    private FileChooser fileChooser;

    /**
     * The file dialog mock the chooser shows.
     */
    @Autowired
    private FileDialog fileDialog;

    /**
     * Resets the file dialog mock after each test.
     */
    @Autowired
    private MockTestConfig mockTestConfig;

    /**
     * Resets the mock before each test too: the mock is shared by the other test classes that use
     * {@link MockTestConfig} without bean overrides (a class that adds {@code @MockitoSpyBean} fields gets a Spring
     * context, and so a mock, of its own), so one that changed its stubs and did not reset them would otherwise change
     * what this test sees.
     */
    @BeforeEach
    public void before() {
        this.mockTestConfig.resetMocks();
    }

    /**
     * Resets the mock after each test, so recorded calls and stubs do not carry over.
     */
    @AfterEach
    public void after() {
        this.mockTestConfig.resetMocks();
    }

    /**
     * The dialog is shown on the Swing event dispatch thread, and disposed after the file is read.
     */
    @Test
    public void chooseFile_showsOnSwingThreadAndDisposes_test() {
        final AtomicBoolean shownOnSwingThread = new AtomicBoolean(false);
        final Answer<Void> recordThread = (final InvocationOnMock _) -> {
            shownOnSwingThread.set(SwingUtilities.isEventDispatchThread());
            return null;
        };
        doAnswer(recordThread)
                .when(this.fileDialog)
                .setVisible(true)
                ;

        final Optional<Path> chosenFile = this.fileChooser.chooseFile(STARTING_PATH);
        final Path path = chosenFile.orElseThrow();
        final String fileName = path.getFileName().toString();
        MatcherAssert.assertThat(fileName, is("good_input.txt"));
        MatcherAssert.assertThat(shownOnSwingThread.get(), is(true));
        verify(this.fileDialog).dispose();
    }

    /**
     * A cancelled dialog (no files) gives an empty result, and the dialog is still disposed, so the JVM can exit.
     */
    @Test
    public void chooseFile_cancelled_test() {
        Mockito.doReturn(new File[0])
                .when(this.fileDialog)
                .getFiles()
                ;

        final Optional<Path> chosenFile = this.fileChooser.chooseFile(STARTING_PATH);
        MatcherAssert.assertThat(chosenFile.isEmpty(), is(true));
        verify(this.fileDialog).dispose();
    }

    /**
     * When the dialog fails, it is still disposed, and the exception reaches the caller unchanged.
     */
    @Test
    public void chooseFile_failureStillDisposes_test() {
        doThrow(new MockDialogException())
                .when(this.fileDialog)
                .setVisible(true)
                ;

        assertThrows(MockDialogException.class, () -> {
            this.fileChooser.chooseFile(STARTING_PATH);
        });
        verify(this.fileDialog).dispose();
    }

    /**
     * Thrown by the mock dialog in place of a real failure.
     */
    private static final class MockDialogException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
