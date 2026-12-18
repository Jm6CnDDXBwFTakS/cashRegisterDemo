package com.example.cashregister.core.output;

import com.example.cashregister.core.calc.CalculateChangeResult;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.FilesWrapper;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectWriter;

import java.io.Writer;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Writes calculate change results as JSON, to a file or any {@link Writer}, then closes it. Example:
 * {@code factory.create(Path.of("output.json")).write(results, Locale.US)}; see the README's JSON file formats
 * section for the output.
 * <p>
 * Writers are created by the {@link Factory} bean, which says why.
 */
public final class CalculateChangeResultsWriter implements AutoCloseable {
    /**
     * The name of the output file the desktop demo writes, in its temp directory.
     */
    public static final String DEFAULT_OUTPUT_FILENAME = "output.json";
    /**
     * Where the JSON goes; closed after the write.
     */
    private final Writer outputWriter;
    /**
     * The factory that created this writer; gives the mapper and JSON mapper of its Spring context.
     */
    private final Factory factory;

    /**
     * Private constructor; see {@link Factory#create(Writer)} and {@link Factory#create(Path)}.
     *
     * @param outputWriter Where the JSON goes.
     * @param factory The factory creating this writer.
     */
    private CalculateChangeResultsWriter(final Writer outputWriter, final Factory factory) {
        this.outputWriter = outputWriter;
        this.factory = factory;
    }

    /**
     * Writes one result, then closes the output; see {@link #write(Collection, Locale)}.
     *
     * @param result The result to write.
     * @param outputLocale The locale to write the values in, e.g. {@link CashRegisterProperties#getOutputLocale()}.
     *
     * @throws WriteResultNullException When result is null; the writer is closed first, as in
     * {@link #write(Collection, Locale)}, which throws the rest.
     * @see #write(Collection, Locale)
     */
    public void write(final CalculateChangeResult result, final Locale outputLocale) {
        if (result == null) {
            throw this.closedAfter(new WriteResultNullException());
        }
        this.write(Collections.singleton(result), outputLocale);
    }

    /**
     * Writes the results, then closes the output.
     * <p>
     * The caller gives the output locale, usually {@link CashRegisterProperties#getOutputLocale()}, read once; it is
     * used both for {@code outputLocale} and to format every value, so the two always match (see
     * {@link OutputModelMapper}). Why a parameter rather than a setting read here: the caller decides, so a network
     * service could write each request in its own locale. Example: {@code writer.write(results, Locale.FRANCE)} writes
     * {@code "2,50 € (EUR)"} and {@code "fr-FR"}.
     * <p>
     * The output is closed on every failure too, an {@link Error} included, and a close failure is then kept as
     * suppressed by the failure that ended the write, as {@link com.example.cashregister.core.shared.io.Closing} does.
     * Only when everything was written is a close failure thrown itself.
     *
     * @param resultCollection The result list to write.
     * @param outputLocale The locale to write the values in.
     *
     * @throws WriteResultCollectionNullException When {@code resultCollection} is null.
     * @throws WriteResultCollectionEmptyException When {@code resultCollection} is empty.
     * @throws WriteResultCollectionElementNullException When {@code resultCollection} contains null.
     * @throws WriteOutputLocaleNullException When {@code outputLocale} is null.
     * @throws WriteJsonException When {@link ObjectWriter#writeValue(Writer, Object)} fails, e.g. the disk is full;
     * that exception is the cause.
     * @throws CloseException When everything was written but closing the output writer fails; after any other
     * failure, it is suppressed by that failure instead.
     */
    public void write(final Collection<CalculateChangeResult> resultCollection, final Locale outputLocale) {
        if (resultCollection == null) {
            throw this.closedAfter(new WriteResultCollectionNullException());
        }
        if (resultCollection.isEmpty()) {
            throw this.closedAfter(new WriteResultCollectionEmptyException());
        }
        /* anyMatch rather than contains(null): an immutable collection such as List.of(...) throws on contains(null) */
        final boolean isAnyResultNull = resultCollection
                .stream()
                .anyMatch(Objects::isNull)
                ;
        if (isAnyResultNull) {
            throw this.closedAfter(new WriteResultCollectionElementNullException());
        }
        if (outputLocale == null) {
            throw this.closedAfter(new WriteOutputLocaleNullException());
        }

        /* close on any failure and rethrow it as it is, as Closing does; not a finally block, where a close failure
            would replace it */
        try {
            final ResultsDocument resultsDocument =
                    this.factory.outputModelMapper.mapToResultsDocument(resultCollection, outputLocale);
            final ObjectWriter objectWriter = this.factory.jsonObjectMapper.writerWithDefaultPrettyPrinter();
            try {
                objectWriter.writeValue(this.outputWriter, resultsDocument);
            }
            catch (final Exception exception) {
                throw new WriteJsonException(exception);
            }
        }
        catch (final Throwable failure) {
            /* not closedAfter: a method's return value loses the precise type the compiler knows here */
            Closing.closeAfterFailure(this::close, failure);
            throw failure;
        }
        /* everything was written; a close failure now is the only failure, so it is thrown as it is */
        this.close();
    }

    /**
     * Closes the output writer after {@code failure}, keeping any close failure as suppressed by it (see
     * {@link Closing#closeAfterFailure(org.apache.commons.lang3.function.FailableRunnable, Throwable)}), and returns
     * {@code failure} for the caller to throw: {@code throw this.closedAfter(new WriteResultNullException());}.
     *
     * @param failure The exception the caller is about to throw.
     * @param <T> The type of the exception, kept, so the caller throws the exact type.
     *
     * @return {@code failure}.
     */
    private <T extends RuntimeException> T closedAfter(final T failure) {
        Closing.closeAfterFailure(this::close, failure);
        return failure;
    }

    /**
     * Closes the output writer; {@code write} calls it, so a caller needs it only for a writer it never wrote with.
     *
     * @throws CloseException When closing fails, e.g. the file system reports a deferred write error when the file is
     * closed; that exception is the cause.
     */
    @Override
    public void close() {
        try {
            this.outputWriter.close();
        }
        catch (final Exception exception) {
            throw new CloseException(exception);
        }
    }

    /**
     * Creates calculate change results writers; a Spring bean, so each writer gets the helpers of the factory's own
     * Spring context.
     * <p>
     * Why a factory: the writer itself is not a bean, as each one belongs to one output, so Spring cannot give it its
     * helpers; a static lookup would find those of whichever context started last, which in a JVM with several
     * contexts, e.g. tests, may be the wrong one. The factory hands over its own context's helpers. Example:
     * {@code factory.create(Path.of("out.json")).write(results, locale)}.
     */
    @Component(Factory.QUALIFIER)
    public static final class Factory {
        /**
         * Spring qualifier.
         */
        public static final String QUALIFIER =
                "com.example.cashregister.core.output.CalculateChangeResultsWriter.Factory";
        /**
         * Opens the output file.
         */
        private final FilesWrapper filesWrapper;
        /**
         * Maps results to the document that is written.
         */
        private final OutputModelMapper outputModelMapper;
        /**
         * Writes the document as JSON.
         */
        private final ObjectMapper jsonObjectMapper;

        /**
         * Autowired constructor.
         *
         * @param filesWrapper See {@link FilesWrapper}.
         * @param outputModelMapper See {@link OutputModelMapper}.
         * @param jsonObjectMapper See {@link ObjectMapperConfig#jsonObjectMapper()}.
         */
        @Autowired
        private Factory(
                final FilesWrapper filesWrapper,
                final OutputModelMapper outputModelMapper,
                @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper) {
            this.filesWrapper = filesWrapper;
            this.outputModelMapper = outputModelMapper;
            this.jsonObjectMapper = jsonObjectMapper;
        }

        /**
         * Creates a calculate change results writer which writes to the provided writer.
         * <p>
         * Public so a front end that does not write files can use it, e.g. the REST demo application, which writes
         * the results to a {@link java.io.StringWriter} and sends its text as the response body:
         * {@code factory.create(stringWriter).write(results, locale)}.
         *
         * @param outputWriter The writer to use; closed by {@link CalculateChangeResultsWriter#write(Collection,
         * Locale)}.
         *
         * @return The writer.
         */
        public CalculateChangeResultsWriter create(final Writer outputWriter) {
            return new CalculateChangeResultsWriter(outputWriter, this);
        }

        /**
         * Creates a calculate change results writer which writes to the provided file, as UTF-8; e.g.
         * {@code create(Path.of("out.json"))}.
         *
         * @param outputFile The file to use; created or replaced.
         *
         * @return The writer.
         *
         * @throws FilesWrapper.NewBufferedWriterException When the file cannot be opened for writing.
         */
        public CalculateChangeResultsWriter create(final Path outputFile) {
            final Writer outputWriter = this.filesWrapper.newBufferedWriter(outputFile);
            return new CalculateChangeResultsWriter(outputWriter, this);
        }
    }

    /**
     * The JSON document the writer writes: the output locale's language tag, then one {@link ResultOutput} per
     * result. Example, abridged: {@code {"outputLocale" : "en-US", "results" : [ {"id" : "06a0cbf5-...", ...} ]}};
     * see the README's JSON output files section for a whole one.
     * <p>
     * Named for what it is, the whole document, so it is not mistaken for {@link ResultOutput}, the model of one
     * result inside it. Made by {@link OutputModelMapper#mapToResultsDocument(Collection, Locale)}, which formats the
     * amounts in the locale it names.
     *
     * @param outputLocale The language tag of the locale the amounts are written in, e.g. {@code fr-FR}, so a reader
     * knows how to read them back.
     * @param results One output per result, in the order of the results.
     */
    @JsonPropertyOrder({"outputLocale", "results"})
    public record ResultsDocument(String outputLocale, List<ResultOutput> results) {
        /**
         * Keeps an unmodifiable copy of the results, so a document, once made, cannot change.
         *
         * @param outputLocale See the record's Javadoc.
         * @param results See the record's Javadoc.
         */
        public ResultsDocument {
            results = List.copyOf(results);
        }
    }

    /**
     * Thrown by {@link #write(CalculateChangeResult, Locale)} when the result is {@code null}.
     */
    public static final class WriteResultNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultNullException() {
            super("result must not be null");
        }
    }

    /**
     * Thrown by {@link #write(Collection, Locale)} when the collection is {@code null}.
     */
    public static final class WriteResultCollectionNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultCollectionNullException() {
            super("resultCollection must not be null");
        }
    }

    /**
     * Thrown by {@link #write(Collection, Locale)} when the collection is empty.
     */
    public static final class WriteResultCollectionEmptyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultCollectionEmptyException() {
            super("resultCollection must not be empty");
        }
    }

    /**
     * Thrown by {@link #write(Collection, Locale)} when the collection contains {@code null}; checked first, as the
     * mapping would fail on it with a less clear exception.
     */
    public static final class WriteResultCollectionElementNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteResultCollectionElementNullException() {
            super("resultCollection must not contain null");
        }
    }

    /**
     * Thrown by {@link #write(Collection, Locale)} when the output locale is {@code null}.
     */
    public static final class WriteOutputLocaleNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteOutputLocaleNullException() {
            super("outputLocale must not be null");
        }
    }

    /**
     * Thrown by {@link #write(Collection, Locale)} when the JSON cannot be written, e.g. the disk is full.
     */
    public static final class WriteJsonException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteJsonException(final Throwable cause) {
            super("could not write results to outputWriter", cause);
        }
    }

    /**
     * Thrown by {@link #close()} when closing the output writer fails.
     */
    public static final class CloseException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CloseException(final Throwable cause) {
            super("exception during close", cause);
        }
    }
}
