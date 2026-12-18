package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.money.PhysicalCurrencyFormat;
import com.example.cashregister.core.output.OutputModelMapper;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.io.WriterWrapper;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import org.apache.commons.io.FileUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests {@link TangoResultsWriter}: argument validation, the change line and error details it writes, what reaches the
 * caller when a write or a close fails, and the factories that create it. Runs in a Spring context from
 * {@link TestConfig}; the {@link OutputModelMapper} is a Mockito spy so a test can make it fail. Writers whose writes
 * fail are {@link FailingWriter}s; those whose close fails are {@link FailingWriter}s or Mockito spies of a
 * {@link StringWriter} with {@code close()} stubbed to throw.
 */
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = TestConfig.class)
public class TangoResultsWriterTests {
    /**
     * Creates the results writers; see {@link TangoResultsWriter.Factory}.
     */
    @Autowired
    private TangoResultsWriter.Factory resultsWriterFactory;

    /**
     * Spied on, so a test can make mapping fail; Spring resets the spy after each test, so the stubbed failure does
     * not carry over to other tests.
     */
    @MockitoSpyBean
    private OutputModelMapper outputModelMapper;

    @Autowired
    private TangoResultsWriterTestsUtils testsUtils;

    @Autowired
    private FilesWrapper filesWrapper;

    @Autowired
    private WriterWrapper writerWrapper;

    @Autowired
    @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER)
    private ObjectMapper jsonObjectMapper;

    /**
     * A null result list is rejected with {@link TangoResultsWriter.WriteResultListNullException}.
     */
    @Test
    public void write_WriteResultListNullException_test() {
        assertThrows(TangoResultsWriter.WriteResultListNullException.class, () -> {
            final TangoResultsWriter writer = this.resultsWriterFactory
                    .create(Writer.nullWriter(), Writer.nullWriter());
            writer.write((List<CalculateChangeResult>) null, Locale.US);
        });
    }

    /**
     * An empty result list is rejected with {@link TangoResultsWriter.WriteResultListEmptyException}.
     */
    @Test
    public void write_WriteResultListEmptyException_test() {
        assertThrows(TangoResultsWriter.WriteResultListEmptyException.class, () -> {
            final TangoResultsWriter writer = this.resultsWriterFactory
                    .create(Writer.nullWriter(), Writer.nullWriter());
            writer.write(Collections.emptyList(), Locale.US);
        });
    }

    /**
     * A null single result is rejected with {@link TangoResultsWriter.WriteResultNullException}.
     */
    @Test
    public void write_WriteResultNullException_test() {
        assertThrows(TangoResultsWriter.WriteResultNullException.class, () -> {
            final TangoResultsWriter writer = this.resultsWriterFactory
                    .create(Writer.nullWriter(), Writer.nullWriter());
            writer.write((CalculateChangeResult) null, Locale.US);
        });
    }

    /**
     * A failure of the model mapper, which is called for the error details even when there are no unsuccessful
     * results to map, as here, is passed on as it is, not wrapped: the writer calls the mapper outside the try that
     * wraps a failed JSON write, and the mapper itself wraps nothing (see {@link OutputModelMapper}), so the caller
     * gets the very exception that was thrown. Both writers are still closed, which is all the writer itself does here.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_mapperFails_exceptionPassedOnAndWritersClosed_test() throws IOException {
        final MockMapperException mapperException = new MockMapperException();
        this.mapperThrows(mapperException);
        final StringWriter changeWriter = spy(new StringWriter());
        final StringWriter errorDetailsWriter = spy(new StringWriter());
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final MockMapperException exception = assertThrows(MockMapperException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(exception, sameInstance(mapperException));
        MatcherAssert.assertThat(exception.getSuppressed(), emptyArray());
        verify(changeWriter).close();
        verify(errorDetailsWriter).close();
    }

    /**
     * When closing the writers also fails after a mapping failure, the mapping failure still reaches the caller,
     * with the close failure added to it as suppressed; otherwise the close failure would hide why nothing was
     * written.
     *
     * @throws IOException Not expected from the setup; the error details writer's close is made to throw one.
     */
    @Test
    public void write_mapperFailsAndCloseFails_closeFailureSuppressed_test() throws IOException {
        final MockMapperException mapperException = new MockMapperException();
        this.mapperThrows(mapperException);
        final StringWriter errorDetailsWriter = spy(new StringWriter());
        final IOException closeFailure = new IOException("close failed");
        doThrow(closeFailure)
                .when(errorDetailsWriter)
                .close()
                ;
        final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final MockMapperException exception = assertThrows(MockMapperException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(exception, sameInstance(mapperException));
        assertCloseFailureSuppressed(exception, closeFailure);
    }

    /**
     * When writing the error details fails, e.g. because the disk is full, and closing fails too, the write failure
     * reaches the caller with the close failure suppressed, rather than replaced by it.
     */
    @Test
    public void write_errorDetailsWriteFailsAndCloseFails_closeFailureSuppressed_test() {
        final FailingWriter errorDetailsWriter = FailingWriter.writeAndCloseFail();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final TangoResultsWriter.ErrorDetailsObjectMapperWriteValueException exception = assertThrows(
                TangoResultsWriter.ErrorDetailsObjectMapperWriteValueException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        assertCloseFailureSuppressed(exception, errorDetailsWriter.closeFailure);
        assertCausedBy(exception, errorDetailsWriter.writeFailure);
    }

    /**
     * When writing a change line fails and closing fails too, the write failure reaches the caller with the close
     * failure suppressed, rather than replaced by a {@code finally} block's close failure.
     */
    @Test
    public void write_changeWriteFailsAndCloseFails_closeFailureSuppressed_test() {
        final FailingWriter changeWriter = FailingWriter.writeAndCloseFail();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, new StringWriter());
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final TangoResultsWriter.ErrorDuringWriteOfChangeOutputForSuccessfulResultException exception = assertThrows(
                TangoResultsWriter.ErrorDuringWriteOfChangeOutputForSuccessfulResultException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        assertCloseFailureSuppressed(exception, changeWriter.closeFailure);
        assertCausedBy(exception, changeWriter.writeFailure);
    }

    /**
     * When everything was written, a close failure is the only failure, so it is thrown in a compound exception that
     * holds only it.
     */
    @Test
    public void write_allWrittenAndCloseFails_CheckAndThrowCompoundException_test() {
        final FailingWriter changeWriter = FailingWriter.closeFails();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, new StringWriter());
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final ExceptionList.CheckAndThrowCompoundException exception = assertThrows(
                ExceptionList.CheckAndThrowCompoundException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        MatcherAssert.assertThat(exception.getExceptionList().size(), is(1));
        MatcherAssert.assertThat(exception.getExceptionList().getFirst(), sameInstance(changeWriter.closeFailure));
    }

    /**
     * The same for the error details writer: an unsuccessful result is written to both outputs, then closing the error
     * details writer fails, and that close failure is the only one thrown.
     */
    @Test
    public void write_allWrittenAndErrorDetailsCloseFails_CheckAndThrowCompoundException_test() {
        final FailingWriter errorDetailsWriter = FailingWriter.closeFails();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createUnsuccessfulResult());

        final ExceptionList.CheckAndThrowCompoundException exception = assertThrows(
                ExceptionList.CheckAndThrowCompoundException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        MatcherAssert.assertThat(exception.getExceptionList().size(), is(1));
        MatcherAssert.assertThat(
                exception.getExceptionList().getFirst(),
                sameInstance(errorDetailsWriter.closeFailure));
    }

    /**
     * When writing an unsuccessful result's error summary line fails and closing fails too, the write failure, as
     * {@link TangoResultsWriter.ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException}, reaches the caller with
     * the close failure suppressed; the successful-result counterpart is
     * {@link #write_changeWriteFailsAndCloseFails_closeFailureSuppressed_test()}.
     */
    @Test
    public void write_errorSummaryWriteFailsAndCloseFails_closeFailureSuppressed_test() {
        final FailingWriter changeWriter = FailingWriter.writeAndCloseFail();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, new StringWriter());
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createUnsuccessfulResult());

        final TangoResultsWriter.ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException exception = assertThrows(
                TangoResultsWriter.ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException.class, () -> {
                    writer.write(resultList, Locale.US);
                });
        assertCloseFailureSuppressed(exception, changeWriter.closeFailure);
        assertCausedBy(exception, changeWriter.writeFailure);
    }

    /**
     * A list containing {@code null} is rejected before anything is written, and both writers are still closed, rather
     * than left open by a {@code NullPointerException} thrown outside any block that closes them.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_resultListContainsNull_WriteResultListElementNullException_test() throws IOException {
        final StringWriter changeWriter = spy(new StringWriter());
        final StringWriter errorDetailsWriter = spy(new StringWriter());
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, errorDetailsWriter);
        final List<CalculateChangeResult> resultList = Collections.singletonList(null);

        assertThrows(TangoResultsWriter.WriteResultListElementNullException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        verify(changeWriter).close();
        verify(errorDetailsWriter).close();
    }

    /**
     * An {@link Error} while writing, here from the mapper, is passed on as it is, and both writers are still closed,
     * as they are after an exception.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void write_mapperThrowsError_errorPassedOnAndWritersClosed_test() throws IOException {
        final MockError mapperError = new MockError();
        this.mapperThrows(mapperError);
        final StringWriter changeWriter = spy(new StringWriter());
        final StringWriter errorDetailsWriter = spy(new StringWriter());
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final MockError error = assertThrows(MockError.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(error, sameInstance(mapperError));
        verify(changeWriter).close();
        verify(errorDetailsWriter).close();
    }

    /**
     * An {@link Error} from closing the first writer does not stop the second from being closed, and is thrown as it
     * is, not wrapped, with the second writer's close failure suppressed; the second writer does not stay open.
     */
    @Test
    public void close_firstWriterThrowsError_secondClosedAndErrorThrown_test() {
        final MockError closeError = new MockError();
        final FailingWriter changeWriter = FailingWriter.closeThrows(closeError);
        final FailingWriter errorDetailsWriter = FailingWriter.closeFails();
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, errorDetailsWriter);

        final MockError error = assertThrows(MockError.class, () -> {
            writer.close();
        });
        MatcherAssert.assertThat(error, sameInstance(closeError));
        MatcherAssert.assertThat(error.getSuppressed(), arrayContaining(sameInstance(errorDetailsWriter.closeFailure)));
    }

    /**
     * An {@link Error} from closing both writers, both closed by {@link TangoResultsWriter#close()}: the first writer's
     * error is thrown as it is, with the second writer's error suppressed, so neither is lost.
     */
    @Test
    public void close_bothWritersThrowErrors_firstThrownSecondSuppressed_test() {
        final MockError firstCloseError = new MockError();
        final MockError secondCloseError = new MockError();
        final FailingWriter changeWriter = FailingWriter.closeThrows(firstCloseError);
        final FailingWriter errorDetailsWriter = FailingWriter.closeThrows(secondCloseError);
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, errorDetailsWriter);

        final MockError error = assertThrows(MockError.class, () -> {
            writer.close();
        });
        MatcherAssert.assertThat(error, sameInstance(firstCloseError));
        MatcherAssert.assertThat(error.getSuppressed(), arrayContaining(sameInstance(secondCloseError)));
    }

    /**
     * When writing fails, here in the mapper, and closing then throws an {@link Error}, the write failure still
     * reaches the caller, with the {@link Error} suppressed as it is, not wrapped.
     *
     * @throws IOException Not expected from the setup; the error details writer's close is made to throw an error.
     */
    @Test
    public void write_mapperFailsAndCloseThrowsError_errorSuppressed_test() throws IOException {
        final MockMapperException mapperException = new MockMapperException();
        this.mapperThrows(mapperException);
        final MockError closeError = new MockError();
        final StringWriter errorDetailsWriter = spy(new StringWriter());
        doThrow(closeError)
                .when(errorDetailsWriter)
                .close()
                ;
        final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), errorDetailsWriter);
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final MockMapperException exception = assertThrows(MockMapperException.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(exception, sameInstance(mapperException));
        MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeError)));
    }

    /**
     * When writing and closing fail with the very same {@link Error} object, as when the JVM reuses an
     * {@code OutOfMemoryError} it built in advance, that error is thrown as it is, rather than asked to suppress
     * itself, which throws an {@link IllegalArgumentException} that would replace it.
     *
     * @throws IOException Not expected from the setup; the change writer's close is made to throw an error.
     */
    @Test
    public void write_mapperAndCloseThrowSameError_errorThrownAsItIs_test() throws IOException {
        final MockError sameError = new MockError();
        this.mapperThrows(sameError);
        final StringWriter changeWriter = spy(new StringWriter());
        doThrow(sameError)
                .when(changeWriter)
                .close()
                ;
        final TangoResultsWriter writer = this.resultsWriterFactory.create(changeWriter, new StringWriter());
        final List<CalculateChangeResult> resultList = List.of(this.testsUtils.createSuccessfulResult());

        final MockError error = assertThrows(MockError.class, () -> {
            writer.write(resultList, Locale.US);
        });
        MatcherAssert.assertThat(error, sameInstance(sameError));
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }

    /**
     * An unsuccessful result's UUID appears in both outputs, the change and error summary and the error details, there
     * as its {@code "id"}, so the two can be matched up.
     */
    @Test
    public void write_withUnsuccessfulResults_test() {
        final CalculateChangeResult result = this.testsUtils.createUnsuccessfulResult();
        final String uuid = result.getUuid().toString();

        final TangoResultsWriterTestsUtils.WrittenOutputs outputs = this.testsUtils.writeAndCapture(result);
        final String summaryPointer = "error details for id: " + uuid;
        final String detailsId = "\"id\" : \"" + uuid + "\"";
        MatcherAssert.assertThat(outputs.changeOutputAndErrorSummary(), containsString(summaryPointer));
        MatcherAssert.assertThat(outputs.errorDetails(), containsString(detailsId));
    }

    /**
     * A successful result's UUID appears in neither output; only failures are identified there.
     */
    @Test
    public void write_withSuccessfulResults_test() {
        final CalculateChangeResult result = this.testsUtils.createSuccessfulResult();
        final String uuid = result.getUuid().toString();

        final TangoResultsWriterTestsUtils.WrittenOutputs outputs = this.testsUtils.writeAndCapture(result);
        MatcherAssert.assertThat(outputs.changeOutputAndErrorSummary(), not(containsString(uuid)));
        MatcherAssert.assertThat(outputs.errorDetails(), not(containsString(uuid)));
    }

    /**
     * The change line is written in the given output locale, the same one the error details name: here French,
     * whatever the configured output locale is.
     */
    @Test
    public void write_changeLineInOutputLocale_test() {
        final CalculateChangeResult result = this.testsUtils.createSuccessfulResult();
        final String expectedLine = PhysicalCurrencyFormat.format(result.getOutputChangeMultiSet(), Locale.FRANCE);

        final TangoResultsWriterTestsUtils.WrittenOutputs outputs =
                this.testsUtils.writeAndCapture(result, Locale.FRANCE);
        MatcherAssert.assertThat(outputs.changeOutputAndErrorSummary().strip(), is(expectedLine));
        MatcherAssert.assertThat(outputs.errorDetails(), containsString("\"outputLocale\" : \"fr-FR\""));
    }

    /**
     * A null output locale is rejected with {@link TangoResultsWriter.WriteOutputLocaleNullException}.
     */
    @Test
    public void write_WriteOutputLocaleNullException_test() {
        final CalculateChangeResult result = this.testsUtils.createSuccessfulResult();
        assertThrows(TangoResultsWriter.WriteOutputLocaleNullException.class, () -> {
            try (final TangoResultsWriter writer =
                         this.resultsWriterFactory.create(new StringWriter(), new StringWriter())) {
                writer.write(result, null);
            }
        });
    }

    /**
     * A writer created for a given change output and error summary file and error details file reports those same two
     * paths back, and the temp files are deleted afterwards.
     *
     * @throws IOException When a temp file cannot be created; deleting them is quiet and never throws.
     */
    @Test
    public void create_withOutputPathAndErrorPath_test() throws IOException {
        final Path changeOutputAndErrorSummaryFile = Files.createTempFile(FilesWrapper.TEMP_PREFIX, null);
        final Path errorDetailsFile = Files.createTempFile(FilesWrapper.TEMP_PREFIX, null);
        try (final TangoResultsWriter writer =
                     this.resultsWriterFactory.create(changeOutputAndErrorSummaryFile, errorDetailsFile)) {
            final Path changeFile = writer.queryChangeOutputAndErrorSummaryFile();
            final Path errorFile = writer.queryErrorDetailsFile();
            MatcherAssert.assertThat(changeFile, is(changeOutputAndErrorSummaryFile));
            MatcherAssert.assertThat(errorFile, is(errorDetailsFile));
        }
        finally {
            FileUtils.deleteQuietly(changeOutputAndErrorSummaryFile.toFile());
            FileUtils.deleteQuietly(errorDetailsFile.toFile());
        }
    }

    /**
     * A writer built on plain {@link java.io.Writer}s has no output file, so asking for it fails with
     * {@link TangoResultsWriter.QueryChangeOutputAndErrorSummaryFileException}.
     */
    @Test
    public void queryChangeOutputAndErrorSummaryFile_QueryChangeOutputAndErrorSummaryFileException_test() {
        assertThrows(TangoResultsWriter.QueryChangeOutputAndErrorSummaryFileException.class, () -> {
            final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), new StringWriter());
            writer.queryChangeOutputAndErrorSummaryFile();
        });
    }

    /**
     * A writer built on plain {@link java.io.Writer}s has no error details file, so asking for it fails with
     * {@link TangoResultsWriter.QueryErrorDetailsFileException}.
     */
    @Test
    public void queryErrorDetailsFile_QueryErrorDetailsFileException_test() {
        assertThrows(TangoResultsWriter.QueryErrorDetailsFileException.class, () -> {
            final TangoResultsWriter writer = this.resultsWriterFactory.create(new StringWriter(), new StringWriter());
            writer.queryErrorDetailsFile();
        });
    }

    /**
     * An {@link Error} while the writer opens its files is rethrown as it is, not wrapped in a project exception. The
     * factory under test gets a spy of {@link FilesWrapper} that throws the error when a file is opened, so no file is
     * created.
     */
    @Test
    public void create_errorOpeningFile_rethrown_test() {
        final MockError mockError = new MockError();
        final FilesWrapper filesWrapperSpy = spy(this.filesWrapper);
        doThrow(mockError)
                .when(filesWrapperSpy)
                .newBufferedWriter(any(Path.class))
                ;
        final TangoResultsWriter.Factory factory = new TangoResultsWriter.Factory(
                filesWrapperSpy,
                this.writerWrapper,
                this.outputModelMapper,
                this.jsonObjectMapper);
        final Path changeFile = Path.of(TangoResultsWriter.DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME);
        final Path errorFile = Path.of(TangoResultsWriter.DEFAULT_ERROR_DETAILS_FILENAME);

        final MockError thrown = assertThrows(MockError.class, () -> {
            factory.create(changeFile, errorFile);
        });

        MatcherAssert.assertThat(thrown, sameInstance(mockError));
    }

    /**
     * Makes the {@link OutputModelMapper} spy throw {@code throwable} when it maps the unsuccessful results, which
     * {@link TangoResultsWriter} does before it writes the error details. Spring resets the spy after each test, which
     * clears the stubbing.
     *
     * @param throwable The exception or error to throw, e.g. a {@link MockMapperException}.
     */
    private void mapperThrows(final Throwable throwable) {
        doThrow(throwable)
                .when(this.outputModelMapper)
                .mapToResultsDocument(Mockito.anyList(), any())
                ;
    }

    /**
     * Asserts that {@code cause} is in the cause chain of {@code exception}, i.e. the write failure that ended the
     * write is kept, not only the close failure.
     *
     * @param exception The exception the write threw.
     * @param cause The exception the failing writer's write threw.
     */
    private static void assertCausedBy(final Throwable exception, final Throwable cause) {
        final List<Throwable> causes = ExceptionUtils.getThrowableList(exception);
        MatcherAssert.assertThat(causes.contains(cause), is(true));
    }

    /**
     * Asserts that {@code exception} suppresses exactly one close failure, the writers' compound exception, and that
     * it holds exactly {@code closeFailure}, the exception the failing writer's {@code close()} threw.
     *
     * @param exception The exception the write threw.
     * @param closeFailure The exception the writer's {@code close()} threw.
     */
    private static void assertCloseFailureSuppressed(final Throwable exception, final Throwable closeFailure) {
        final Throwable[] suppressed = exception.getSuppressed();
        MatcherAssert.assertThat(
                suppressed,
                arrayContaining(instanceOf(ExceptionList.CheckAndThrowCompoundException.class)));
        final ExceptionList.CheckAndThrowCompoundException compound =
                (ExceptionList.CheckAndThrowCompoundException) suppressed[0];
        MatcherAssert.assertThat(compound.getExceptionList().size(), is(1));
        MatcherAssert.assertThat(compound.getExceptionList().getFirst(), sameInstance(closeFailure));
    }

    /**
     * A writer whose {@code close()} always fails, as when the final flush hits a full disk, and whose writes fail too
     * when asked. Not a Mockito spy: {@link StringWriter}'s write methods declare no {@link IOException}, so a spy
     * cannot be made to throw one from them. The failures are fields, so a test can check that the very same exception
     * reached the caller. Created by a named factory, e.g. {@link #writeAndCloseFail()}, so a test says which writer it
     * uses.
     */
    private static final class FailingWriter extends Writer {
        private final boolean isWriteFailing;

        private final IOException writeFailure = new IOException("disk full");

        private final Throwable closeFailure;

        /**
         * Private constructor; see the factories, e.g. {@link #closeFails()}.
         *
         * @param isWriteFailing Whether writes fail too.
         * @param closeFailure What {@code close()} throws: an {@link IOException} or an {@link Error}.
         */
        private FailingWriter(final boolean isWriteFailing, final Throwable closeFailure) {
            this.isWriteFailing = isWriteFailing;
            this.closeFailure = closeFailure;
        }

        /**
         * Creates a writer whose writes succeed and whose {@code close()} fails with an {@link IOException}.
         *
         * @return The writer.
         */
        static FailingWriter closeFails() {
            final IOException closeFailure = new IOException("close failed");
            return new FailingWriter(false, closeFailure);
        }

        /**
         * Creates a writer whose writes fail with {@link #writeFailure} and whose {@code close()} fails with an
         * {@link IOException}.
         *
         * @return The writer.
         */
        static FailingWriter writeAndCloseFail() {
            final IOException closeFailure = new IOException("close failed");
            return new FailingWriter(true, closeFailure);
        }

        /**
         * Creates a writer whose writes succeed and whose {@code close()} throws the given {@link Error}.
         *
         * @param closeError The error {@code close()} throws.
         *
         * @return The writer.
         */
        static FailingWriter closeThrows(final Error closeError) {
            return new FailingWriter(false, closeError);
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
            if (this.closeFailure instanceof final Error error) {
                throw error;
            }
            throw (IOException) this.closeFailure;
        }
    }

    /**
     * Thrown in place of a real {@link Error}, such as an {@code OutOfMemoryError}, which a test cannot cause safely.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }

    private static final class MockMapperException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
