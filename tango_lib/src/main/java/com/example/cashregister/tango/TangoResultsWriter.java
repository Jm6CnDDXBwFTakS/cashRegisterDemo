package com.example.cashregister.tango;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.money.PhysicalCurrencyFormat;
import com.example.cashregister.core.output.CalculateChangeResultsWriter;
import com.example.cashregister.core.output.OutputModelMapper;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.ExceptionList;
import com.example.cashregister.core.shared.exceptions.SuppressedExceptions;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.io.WriterWrapper;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

import java.io.Writer;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Writes Tango change results to two outputs: a change output and error summary, one line per row, e.g.
 * {@code [penny [$0.01 (USD)]:3]} for a row of 0.03 change, or {@code  E: see the error details for id: ...} for a
 * failed row; and error details, the failed rows in the JSON output format, each under the same {@code id}.
 * <p>
 * Each writer belongs to one pair of outputs, files or writers, and is closed after use; create one with
 * {@link Factory}. Example: {@code final TangoResultsWriter writer = factory.create(changeFile, errorFile);} then
 * {@code writer.write(results, locale);}, which closes both outputs when it returns or fails. The project's callers
 * also pass {@code writer::close} to {@link com.example.cashregister.core.shared.io.Closing#runThenClose}, so the
 * outputs are closed even if the write is never reached, rather than with try-with-resources, which can let a
 * self-suppression error replace a failure; see {@code Closing}.
 */
public final class TangoResultsWriter implements AutoCloseable {
    /**
     * Default filename for change output and error summary.
     */
    public static final String DEFAULT_CHANGE_OUTPUT_AND_ERROR_SUMMARY_FILENAME = "change_output_and_error_summary.txt";
    /**
     * Default filename for error details.
     */
    public static final String DEFAULT_ERROR_DETAILS_FILENAME = "error_details.json";
    /**
     * The change output and error summary line of a failed row, a {@link String#format(String, Object...)} pattern
     * for its id, a UUID, e.g. {@code  E: see the error details for id: 0f8e...}; the same value is the row's
     * {@code "id"} in the error details, so the two outputs can be matched up.
     */
    private static final String ERROR_SUMMARY_FORMAT = " E: see the error details for id: %s";
    /**
     * The change output and error summary writer.
     */
    private final Writer changeOutputAndErrorSummaryWriter;
    /**
     * The error details writer.
     */
    private final Writer errorDetailsWriter;
    /**
     * The change output and error summary file; {@code null} when this writer was given writers, not files.
     */
    private final Path changeOutputAndErrorSummaryFile;
    /**
     * The error details file; {@code null} when this writer was given writers, not files.
     */
    private final Path errorDetailsFile;
    /**
     * The factory that created this writer; gives the helpers of its Spring context.
     */
    private final Factory factory;

    /**
     * Private constructor; see {@link Factory#create(Writer, Writer)}. Writes to the two writers given, so this writer
     * has no files.
     *
     * @param changeOutputAndErrorSummaryWriter The change output and error summary writer.
     * @param errorDetailsWriter The error details writer.
     * @param factory The factory creating this writer; see {@link #factory}.
     */
    private TangoResultsWriter(
            final Writer changeOutputAndErrorSummaryWriter,
            final Writer errorDetailsWriter,
            final Factory factory) {
        this(changeOutputAndErrorSummaryWriter, errorDetailsWriter, null, null, factory);
    }

    /**
     * Private constructor; see {@link Factory#create(Path, Path)}. Opens a writer on each of the two files.
     * <p>
     * The two files are opened one after the other, so opening the second can fail after the first is already open;
     * the first writer is then closed before the exception is rethrown, since no {@code TangoResultsWriter} exists
     * for a caller to close. (The statements before {@code this(...)} use Java 25's flexible constructor bodies, which
     * allow code that does not touch {@code this} before calling another constructor.)
     *
     * @param changeOutputAndErrorSummaryFile The change output and error summary file.
     * @param errorDetailsFile The error details file.
     * @param factory The factory creating this writer; see {@link #factory}.
     *
     * @see #newErrorDetailsWriter(FilesWrapper, Path, Writer)
     */
    private TangoResultsWriter(
            final Path changeOutputAndErrorSummaryFile,
            final Path errorDetailsFile,
            final Factory factory) {
        final FilesWrapper filesWrapper = factory.filesWrapper;
        final Writer changeOutputAndErrorSummaryWriter =
                filesWrapper.newBufferedWriter(changeOutputAndErrorSummaryFile);
        final Writer errorDetailsWriter =
                newErrorDetailsWriter(filesWrapper, errorDetailsFile, changeOutputAndErrorSummaryWriter);
        this(
                changeOutputAndErrorSummaryWriter,
                errorDetailsWriter,
                changeOutputAndErrorSummaryFile,
                errorDetailsFile,
                factory);
    }

    /**
     * The constructor the other two call, so every field is set in one place and can be final.
     *
     * @param changeOutputAndErrorSummaryWriter The change output and error summary writer.
     * @param errorDetailsWriter The error details writer.
     * @param changeOutputAndErrorSummaryFile The change output and error summary file, or {@code null}.
     * @param errorDetailsFile The error details file, or {@code null}.
     * @param factory The factory creating this writer; see {@link #factory}.
     */
    private TangoResultsWriter(
            final Writer changeOutputAndErrorSummaryWriter,
            final Writer errorDetailsWriter,
            final Path changeOutputAndErrorSummaryFile,
            final Path errorDetailsFile,
            final Factory factory) {
        this.changeOutputAndErrorSummaryWriter = changeOutputAndErrorSummaryWriter;
        this.errorDetailsWriter = errorDetailsWriter;
        this.changeOutputAndErrorSummaryFile = changeOutputAndErrorSummaryFile;
        this.errorDetailsFile = errorDetailsFile;
        this.factory = factory;
    }

    /**
     * Returns the change output and error summary file; empty when this writer was given writers, not files.
     *
     * @return The change output and error summary file, if any.
     */
    public Optional<Path> findChangeOutputAndErrorSummaryFile() {
        return Optional.ofNullable(this.changeOutputAndErrorSummaryFile);
    }

    /**
     * Returns the change output and error summary file, for a caller that knows this writer was given files.
     *
     * @return The change output and error summary file.
     *
     * @throws QueryChangeOutputAndErrorSummaryFileException When this writer was given writers, not files.
     * @see #findChangeOutputAndErrorSummaryFile()
     */
    public Path queryChangeOutputAndErrorSummaryFile() {
        return this.findChangeOutputAndErrorSummaryFile()
                .orElseThrow(QueryChangeOutputAndErrorSummaryFileException::new);
    }

    /**
     * Returns the error details file; empty when this writer was given writers, not files.
     *
     * @return The error details file, if any.
     */
    public Optional<Path> findErrorDetailsFile() {
        return Optional.ofNullable(this.errorDetailsFile);
    }

    /**
     * Returns the error details file, for a caller that knows this writer was given files.
     *
     * @return The error details file.
     *
     * @throws QueryErrorDetailsFileException When this writer was given writers, not files.
     * @see #findErrorDetailsFile()
     */
    public Path queryErrorDetailsFile() {
        return this.findErrorDetailsFile().orElseThrow(QueryErrorDetailsFileException::new);
    }

    /**
     * Writes one result to both outputs, then closes them; see {@link #write(List, Locale)}.
     *
     * @param result The result to write.
     * @param outputLocale The locale to write the values in.
     *
     * @throws WriteResultNullException When {@code result} is {@code null}; the writers are closed first.
     * @see #write(List, Locale)
     */
    public void write(final CalculateChangeResult result, final Locale outputLocale) {
        if (result == null) {
            throw this.closedAfter(new WriteResultNullException());
        }
        final List<CalculateChangeResult> resultList = Collections.singletonList(result);
        this.write(resultList, outputLocale);
    }

    /**
     * Writes the results to both outputs, the change output and error summary and the error details, then closes
     * them.
     * <p>
     * Both writers are closed on every failure too, an {@link Error} included. A close failure then rides along as
     * suppressed by the failure that ended the write, rather than replacing it (see {@link SuppressedExceptions});
     * only when everything was written is a close failure thrown itself.
     * <p>
     * The output locale is the caller's choice, as for
     * {@link CalculateChangeResultsWriter#write(java.util.Collection, Locale)}; the error details name it as
     * {@code outputLocale}.
     *
     * @param resultList The results to write.
     * @param outputLocale The locale to write the values in.
     *
     * @throws WriteResultListNullException When {@code resultList} is {@code null}.
     * @throws WriteResultListEmptyException When {@code resultList} is empty.
     * @throws WriteResultListElementNullException When {@code resultList} contains {@code null}.
     * @throws WriteOutputLocaleNullException When {@code outputLocale} is {@code null}.
     * @throws ErrorDetailsObjectMapperWriteValueException When the error details cannot be written to the error details
     * writer via {@link ObjectWriter#writeValue(Writer, Object)}.
     * @throws ErrorDuringWriteOfChangeOutputForSuccessfulResultException When a successful result's change cannot be
     * written to the change output and error summary writer.
     * @throws ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException When an unsuccessful result's error summary
     * cannot be written to the change output and error summary writer.
     * @throws ExceptionList.CheckAndThrowCompoundException When everything was written but closing either writer
     * fails; after any other failure, it is suppressed by that failure instead. See {@link #close()}, which throws an
     * {@link Error} from closing as it is.
     * @see #writeErrorDetails(List, Locale)
     * @see #writeChangeOutputOrErrorSummary(CalculateChangeResult, Locale)
     */
    public void write(final List<CalculateChangeResult> resultList, final Locale outputLocale) {
        if (resultList == null) {
            throw this.closedAfter(new WriteResultListNullException());
        }
        if (resultList.isEmpty()) {
            throw this.closedAfter(new WriteResultListEmptyException());
        }
        /* anyMatch rather than contains(null): an immutable list such as List.of(...) throws on contains(null) */
        final boolean isAnyResultNull = resultList
                .stream()
                .anyMatch(Objects::isNull)
                ;
        if (isAnyResultNull) {
            throw this.closedAfter(new WriteResultListElementNullException());
        }
        if (outputLocale == null) {
            throw this.closedAfter(new WriteOutputLocaleNullException());
        }

        try {
            this.writeErrorDetails(resultList, outputLocale);
            resultList.forEach((final CalculateChangeResult result) -> {
                this.writeChangeOutputOrErrorSummary(result, outputLocale);
            });
        }
        /* Throwable, as try-with-resources catches; rethrown as is, see Closing */
        catch (final Throwable failure) {
            /* not "throw this.closedAfter(failure)": only the catch parameter itself keeps its precise type */
            this.closedAfter(failure);
            throw failure;
        }
        /* everything was written; a close failure now is the only failure, so it is thrown as it is */
        this.close();
    }

    /**
     * Closes the {@link #changeOutputAndErrorSummaryWriter} and {@link #errorDetailsWriter} of this writer. Both are
     * always closed: a failure closing the first does not stop the second.
     *
     * @throws ExceptionList.CheckAndThrowCompoundException When closing either writer throws an exception, or a
     * throwable that is neither an {@link Exception} nor an {@link Error}, and neither throws an {@link Error}; those
     * failures are in the exception list of the compound exception.
     * @throws Error When closing either writer throws an {@link Error}; it is thrown as it is, not wrapped, with the
     * other writer's failure, if any, as suppressed.
     */
    @Override
    public void close() {
        final ExceptionList exceptionList = new ExceptionList();
        closeInto(this.changeOutputAndErrorSummaryWriter, exceptionList);
        closeInto(this.errorDetailsWriter, exceptionList);

        /* an Error is thrown as it is, not wrapped in the compound exception, which is for ordinary failures; the
            other writer was still closed, and its failure, if any, is kept as suppressed */
        final Optional<Error> error = exceptionList
                .stream()
                .filter(Error.class::isInstance)
                .map(Error.class::cast)
                .findFirst()
                ;
        if (error.isPresent()) {
            final Error firstError = error.get();
            exceptionList
                    .stream()
                    .filter((final Throwable throwable) -> {
                        return throwable != firstError;
                    })
                    .forEach(firstError::addSuppressed)
                    ;
            throw firstError;
        }
        exceptionList.checkAndThrow();
    }

    /**
     * Maps the unsuccessful results to a results document and writes it, as JSON, to the error details writer. Leaves
     * closing to {@link #write(List, Locale)}, which closes both writers whatever happens here.
     *
     * @param resultList The results; only the unsuccessful ones are written.
     * @param outputLocale The locale to write the values in, also named as {@code outputLocale}.
     *
     * @throws ErrorDetailsObjectMapperWriteValueException When the document cannot be written to the error details
     * writer via {@link ObjectWriter#writeValue(Writer, Object)}.
     */
    private void writeErrorDetails(final List<CalculateChangeResult> resultList, final Locale outputLocale) {
        final List<CalculateChangeResult> unsuccessful = resultList
                .stream()
                .filter(CalculateChangeResult::isNotSuccessful)
                .collect(Collectors.toList())
                ;
        /* the mapper uses the output locale both for the outputLocale of the error details and to format their
            values (see OutputModelMapper) */
        final CalculateChangeResultsWriter.ResultsDocument errorDetails =
                this.factory.outputModelMapper.mapToResultsDocument(unsuccessful, outputLocale);
        try {
            final ObjectWriter objectWriter = this.factory.jsonObjectMapper.writerWithDefaultPrettyPrinter();
            objectWriter.writeValue(this.errorDetailsWriter, errorDetails);
        }
        catch (final Exception exception) {
            throw new ErrorDetailsObjectMapperWriteValueException(exception);
        }
    }

    /**
     * Writes one result's line to the change output and error summary: its change, e.g. for en-US
     * {@code [quarter [$0.25 (USD)]:3]}, or, for a failed result, {@link #ERROR_SUMMARY_FORMAT} with its id. The
     * failed result's details are written by {@link #writeErrorDetails(List, Locale)}.
     *
     * @param calculateChangeResult The result to write.
     * @param outputLocale The locale to write the change in, the same one the error details name.
     *
     * @throws ErrorDuringWriteOfChangeOutputForSuccessfulResultException When a successful change output cannot be
     * written to the change output and error summary writer.
     * @throws ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException When an unsuccessful error summary cannot
     * be written to the change output and error summary writer.
     */
    private void writeChangeOutputOrErrorSummary(
            final CalculateChangeResult calculateChangeResult,
            final Locale outputLocale) {
        final WriterWrapper writerWrapper = this.factory.writerWrapper;
        if (calculateChangeResult.isSuccessful()) {
            try {
                final String message = PhysicalCurrencyFormat.format(
                        calculateChangeResult.getOutputChangeMultiSet(),
                        outputLocale);
                writerWrapper.writeLine(this.changeOutputAndErrorSummaryWriter, message);
            }
            catch (final Exception exception) {
                throw new ErrorDuringWriteOfChangeOutputForSuccessfulResultException(exception);
            }
        }
        else {
            try {
                final UUID uuid = calculateChangeResult.getUuid();
                final String message = String.format(ERROR_SUMMARY_FORMAT, uuid);
                writerWrapper.writeLine(this.changeOutputAndErrorSummaryWriter, message);
            }
            catch (final Exception exception) {
                throw new ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException(exception);
            }
        }
    }

    /**
     * Closes both writers after {@code failure}, keeping a close failure as suppressed by {@code failure} rather than
     * letting it replace it, as a {@code finally} block would; see {@link SuppressedExceptions}.
     * <p>
     * Returns {@code failure}, so a guard reads {@code throw this.closedAfter(new WriteResultListNullException());}.
     *
     * @param failure The failure the caller is about to throw.
     * @param <T> The failure's type, so the caller throws it with its exact type.
     *
     * @return {@code failure}.
     */
    private <T extends Throwable> T closedAfter(final T failure) {
        try {
            this.close();
        }
        catch (final Throwable closeException) {
            SuppressedExceptions.add(failure, closeException);
        }
        return failure;
    }

    /**
     * Opens the error details writer; if that fails, closes the already open change output and error summary writer
     * and rethrows the failure, an {@link Error} included, with any close failure suppressed (see
     * {@link SuppressedExceptions}). Example: the error details file is in a directory that does not exist.
     *
     * @param filesWrapper See {@link FilesWrapper}.
     * @param errorDetailsFile The error details file.
     * @param changeOutputAndErrorSummaryWriter The already open change output and error summary writer.
     *
     * @return The error details writer.
     */
    private static Writer newErrorDetailsWriter(
            final FilesWrapper filesWrapper,
            final Path errorDetailsFile,
            final Writer changeOutputAndErrorSummaryWriter) {
        try {
            return filesWrapper.newBufferedWriter(errorDetailsFile);
        }
        /* Throwable, as try-with-resources catches; rethrown as is, see Closing */
        catch (final Throwable failure) {
            try {
                changeOutputAndErrorSummaryWriter.close();
            }
            catch (final Throwable closeException) {
                SuppressedExceptions.add(failure, closeException);
            }
            throw failure;
        }
    }

    /**
     * Closes one writer, adding whatever it throws, an {@link Error} or even a direct {@link Throwable} subclass
     * included, to {@code exceptionList} rather than throwing it, so the other writer is closed even when this one
     * fails. Example: closing the change output writer fails with an {@code IOException}; the error details writer is
     * still closed, then {@link #close()} throws.
     *
     * @param writer The writer to close.
     * @param exceptionList Collects the failure, if any.
     */
    private static void closeInto(final Writer writer, final ExceptionList exceptionList) {
        try {
            writer.close();
        }
        catch (final Throwable exception) {
            exceptionList.add(exception);
        }
    }

    /**
     * Creates Tango results writers with the helpers of its own Spring context, for the reason given at
     * {@link CalculateChangeResultsWriter.Factory}; e.g.
     * {@code factory.create(changeOutputFile, errorDetailsFile).write(results, locale)}.
     */
    @Component(Factory.QUALIFIER)
    public static final class Factory {
        /**
         * Spring qualifier.
         */
        public static final String QUALIFIER = "com.example.cashregister.tango.TangoResultsWriter.Factory";
        /**
         * Opens the output files.
         */
        private final FilesWrapper filesWrapper;
        /**
         * Writes the change output and error summary lines.
         */
        private final WriterWrapper writerWrapper;
        /**
         * Maps unsuccessful results to the error details document.
         */
        private final OutputModelMapper outputModelMapper;
        /**
         * Writes the error details as JSON.
         */
        private final ObjectMapper jsonObjectMapper;

        /**
         * Autowired constructor.
         *
         * @param filesWrapper See {@link FilesWrapper}.
         * @param writerWrapper See {@link WriterWrapper}.
         * @param outputModelMapper See {@link OutputModelMapper}.
         * @param jsonObjectMapper See {@link ObjectMapperConfig#jsonObjectMapper()}.
         */
        @Autowired
        Factory(
                final FilesWrapper filesWrapper,
                final WriterWrapper writerWrapper,
                final OutputModelMapper outputModelMapper,
                @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper) {
            this.filesWrapper = filesWrapper;
            this.writerWrapper = writerWrapper;
            this.outputModelMapper = outputModelMapper;
            this.jsonObjectMapper = jsonObjectMapper;
        }

        /**
         * Creates a results writer which writes to the provided writers.
         *
         * @param changeOutputAndErrorSummaryWriter The change output and error summary writer.
         * @param errorDetailsWriter The error details writer.
         *
         * @return A {@link TangoResultsWriter}; closed by its {@code write} methods.
         */
        TangoResultsWriter create(final Writer changeOutputAndErrorSummaryWriter, final Writer errorDetailsWriter) {
            return new TangoResultsWriter(changeOutputAndErrorSummaryWriter, errorDetailsWriter, this);
        }

        /**
         * Creates a results writer which writes to the provided files.
         *
         * @param changeOutputAndErrorSummaryFile The change output and error summary file.
         * @param errorDetailsFile The error details file.
         *
         * @return A {@link TangoResultsWriter}; closed by its {@code write} methods.
         */
        public TangoResultsWriter create(final Path changeOutputAndErrorSummaryFile, final Path errorDetailsFile) {
            return new TangoResultsWriter(changeOutputAndErrorSummaryFile, errorDetailsFile, this);
        }
    }

    /**
     * Thrown by {@link #write(CalculateChangeResult, Locale)} when the result is {@code null}, a programming error.
     * Separate from the list overload's exception, so the class name says which call failed.
     */
    static final class WriteResultNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultNullException() {
            super("result must not be null");
        }
    }

    /**
     * Thrown by {@link #write(List, Locale)} when the result list is {@code null}.
     */
    static final class WriteResultListNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultListNullException() {
            super("resultList must not be null");
        }
    }

    /**
     * Thrown by {@link #write(List, Locale)} when the result list is empty.
     */
    static final class WriteResultListEmptyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultListEmptyException() {
            super("resultList must not be empty");
        }
    }

    /**
     * Thrown by {@link #write(List, Locale)} when the result list contains {@code null}, a programming error, not
     * invalid input. Checked before writing, so nothing is written for a list that cannot be written whole.
     */
    static final class WriteResultListElementNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultListElementNullException() {
            super("resultList must not contain null");
        }
    }

    /**
     * Thrown by {@link #write(List, Locale)} when the output locale is {@code null}.
     */
    static final class WriteOutputLocaleNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteOutputLocaleNullException() {
            super("outputLocale must not be null");
        }
    }

    /**
     * Thrown by {@link #writeErrorDetails(List, Locale)} when the error details cannot be written as JSON; the cause
     * says why, e.g. Jackson's {@code JacksonIOException} around an {@code IOException} from a full disk (Jackson 3
     * wraps checked I/O exceptions in its own unchecked one).
     */
    static final class ErrorDetailsObjectMapperWriteValueException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ErrorDetailsObjectMapperWriteValueException(final Throwable cause) {
            super("could not write error details", cause);
        }
    }

    /**
     * Thrown by {@link #writeChangeOutputOrErrorSummary(CalculateChangeResult, Locale)} when a successful result's
     * change line cannot be written.
     */
    static final class ErrorDuringWriteOfChangeOutputForSuccessfulResultException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ErrorDuringWriteOfChangeOutputForSuccessfulResultException(final Throwable cause) {
            super("could not write a successful result's change to the change output and error summary", cause);
        }
    }

    /**
     * Thrown by {@link #writeChangeOutputOrErrorSummary(CalculateChangeResult, Locale)} when an unsuccessful result's
     * error summary line cannot be written.
     */
    static final class ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ErrorDuringWriteOfErrorSummaryForUnsuccessfulResultException(final Throwable cause) {
            super("could not write an unsuccessful result's error summary to the change output and error summary",
                    cause);
        }
    }

    /**
     * Thrown by {@link #queryChangeOutputAndErrorSummaryFile()} when this writer was given writers, not files.
     */
    static final class QueryChangeOutputAndErrorSummaryFileException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        QueryChangeOutputAndErrorSummaryFileException() {
            super("change output and error summary file is not available; this writer does not write to files");
        }
    }

    /**
     * Thrown by {@link #queryErrorDetailsFile()} when this writer was given writers, not files.
     */
    static final class QueryErrorDetailsFileException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        QueryErrorDetailsFileException() {
            super("error details file is not available; this writer does not write to files");
        }
    }
}
