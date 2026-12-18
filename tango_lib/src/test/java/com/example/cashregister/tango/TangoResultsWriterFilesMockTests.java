package com.example.cashregister.tango;

import com.example.cashregister.core.shared.io.FilesWrapper;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.file.Path;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.ArrayMatching.hasItemInArray;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link TangoResultsWriter.Factory#create(Path, Path)} when opening the files fails, using a spy of
 * {@link FilesWrapper} so the second open can be made to fail after the first succeeds.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TestConfig.class)
public class TangoResultsWriterFilesMockTests {
    /**
     * The change output and error summary file; the spy returns a tracked writer for it, so nothing is written.
     */
    private static final Path CHANGE_FILE = Path.of("mock_change_output_and_error_summary.txt");
    /**
     * The error details file; the spy fails to open it.
     */
    private static final Path ERROR_FILE = Path.of("mock_error_details.json");

    /**
     * Creates the results writers; see {@link TangoResultsWriter.Factory}.
     */
    @Autowired
    private TangoResultsWriter.Factory resultsWriterFactory;

    /**
     * Spied on, so a test can make an open fail; Spring resets the spy after each test, so the stubbing does not carry
     * over to other tests.
     */
    @MockitoSpyBean
    private FilesWrapper filesWrapper;

    /**
     * When the error details file cannot be opened, the already open change output and error summary writer is closed,
     * and the open exception reaches the caller.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the verifying of {@code close()}
     *         declares it).
     */
    @Test
    public void create_closesFirstWriterWhenSecondOpenFails_test() throws IOException {
        final BufferedWriter changeWriter = spy(new BufferedWriter(Writer.nullWriter()));
        final MockOpenException openFailure = new MockOpenException();
        this.stubOpens(changeWriter, openFailure);

        assertThrows(MockOpenException.class, () -> {
            this.resultsWriterFactory.create(CHANGE_FILE, ERROR_FILE);
        });
        verify(changeWriter).close();
    }

    /**
     * When closing the first writer also fails, that exception is kept as a suppressed exception of the open
     * exception, which is still the one thrown.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the stubbing of {@code close()} declares
     *         it).
     */
    @Test
    public void create_closeExceptionIsSuppressed_test() throws IOException {
        final BufferedWriter changeWriter = spy(new BufferedWriter(Writer.nullWriter()));
        final IOException closeException = new IOException("mock close failure");
        doThrow(closeException)
                .when(changeWriter)
                .close()
                ;
        final MockOpenException openFailure = new MockOpenException();
        this.stubOpens(changeWriter, openFailure);

        final MockOpenException openException = assertThrows(MockOpenException.class, () -> {
            this.resultsWriterFactory.create(CHANGE_FILE, ERROR_FILE);
        });
        final Throwable[] suppressed = openException.getSuppressed();
        MatcherAssert.assertThat(suppressed, hasItemInArray(closeException));
    }

    /**
     * When opening the error details file throws an {@link Error}, the already open change output and error summary
     * writer is still closed, as after an exception, and the error reaches the caller as it is.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the verifying of {@code close()}
     *         declares it).
     */
    @Test
    public void create_secondOpenThrowsError_firstWriterClosed_test() throws IOException {
        final BufferedWriter changeWriter = spy(new BufferedWriter(Writer.nullWriter()));
        final MockError openError = new MockError();
        this.stubOpens(changeWriter, openError);

        final MockError error = assertThrows(MockError.class, () -> {
            this.resultsWriterFactory.create(CHANGE_FILE, ERROR_FILE);
        });
        MatcherAssert.assertThat(error, sameInstance(openError));
        verify(changeWriter).close();
    }

    /**
     * When opening and closing fail with the very same {@link Error} object, as when the JVM reuses an
     * {@code OutOfMemoryError} it built in advance, that error is thrown as it is, not replaced by the
     * {@link IllegalArgumentException} that asking it to suppress itself would throw.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the stubbing of {@code close()} declares
     *         it).
     */
    @Test
    public void create_secondOpenAndCloseThrowSameError_errorThrownAsItIs_test() throws IOException {
        final BufferedWriter changeWriter = spy(new BufferedWriter(Writer.nullWriter()));
        final MockError sameError = new MockError();
        doThrow(sameError)
                .when(changeWriter)
                .close()
                ;
        this.stubOpens(changeWriter, sameError);

        final MockError error = assertThrows(MockError.class, () -> {
            this.resultsWriterFactory.create(CHANGE_FILE, ERROR_FILE);
        });
        MatcherAssert.assertThat(error, sameInstance(sameError));
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }

    /**
     * When opening the error details file fails and closing the first writer then throws a different {@link Error},
     * the open failure still reaches the caller, with the {@link Error} suppressed, rather than escaping the close and
     * replacing the open failure.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the stubbing of {@code close()} declares
     *         it).
     */
    @Test
    public void create_secondOpenFailsAndCloseThrowsError_errorSuppressed_test() throws IOException {
        final BufferedWriter changeWriter = spy(new BufferedWriter(Writer.nullWriter()));
        final MockError closeError = new MockError();
        doThrow(closeError)
                .when(changeWriter)
                .close()
                ;
        final MockOpenException openFailure = new MockOpenException();
        this.stubOpens(changeWriter, openFailure);

        final MockOpenException openException = assertThrows(MockOpenException.class, () -> {
            this.resultsWriterFactory.create(CHANGE_FILE, ERROR_FILE);
        });
        MatcherAssert.assertThat(openException.getSuppressed(), arrayContaining(sameInstance(closeError)));
    }

    /**
     * Makes the {@link FilesWrapper} spy open {@link #CHANGE_FILE} as {@code changeWriter} and fail to open
     * {@link #ERROR_FILE} with {@code errorFileFailure}, so the factory has one writer open when the second open fails.
     * Spring resets the spy after each test, which clears the stubbing.
     *
     * @param changeWriter The writer returned for the change output and error summary file, a spy a test can verify.
     * @param errorFileFailure What opening the error details file throws, e.g. a {@link MockOpenException}.
     */
    private void stubOpens(final BufferedWriter changeWriter, final Throwable errorFileFailure) {
        doReturn(changeWriter)
                .when(this.filesWrapper)
                .newBufferedWriter(CHANGE_FILE)
                ;
        doThrow(errorFileFailure)
                .when(this.filesWrapper)
                .newBufferedWriter(ERROR_FILE)
                ;
    }

    /**
     * Thrown in place of a real {@link Error}, such as an {@code OutOfMemoryError}, which a test cannot cause safely.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Thrown by the spy in place of a real failure to open a file.
     */
    private static final class MockOpenException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        MockOpenException() {
            super("mock open failure");
        }
    }
}
