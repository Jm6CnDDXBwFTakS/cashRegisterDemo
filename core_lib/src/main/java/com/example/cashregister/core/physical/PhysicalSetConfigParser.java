package com.example.cashregister.core.physical;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.Closing;
import com.example.cashregister.core.shared.io.StrictUtf8Reader;
import com.example.cashregister.core.shared.mappers.ObjectMapperConfig;
import com.example.cashregister.core.shared.resources.SpringResourceUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.text.TextStringBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.core.StreamReadFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.ObjectReader;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * Reads the physical currency set files, one JSON file per currency, e.g. {@code physical_sets/USD.json}, into
 * {@link PhysicalSetConfigParserResult}s, and validates them together; {@link PhysicalSetMap} builds itself from the
 * result at startup.
 * <p>
 * Why results rather than exceptions per file: a file that cannot be read or is incomplete is recorded in its result,
 * and {@link PhysicalSetConfigParserResultCollection#validateOnce()} then reports the problems of all files at once,
 * so one startup shows every broken file, not just the first.
 * <p>
 * Every exception this parser records is a {@link FromResourceException}: a load failure, i.e. a file that could not
 * be turned into a config at all. Data validation failures of a config that did load, e.g. a zero unit value, are
 * recorded by {@link PhysicalSetConfigParserResult}.
 */
@Component(PhysicalSetConfigParser.QUALIFIER)
final class PhysicalSetConfigParser {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.core.physical.PhysicalSetConfigParser";

    /**
     * See {@link ObjectMapperConfig#jsonObjectMapper()}.
     */
    private final ObjectMapper jsonObjectMapper;
    /**
     * See {@link SpringResourceUtils}.
     */
    private final SpringResourceUtils springResourceUtils;

    /**
     * Autowired constructor.
     *
     * @param jsonObjectMapper See {@link ObjectMapperConfig#jsonObjectMapper()}.
     * @param springResourceUtils See {@link SpringResourceUtils}.
     */
    @Autowired
    private PhysicalSetConfigParser(
            @Qualifier(ObjectMapperConfig.JSON_OBJECT_MAPPER_QUALIFIER) final ObjectMapper jsonObjectMapper,
            final SpringResourceUtils springResourceUtils) {
        this.jsonObjectMapper = jsonObjectMapper;
        this.springResourceUtils = springResourceUtils;
    }

    /**
     * Parses every resource that matches a location pattern, and validates the results together.
     *
     * @param locationPattern A Spring resource location pattern, e.g.
     * {@code /com/example/cashregister/core/physical/physical_sets/**}{@code /*.json}.
     *
     * @return The validated results, one per resource.
     *
     * @throws RuntimeException When the pattern is bad, e.g. {@code null}, or the resources cannot be listed: the
     * exception of {@link SpringResourceUtils#getSpringResources(String)}, which checks the pattern first.
     * @throws PhysicalSetConfigParserResultCollection.ValidateOnceCompoundException When any resource cannot be read,
     * is incomplete, or fails data validation, or two resources are for the same currency; it holds every such
     * failure, e.g. a {@code DuplicateCurrencyException} that names both files.
     */
    PhysicalSetConfigParserResultCollection parseResources(final String locationPattern) {
        final Resource[] resources = this.springResourceUtils.getSpringResources(locationPattern);
        return this.parseResources(resources);
    }

    /**
     * Parses the given resources, one result each, and validates the results together; see
     * {@link #parseResources(String)}.
     *
     * @param resources The resources to parse.
     *
     * @return The validated results, one per resource.
     */
    private PhysicalSetConfigParserResultCollection parseResources(final Resource[] resources) {
        final List<PhysicalSetConfigParserResult> parserResults = Arrays.stream(resources)
                .map(this::resultFromResource)
                .collect(Collectors.toUnmodifiableList())
                ;

        final PhysicalSetConfigParserResultCollection resultCollection =
                new PhysicalSetConfigParserResultCollection(parserResults);
        resultCollection.validateOnce();
        return resultCollection;
    }

    /**
     * Parses one physical set resource (one JSON file) into a parser result, and closes the resource's stream.
     * <p>
     * Failures are returned in the result rather than thrown, so that one bad file is reported together with the
     * others by {@link PhysicalSetConfigParserResultCollection#validateOnce()}.
     * <p>
     * Why close the stream here, and not let Jackson do it: by default Jackson closes the stream at the end of
     * {@code readValue} ({@link StreamReadFeature#AUTO_CLOSE_SOURCE}), and a failure to close it then comes out of
     * {@code readValue} wrapped in a {@code JacksonException}, so it looks like a failure to read the JSON. That
     * feature is turned off for this read, so the close by {@link Closing} is the only close, and the stream stays
     * closed whatever the mapper's own setting is.
     * <p>
     * How a read failure is told apart from a close failure: in Jackson 3, {@code readValue} throws only the unchecked
     * {@code JacksonException} (even I/O errors are wrapped, as {@code JacksonIOException}), so an
     * {@link IOException} here can only come from closing the stream. If both fail, {@link Closing} reports the read
     * failure, the more useful one, with the close failure suppressed.
     * <p>
     * The file is read as strict UTF-8, as every input file is (see {@link StrictUtf8Reader}); bytes that are not valid
     * UTF-8 fail the read.
     *
     * @param resource The resource to parse, e.g. {@code classpath:.../physical_sets/USD.json}.
     *
     * @return The parser result: the parsed {@link PhysicalSetConfig}, or the exception from opening, reading, or
     * closing the resource ({@link FromResourceGetInputStreamException}, {@link FromResourceReadValueException}, or
     * {@link FromResourceCloseException}), or for a config that parsed but is incomplete
     * ({@link FromResourceIncompleteException}; see {@link #missingParts(PhysicalSetConfig)}).
     */
    PhysicalSetConfigParserResult resultFromResource(final Resource resource) {
        final InputStream resourceStream;
        try {
            resourceStream = resource.getInputStream();
        }
        catch (final Exception exception) {
            return loadFailure(
                    resource,
                    "Could not create input stream from the resource",
                    FromResourceGetInputStreamException::new,
                    exception);
        }

        final PhysicalSetConfig physicalSetConfig;
        /* Closing, not try-with-resources, which can let a self-suppression error replace a failure; see Closing */
        try {
            physicalSetConfig = Closing.callThenClose(
                    () -> {
                        final ObjectReader reader = this.jsonObjectMapper
                                .readerFor(PhysicalSetConfig.class)
                                .without(StreamReadFeature.AUTO_CLOSE_SOURCE);
                        final PhysicalSetConfig config = reader.readValue(new StrictUtf8Reader(resourceStream));
                        return config;
                    },
                    resourceStream::close);
        }
        catch (final IOException exception) {
            return loadFailure(
                    resource,
                    "Closing the input stream of the resource failed",
                    FromResourceCloseException::new,
                    exception);
        }
        catch (final Exception exception) {
            return loadFailure(
                    resource,
                    "Reading via `ObjectMapper.readValue` failed",
                    FromResourceReadValueException::new,
                    exception);
        }

        final List<String> missingParts = missingParts(physicalSetConfig);
        if (! missingParts.isEmpty()) {
            return loadFailure(
                    resource,
                    "The physical set config is incomplete: " + String.join("; ", missingParts),
                    FromResourceIncompleteException::new,
                    null);
        }

        final PhysicalSetConfigParserResult result =
                PhysicalSetConfigParserResult.fromPhysicalSetConfig(physicalSetConfig, resource.getDescription());
        return result;
    }

    /**
     * Makes the result of a resource that could not be loaded, with a message that names the resource first, e.g.
     * <pre>
     * Resource: class path resource [.../physical_sets/USD.json]
     * Reading via `ObjectMapper.readValue` failed
     * </pre>
     *
     * @param resource The resource.
     * @param headline What failed, the message's second line.
     * @param exception Makes the exception from the message and the cause, e.g.
     * {@code FromResourceReadValueException::new}.
     * @param cause The cause; {@code null} when there is none, e.g. for an incomplete config.
     *
     * @return The result, holding the exception as its load exception.
     */
    private static PhysicalSetConfigParserResult loadFailure(
            final Resource resource,
            final String headline,
            final BiFunction<String, Throwable, FromResourceException> exception,
            final Throwable cause) {
        final String message = new TextStringBuilder()
                .append("Resource: ")
                .appendln(resource)
                .appendln(headline)
                .get();
        final FromResourceException loadException = exception.apply(message, cause);
        return PhysicalSetConfigParserResult.fromLoadException(loadException);
    }

    /**
     * Lists what a parsed physical set config lacks, so that it is reported, with the resource's name, together with
     * the problems of the other files, instead of failing later.
     * <p>
     * Why: JSON that parses can still leave parts out. A JSON {@code null} file gives no config at all, and a missing
     * property is left {@code null}, or an empty list for {@code "pieces"} (Lombok's {@code @NonNull} checks only the
     * values Jackson does set). Without this, a {@code null} entry, or an entry without {@code "unitValue"}, would
     * make the data validation throw a bare {@link NullPointerException} at startup; an entry without {@code "name"}
     * would pass validation and fail later, while the physical sets are built; and a file without {@code "currency"},
     * or with {@code "pieces": null} or no entries, would be counted as failed without any reason given, since such a
     * result is not loaded and its data is not validated.
     * <p>
     * Example: {@code {"currency": "USD", "pieces": [null, {"name": "penny"}]}} lacks
     * {@code pieces[0]} and the {@code unitValue} of {@code pieces[1]}.
     *
     * @param physicalSetConfig The parsed config; {@code null} for a JSON {@code null}.
     *
     * @return What is missing, one description per part; empty when the config is complete.
     */
    private static List<String> missingParts(final PhysicalSetConfig physicalSetConfig) {
        final List<String> missingParts = new ArrayList<>();
        if (physicalSetConfig == null) {
            missingParts.add("the JSON is null, not an object");
            return missingParts;
        }
        if (physicalSetConfig.getCurrency() == null) {
            missingParts.add("currency is missing");
        }
        final List<UnitValueAndName> pieces = physicalSetConfig.getPieces();
        if (pieces == null || pieces.isEmpty()) {
            missingParts.add("pieces is missing or empty");
            return missingParts;
        }
        for (int index = 0; index < pieces.size(); index++) {
            final UnitValueAndName unitValueAndName = pieces.get(index);
            final String entry = "pieces[" + index + "]";
            if (unitValueAndName == null) {
                missingParts.add(entry + " is null");
                continue;
            }
            if (unitValueAndName.getUnitValue() == null) {
                missingParts.add(entry + " has no unitValue");
            }
            if (StringUtils.isBlank(unitValueAndName.getName())) {
                missingParts.add(entry + " has no name");
            }
        }
        return missingParts;
    }

    /**
     * The base of the load failures {@link #resultFromResource(Resource)} records: a resource that could not be turned
     * into a physical set config at all, as opposed to the data validation failures of a config that did load (see
     * {@link PhysicalSetConfigParserResult}). A failure of the configuration the application ships with, so not
     * invalid input. The message names the resource.
     */
    abstract static class FromResourceException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        private FromResourceException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Recorded by {@link #resultFromResource(Resource)} when the resource's stream cannot be opened. The cause is the
     * resource's exception.
     */
    static final class FromResourceGetInputStreamException extends FromResourceException {
        private static final long serialVersionUID = 1L;

        private FromResourceGetInputStreamException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Recorded by {@link #resultFromResource(Resource)} when the resource was read but closing its stream failed. The
     * cause is the close's {@link IOException}.
     */
    static final class FromResourceCloseException extends FromResourceException {
        private static final long serialVersionUID = 1L;

        private FromResourceCloseException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Recorded by {@link #resultFromResource(Resource)} when the resource's JSON cannot be read as a physical set
     * config, e.g. it is not JSON, it has an unknown property, or a negative unit value. The cause is Jackson's
     * exception.
     */
    static final class FromResourceReadValueException extends FromResourceException {
        private static final long serialVersionUID = 1L;

        private FromResourceReadValueException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Recorded by {@link #resultFromResource(Resource)} when the resource's JSON leaves parts of the config out, e.g.
     * an entry without a unit value; see {@link #missingParts(PhysicalSetConfig)}. The message lists every missing
     * part; there is no cause, so the cause is always {@code null}.
     */
    static final class FromResourceIncompleteException extends FromResourceException {
        private static final long serialVersionUID = 1L;

        private FromResourceIncompleteException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }
}
