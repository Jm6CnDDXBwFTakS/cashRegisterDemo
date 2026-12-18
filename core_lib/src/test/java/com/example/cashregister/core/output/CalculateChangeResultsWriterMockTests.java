package com.example.cashregister.core.output;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.calc.CalculateChangeResult;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests of {@link CalculateChangeResultsWriter#write(Collection, Locale)} when mapping, writing or closing fails, using
 * a spy of {@link OutputModelMapper}: the writer is always closed, and a close failure never replaces the failure
 * that ended the write.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeResultsWriterMockTests {
    /**
     * Creates the results writers; see {@link CalculateChangeResultsWriter.Factory}.
     */
    @Autowired
    private CalculateChangeResultsWriter.Factory resultsWriterFactory;

    /**
     * Spied on, so a test can make mapping fail; Spring resets the spy after each test, so the stubbed failure does
     * not carry over to other tests.
     */
    @MockitoSpyBean
    private OutputModelMapper outputModelMapper;

    /**
     * When mapping the results fails, the output writer is still closed, and the mapping exception reaches the caller.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_closesWriterWhenMappingFails_test() throws IOException {
        doThrow(new MockMapException())
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final StringWriter outputWriter = spy(new StringWriter());
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final CalculateChangeResult result = mock(CalculateChangeResult.class);
        final List<CalculateChangeResult> resultList = List.of(result);

        assertThrows(MockMapException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        verify(outputWriter).close();
    }

    /**
     * When mapping fails and closing fails too, the mapping failure reaches the caller with the
     * {@link CalculateChangeResultsWriter.CloseException} suppressed, rather than replaced by a {@code finally} block's
     * close failure.
     */
    @Test
    public void write_mapperFailsAndCloseFails_closeFailureSuppressed_test() {
        final MockMapException mapException = new MockMapException();
        doThrow(mapException)
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final FailingWriter outputWriter = new FailingWriter(false);
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final MockMapException exception = assertThrows(MockMapException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(exception, sameInstance(mapException));
        assertCloseFailureSuppressed(exception, outputWriter.closeFailure);
    }

    /**
     * When writing the JSON fails, e.g. because the disk is full, and closing fails too, the write failure reaches
     * the caller, its cause chain holding the writer's own exception, with the close failure suppressed. Mapping is
     * stubbed to give a document without results, so the test needs no real result.
     */
    @Test
    public void write_writeFailsAndCloseFails_closeFailureSuppressed_test() {
        doReturn(emptyDocument())
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final FailingWriter outputWriter = new FailingWriter(true);
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final CalculateChangeResultsWriter.WriteJsonException exception = assertThrows(
                CalculateChangeResultsWriter.WriteJsonException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        assertCloseFailureSuppressed(exception, outputWriter.closeFailure);
        final List<Throwable> causes = ExceptionUtils.getThrowableList(exception);
        MatcherAssert.assertThat(causes.contains(outputWriter.writeFailure), is(true));
    }

    /**
     * When everything was written, a close failure is the only failure, so it is thrown itself.
     */
    @Test
    public void write_allWrittenAndCloseFails_CloseException_test() {
        doReturn(emptyDocument())
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final FailingWriter outputWriter = new FailingWriter(false);
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final CalculateChangeResultsWriter.CloseException exception = assertThrows(
                CalculateChangeResultsWriter.CloseException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        MatcherAssert.assertThat(exception.getCause(), sameInstance(outputWriter.closeFailure));
    }

    /**
     * A collection containing {@code null} is rejected before mapping, and the output writer is still closed.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_resultCollectionContainsNull_WriteResultCollectionElementNullException_test() throws IOException {
        final StringWriter outputWriter = spy(new StringWriter());
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = Collections.singletonList(null);

        assertThrows(CalculateChangeResultsWriter.WriteResultCollectionElementNullException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        verify(outputWriter).close();
    }

    /**
     * An {@link Error} while writing, here from the mapper, is passed on as it is, and the output writer is still
     * closed.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_mapperThrowsError_errorPassedOnAndWriterClosed_test() throws IOException {
        final MockError mapperError = new MockError();
        doThrow(mapperError)
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final StringWriter outputWriter = spy(new StringWriter());
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final MockError error = assertThrows(MockError.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(error, sameInstance(mapperError));
        verify(outputWriter).close();
    }

    /**
     * When mapping fails and closing then throws an {@link Error}, the mapping failure still reaches the caller, with
     * the {@link Error} suppressed as it is; {@link CalculateChangeResultsWriter#close()} wraps only exceptions.
     *
     * @throws IOException Not expected from the setup; the output writer's close is made to throw an error.
     */
    @Test
    public void write_mapperFailsAndCloseThrowsError_errorSuppressed_test() throws IOException {
        final MockMapException mapException = new MockMapException();
        doThrow(mapException)
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final MockError closeError = new MockError();
        final StringWriter outputWriter = spy(new StringWriter());
        doThrow(closeError)
                .when(outputWriter)
                .close()
                ;
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final MockMapException exception = assertThrows(MockMapException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(exception, sameInstance(mapException));
        MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeError)));
    }

    /**
     * When mapping and closing fail with the very same {@link Error} object, as when the JVM reuses an
     * {@code OutOfMemoryError} it built in advance, that error is thrown as it is, rather than asked to suppress
     * itself, which throws an {@link IllegalArgumentException} that would replace it.
     *
     * @throws IOException Not expected from the setup; the output writer's close is made to throw an error.
     */
    @Test
    public void write_mapperAndCloseThrowSameError_errorThrownAsItIs_test() throws IOException {
        final MockError sameError = new MockError();
        doThrow(sameError)
                .when(this.outputModelMapper)
                .mapToResultsDocument(any(), any())
                ;
        final StringWriter outputWriter = spy(new StringWriter());
        doThrow(sameError)
                .when(outputWriter)
                .close()
                ;
        final CalculateChangeResultsWriter writer = this.resultsWriterFactory.create(outputWriter);
        final List<CalculateChangeResult> resultList = List.of(mock(CalculateChangeResult.class));

        final MockError error = assertThrows(MockError.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(error, sameInstance(sameError));
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }

    /**
     * A results document without results, for a stubbed mapping that succeeds.
     *
     * @return The document.
     */
    private static CalculateChangeResultsWriter.ResultsDocument emptyDocument() {
        final List<ResultOutput> results = List.of();
        return new CalculateChangeResultsWriter.ResultsDocument("en-US", results);
    }

    /**
     * Asserts that {@code exception} suppresses exactly one close failure, a
     * {@link CalculateChangeResultsWriter.CloseException} whose cause is {@code closeFailure}.
     *
     * @param exception The exception the write threw.
     * @param closeFailure The exception the writer's {@code close()} threw.
     */
    private static void assertCloseFailureSuppressed(final Throwable exception, final IOException closeFailure) {
        final Throwable[] suppressed = exception.getSuppressed();
        MatcherAssert.assertThat(
                suppressed,
                arrayContaining(instanceOf(CalculateChangeResultsWriter.CloseException.class)));
        MatcherAssert.assertThat(suppressed[0].getCause(), sameInstance(closeFailure));
    }

    /**
     * A writer whose {@code close()} always fails, as when the final flush hits a full disk, and whose writes fail too
     * when asked. Not a Mockito spy: {@link StringWriter}'s write methods declare no {@link IOException}, so a spy can
     * not be made to throw one from them. The failures are fields, so a test can check that the very same exception
     * reached the caller.
     */
    private static final class FailingWriter extends Writer {
        private final boolean isWriteFailing;

        private final IOException writeFailure = new IOException("disk full");

        private final IOException closeFailure = new IOException("close failed");

        FailingWriter(final boolean isWriteFailing) {
            this.isWriteFailing = isWriteFailing;
        }

        @Override
        public void write(final char[] buffer, final int offset, final int length) throws IOException {
            if (this.isWriteFailing) {
                throw this.writeFailure;
            }
        }

        @Override
        public void flush() {
        }

        @Override
        public void close() throws IOException {
            throw this.closeFailure;
        }
    }

    /**
     * Thrown in place of a real {@link Error}, such as an {@code OutOfMemoryError}, which a test cannot cause safely.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Thrown by the spy in place of a real mapping failure.
     */
    private static final class MockMapException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        MockMapException() {
            super("mock map failure");
        }
    }
}
