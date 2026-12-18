package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.hamcrest.collection.ArrayMatching.hasItemInArray;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.StringContains.containsString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests that {@link PhysicalSetConfigParser#resultFromResource(Resource)} closes the resource's stream, whether the
 * JSON parses or not, and reports read and close failures as different exceptions.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalSetConfigParserStreamTests {
    /**
     * A valid physical set with one piece, the 1 cent coin.
     */
    private static final String VALID_JSON =
            "{\"currency\": \"USD\", \"pieces\": [{\"name\": \"penny\", \"unitValue\": 1}]}";

    @Autowired
    private PhysicalSetConfigParser parser;

    /**
     * A valid JSON stream parses successfully, and the parser closes the stream.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void resultFromResource_closesStream_test() throws IOException {
        final InputStream inputStream = this.spyStream(VALID_JSON);
        final Resource resource = new InputStreamResource(inputStream);
        final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
        final boolean successful = result.isLoaded();
        MatcherAssert.assertThat(successful, is(true));
        verify(inputStream).close();
    }

    /**
     * A stream that is not valid JSON does not parse, and the parser still closes the stream.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void resultFromResource_closesStreamOnParseFailure_test() throws IOException {
        final InputStream inputStream = this.spyStream("not json");
        final Resource resource = new InputStreamResource(inputStream);
        final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
        final boolean successful = result.isLoaded();
        MatcherAssert.assertThat(successful, is(false));
        verify(inputStream).close();
    }

    /**
     * A failure to read the JSON is reported as a {@link PhysicalSetConfigParser.FromResourceReadValueException}.
     */
    @Test
    public void resultFromResource_FromResourceReadValueException_test() {
        final InputStream inputStream = this.spyStream("not json");
        final Resource resource = new InputStreamResource(inputStream);
        final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
        final Throwable exception = result.getLoadException();
        MatcherAssert.assertThat(exception, instanceOf(PhysicalSetConfigParser.FromResourceReadValueException.class));
    }

    /**
     * A failure to close the stream, after a good read, is reported as a
     * {@link PhysicalSetConfigParser.FromResourceCloseException}.
     *
     * @throws IOException Not expected; the mocked close failure is reported in the result, not thrown.
     */
    @Test
    public void resultFromResource_FromResourceCloseException_test() throws IOException {
        final InputStream inputStream = this.spyStream(VALID_JSON);
        doThrow(new IOException("mock close failure")).when(inputStream).close();
        final Resource resource = new InputStreamResource(inputStream);
        final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
        final Throwable exception = result.getLoadException();
        MatcherAssert.assertThat(exception, instanceOf(PhysicalSetConfigParser.FromResourceCloseException.class));
    }

    /**
     * When both the read and the close fail, the read failure is reported, with the close failure kept as a
     * suppressed exception of its cause.
     *
     * @throws IOException Not expected; the mocked close failure is reported in the result, not thrown.
     */
    @Test
    public void resultFromResource_readAndCloseFailure_test() throws IOException {
        final InputStream inputStream = this.spyStream("not json");
        final IOException closeException = new IOException("mock close failure");
        doThrow(closeException).when(inputStream).close();
        final Resource resource = new InputStreamResource(inputStream);
        final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
        final Throwable exception = result.getLoadException();
        MatcherAssert.assertThat(exception, instanceOf(PhysicalSetConfigParser.FromResourceReadValueException.class));
        final Throwable[] suppressed = exception.getCause().getSuppressed();
        MatcherAssert.assertThat(suppressed, hasItemInArray(closeException));
    }

    /**
     * JSON that parses but leaves parts out is reported as a
     * {@link PhysicalSetConfigParser.FromResourceIncompleteException} that names every missing part, instead of a
     * {@link NullPointerException} from the data validation (for a {@code null} entry or an entry without a unit
     * value), a later {@link NullPointerException} while the physical sets are built (for an entry without a name), or
     * a failure without a reason (for no currency, or a {@code null} or empty list of entries, which counts as not
     * loaded, so the data validation is skipped).
     */
    @Test
    public void resultFromResource_FromResourceIncompleteException_test() {
        final Map<String, List<String>> missingPartsByJson = Map.of(
                "null", List.of("the JSON is null"),
                "{\"currency\": \"USD\", \"pieces\": null}", List.of("pieces is missing or empty"),
                "{\"currency\": \"USD\", \"pieces\": []}", List.of("pieces is missing or empty"),
                "{\"pieces\": [{\"name\": \"penny\", \"unitValue\": 1}]}", List.of("currency is missing"),
                "{\"currency\": \"USD\", \"pieces\": [null, {\"name\": \"penny\"}, {\"unitValue\": 5}]}",
                List.of("pieces[0] is null", "pieces[1] has no unitValue", "pieces[2] has no name"));
        missingPartsByJson.forEach((final String json, final List<String> missingParts) -> {
            final Resource resource = new InputStreamResource(this.spyStream(json));
            final PhysicalSetConfigParserResult result = this.parser.resultFromResource(resource);
            final Throwable exception = result.getLoadException();
            MatcherAssert.assertThat(json, exception, instanceOf(PhysicalSetConfigParser.FromResourceIncompleteException.class));
            MatcherAssert.assertThat(json, result.isLoaded(), is(false));
            for (final String missingPart : missingParts) {
                MatcherAssert.assertThat(json, exception.getMessage(), containsString(missingPart));
            }
        });
    }

    /**
     * A spy of a stream of the given text, so the test can check that it was closed.
     *
     * @param text The stream's content.
     *
     * @return The spied stream.
     */
    private InputStream spyStream(final String text) {
        final byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        return spy(new ByteArrayInputStream(bytes));
    }
}
