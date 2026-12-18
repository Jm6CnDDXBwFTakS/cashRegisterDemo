package com.example.cashregister.core.shared.io;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.Is.is;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link Closing}: the close always runs, after the body; a body failure is the one thrown, with a close failure
 * suppressed, unless both are the very same object; a close failure after a successful body is thrown itself.
 */
public class ClosingTests {
    /**
     * Records the order in which the body and the close ran.
     */
    private final List<String> events = new ArrayList<>();

    /**
     * When both succeed, the body's result is returned, and the close runs after the body.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void callThenClose_bothSucceed_resultReturnedAndClosedAfter_test() throws IOException {
        final String result = Closing.callThenClose(
                () -> {
                    this.events.add("body");
                    return "result";
                },
                () -> {
                    this.events.add("close");
                });
        MatcherAssert.assertThat(result, is("result"));
        MatcherAssert.assertThat(this.events, contains("body", "close"));
    }

    /**
     * When the body succeeds and the close fails, the close failure is thrown itself, as try-with-resources does.
     */
    @Test
    public void callThenClose_closeFails_closeFailureThrown_test() {
        final IOException closeFailure = new IOException("close failed");

        final IOException exception = assertThrows(IOException.class, () -> {
            Closing.callThenClose(
                    () -> {
                        return "result";
                    },
                    () -> {
                        throw closeFailure;
                    });
        });
        MatcherAssert.assertThat(exception, sameInstance(closeFailure));
    }

    /**
     * When the body fails, the close still runs, and the body's failure is thrown with nothing suppressed.
     */
    @Test
    public void callThenClose_bodyFails_closedAndBodyFailureThrown_test() {
        final IOException bodyFailure = new IOException("read failed");

        final IOException exception = assertThrows(IOException.class, () -> {
            Closing.callThenClose(
                    () -> {
                        throw bodyFailure;
                    },
                    () -> {
                        this.events.add("close");
                    });
        });
        MatcherAssert.assertThat(exception, sameInstance(bodyFailure));
        MatcherAssert.assertThat(exception.getSuppressed(), emptyArray());
        MatcherAssert.assertThat(this.events, contains("close"));
    }

    /**
     * When the body fails and the close throws a different {@link Error}, the body's failure is thrown with the
     * {@link Error} suppressed as it is.
     */
    @Test
    public void callThenClose_bodyFailsAndCloseThrowsError_errorSuppressed_test() {
        final IOException bodyFailure = new IOException("read failed");
        final MockError closeError = new MockError();

        final IOException exception = assertThrows(IOException.class, () -> {
            Closing.callThenClose(
                    () -> {
                        throw bodyFailure;
                    },
                    () -> {
                        throw closeError;
                    });
        });
        MatcherAssert.assertThat(exception, sameInstance(bodyFailure));
        MatcherAssert.assertThat(exception.getSuppressed(), arrayContaining(sameInstance(closeError)));
    }

    /**
     * When the body and the close throw the very same {@link Error} object, as when the JVM reuses an
     * {@code OutOfMemoryError} it built in advance, that error is thrown as it is; try-with-resources would throw an
     * {@link IllegalArgumentException} in its place.
     */
    @Test
    public void callThenClose_bodyAndCloseThrowSameError_errorThrownAsItIs_test() {
        final MockError sameError = new MockError();

        final MockError error = assertThrows(MockError.class, () -> {
            Closing.callThenClose(
                    () -> {
                        throw sameError;
                    },
                    () -> {
                        throw sameError;
                    });
        });
        MatcherAssert.assertThat(error, sameInstance(sameError));
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }

    /**
     * The form for a body that returns nothing runs the body, then the close.
     */
    @Test
    public void runThenClose_bothSucceed_closedAfter_test() {
        Closing.runThenClose(
                () -> {
                    this.events.add("body");
                },
                () -> {
                    this.events.add("close");
                });
        MatcherAssert.assertThat(this.events, contains("body", "close"));
    }

    /**
     * Thrown in place of a real {@link Error}, such as an {@code OutOfMemoryError}, which a test cannot cause safely.
     */
    private static final class MockError extends Error {
        private static final long serialVersionUID = 1L;
    }
}
