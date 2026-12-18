package com.example.cashregister.core.shared.io;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link NativeEncoding}. Plain unit tests: the class has only static methods, so no Spring context is
 * needed.
 */
public class NativeEncodingTests {
    /**
     * This machine's own encoding passes the check. The build, like the applications, requires a UTF-8 locale, so a
     * failure here means the machine running the build is not set up for the project.
     */
    @Test
    public void requireUtf8_thisMachine_test() {
        assertDoesNotThrow(() -> {
            NativeEncoding.requireUtf8();
        });
    }

    /**
     * Any name of the UTF-8 charset passes, whatever its case or spelling.
     *
     * @param nativeEncoding A name of UTF-8.
     */
    @ParameterizedTest
    @ValueSource(strings = {"UTF-8", "utf-8", "UTF8", "utf8"})
    public void requireUtf8_utf8Names_test(final String nativeEncoding) {
        assertDoesNotThrow(() -> {
            NativeEncoding.requireUtf8(nativeEncoding);
        });
    }

    /**
     * Anything that does not name UTF-8 fails: other charsets, such as the ASCII that {@code LANG=C} gives on Linux or
     * Latin-1; names that are not charsets at all, or are not legal charset names; and no value.
     *
     * @param nativeEncoding A value that does not name UTF-8.
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ANSI_X3.4-1968", "ISO-8859-1", "UTF-16", "no-such-charset", "not a charset name"})
    public void requireUtf8_notUtf8_RequireUtf8Exception_test(final String nativeEncoding) {
        assertThrows(NativeEncoding.RequireUtf8Exception.class, () -> {
            NativeEncoding.requireUtf8(nativeEncoding);
        });
    }

    /**
     * The exception's message names the encoding found and says how to fix it, since it is what the user sees when an
     * application refuses to start.
     */
    @Test
    public void requireUtf8_RequireUtf8Exception_message_test() {
        final NativeEncoding.RequireUtf8Exception exception = assertThrows(
                NativeEncoding.RequireUtf8Exception.class,
                () -> {
                    NativeEncoding.requireUtf8("ANSI_X3.4-1968");
                });
        MatcherAssert.assertThat(exception.getMessage(), containsString("native.encoding"));
        MatcherAssert.assertThat(exception.getMessage(), containsString("ANSI_X3.4-1968"));
        MatcherAssert.assertThat(exception.getMessage(), containsString("LANG=C.UTF-8"));
    }

    /**
     * This machine's own encoding passes, so {@code requireUtf8OrExit()} returns without printing or exiting.
     * <p>
     * {@code requireUtf8()} is checked first, so on a machine whose encoding is not UTF-8 (e.g. under {@code LANG=C})
     * the test fails with the reason, instead of {@code requireUtf8OrExit()} calling the real {@code System.exit(1)},
     * which would end the test JVM: Gradle would report a crashed test executor, and the remaining tests of that JVM
     * would not run.
     */
    @Test
    public void requireUtf8OrExit_thisMachine_test() {
        NativeEncoding.requireUtf8();
        assertDoesNotThrow(() -> {
            NativeEncoding.requireUtf8OrExit();
        });
    }

    /**
     * With UTF-8, nothing is printed and the exit action is not called.
     */
    @Test
    public void requireUtf8OrExit_utf8_test() {
        final ByteArrayOutputStream errorBytes = new ByteArrayOutputStream();
        final List<Integer> exitStatuses = new ArrayList<>();

        NativeEncoding.requireUtf8OrExit(
                "UTF-8",
                new PrintStream(errorBytes, true, StandardCharsets.UTF_8),
                (final int status) -> {
                    exitStatuses.add(status);
                });

        MatcherAssert.assertThat(errorBytes.toString(StandardCharsets.UTF_8), equalTo(""));
        MatcherAssert.assertThat(exitStatuses, empty());
    }

    /**
     * Without UTF-8, the reason is printed as one line, the exception's message after {@code "Error: "} and with no
     * stack trace, and the exit action is called once, with status 1.
     */
    @Test
    public void requireUtf8OrExit_notUtf8_printsAndExits_test() {
        final ByteArrayOutputStream errorBytes = new ByteArrayOutputStream();
        final List<Integer> exitStatuses = new ArrayList<>();

        NativeEncoding.requireUtf8OrExit(
                "US-ASCII",
                new PrintStream(errorBytes, true, StandardCharsets.UTF_8),
                (final int status) -> {
                    exitStatuses.add(status);
                });

        final String expected = "Error: " + new NativeEncoding.RequireUtf8Exception("US-ASCII").getMessage()
                + System.lineSeparator();
        MatcherAssert.assertThat(errorBytes.toString(StandardCharsets.UTF_8), equalTo(expected));
        MatcherAssert.assertThat(exitStatuses, contains(1));
    }
}
