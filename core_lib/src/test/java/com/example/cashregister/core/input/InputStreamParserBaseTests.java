package com.example.cashregister.core.input;

import com.example.cashregister.core.config.CashRegisterProperties;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;

/**
 * Tests {@link InputStreamParserBase#limit(InputStream)} when reading the byte limit setting fails, and closing the
 * stream may fail after it, in ways a real setting or stream cannot easily cause: an {@link Error} from the setting,
 * or a close that throws an unchecked exception or an {@link Error}. The setting is a Mockito mock
 * set into a minimal parser, so no Spring context is needed; the failures through a real bad setting are tested in
 * {@link JsonInputParserTests}.
 */
public class InputStreamParserBaseTests {
    /**
     * The parser under test; its {@code cashRegisterProperties} field is set to {@link #cashRegisterProperties}.
     */
    private final StubStreamParser parser = new StubStreamParser();

    /**
     * Replaces the settings, so a test can make reading the byte limit fail.
     */
    private final CashRegisterProperties cashRegisterProperties = mock(CashRegisterProperties.class);

    /**
     * Sets the mock settings into the parser, as Spring would set the real ones.
     */
    @BeforeEach
    public void before() {
        ReflectionTestUtils.setField(this.parser, "cashRegisterProperties", this.cashRegisterProperties);
    }

    /**
     * An {@link Error} while reading the setting still closes the stream, as an exception does, and the error reaches
     * the caller as it is.
     *
     * @throws IOException Not expected; the test fails if it is thrown (only the verifying of {@code close()}
     *         declares it).
     */
    @Test
    public void limit_settingThrowsError_streamClosedAndErrorThrown_test() throws IOException {
        final MockError settingError = new MockError();
        doThrow(settingError)
                .when(this.cashRegisterProperties)
                .getMaxInputBytes()
                ;
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));

        final MockError error = assertThrows(MockError.class, () -> {
            this.parser.limit(inputStream);
        });
        MatcherAssert.assertThat(error, sameInstance(settingError));
        verify(inputStream).close();
    }

    /**
     * An unchecked exception from closing the stream is suppressed by the setting's failure, as an {@link IOException}
     * is, rather than replacing the setting's failure.
     *
     * @throws IOException Not expected from the setup; the stream's close is made to throw an unchecked exception.
     */
    @Test
    public void limit_settingFailsAndCloseThrowsUnchecked_closeFailureSuppressed_test() throws IOException {
        final MockSettingException settingException = new MockSettingException();
        doThrow(settingException)
                .when(this.cashRegisterProperties)
                .getMaxInputBytes()
                ;
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));
        final UncheckedIOException closeFailure = new UncheckedIOException(new IOException("close failed"));
        doThrow(closeFailure)
                .when(inputStream)
                .close()
                ;

        final MockSettingException exception = assertThrows(MockSettingException.class, () -> {
            this.parser.limit(inputStream);
        });
        MatcherAssert.assertThat(exception, sameInstance(settingException));
        MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeFailure)));
    }

    /**
     * An {@link Error} from closing the stream, a different object from the setting's failure, is suppressed by that
     * failure, rather than escaping the close and replacing the setting's failure.
     *
     * @throws IOException Not expected from the setup; the stream's close is made to throw an error.
     */
    @Test
    public void limit_settingFailsAndCloseThrowsError_errorSuppressed_test() throws IOException {
        final MockSettingException settingException = new MockSettingException();
        doThrow(settingException)
                .when(this.cashRegisterProperties)
                .getMaxInputBytes()
                ;
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));
        final MockError closeError = new MockError();
        doThrow(closeError)
                .when(inputStream)
                .close()
                ;

        final MockSettingException exception = assertThrows(MockSettingException.class, () -> {
            this.parser.limit(inputStream);
        });
        MatcherAssert.assertThat(exception, sameInstance(settingException));
        MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeError)));
    }

    /**
     * When reading the setting and closing the stream fail with the very same {@link Error} object, as when the JVM
     * reuses an {@code OutOfMemoryError} it built in advance, that error is thrown as it is, not replaced by the
     * {@link IllegalArgumentException} that asking it to suppress itself would throw.
     *
     * @throws IOException Not expected from the setup; the stream's close is made to throw an error.
     */
    @Test
    public void limit_settingAndCloseThrowSameError_errorThrownAsItIs_test() throws IOException {
        final MockError sameError = new MockError();
        doThrow(sameError)
                .when(this.cashRegisterProperties)
                .getMaxInputBytes()
                ;
        final InputStream inputStream = spy(new ByteArrayInputStream(new byte[0]));
        doThrow(sameError)
                .when(inputStream)
                .close()
                ;

        final MockError error = assertThrows(MockError.class, () -> {
            this.parser.limit(inputStream);
        });
        MatcherAssert.assertThat(error, sameInstance(sameError));
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }

    /**
     * The smallest concrete stream parser, so {@link InputStreamParserBase#limit(InputStream)} can be called; it
     * never parses anything.
     */
    private static final class StubStreamParser extends InputStreamParserBase {
        @Override
        protected List<CalculateChangeArgs> parseImpl(final InputStream input) {
            return List.of();
        }
    }

    /**
     * Thrown in place of a real {@link Error}, such as an {@code OutOfMemoryError}, which a test cannot cause safely.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }

    /**
     * Thrown by the mock settings in place of a real failure to read the byte limit.
     */
    private static final class MockSettingException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
