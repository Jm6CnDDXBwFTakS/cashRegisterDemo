package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.function.IntConsumer;

/**
 * Checks the operating system's text encoding (the JVM's {@code native.encoding}), which the applications require to
 * be UTF-8.
 * <p>
 * Why: the applications read and write text that is not plain ASCII, e.g. currency symbols ({@code €}, {@code ¥}) and
 * the group separators some locales use (fr-FR groups digits with a narrow no-break space: {@code 1 234,56}). The
 * application itself always reads and writes UTF-8 (files, standard input and output), so a terminal that uses another
 * encoding would show, and send, garbled text. Java cannot change the terminal's encoding; it can only refuse to run in
 * one that does not match.
 * <p>
 * The concept: on Linux and macOS, the supported platforms, {@code native.encoding} is the character set of the
 * user's locale, i.e. of the {@code LC_ALL}, {@code LC_CTYPE} or {@code LANG} environment variable, and the terminal is
 * set up to match it. For example, {@code LANG=en_US.UTF-8} or {@code LANG=C.UTF-8} gives {@code UTF-8}, while
 * {@code LANG=C} gives {@code ANSI_X3.4-1968} on Linux and {@code US-ASCII} on macOS (both plain ASCII). With no locale
 * set at all, Linux gives plain ASCII, but the JDK on macOS gives {@code UTF-8}. The JVM reads it from the operating
 * system once, at startup; it is not meant to be set with {@code -D}.
 * <p>
 * Example, as the first statement of an application's {@code main} method:
 * <pre>{@code
 * NativeEncoding.requireUtf8OrExit();
 * }</pre>
 * {@link #requireUtf8OrExit()} is for {@code main} methods: it prints one line and exits, so the user sees the reason
 * rather than a stack trace. {@link #requireUtf8()} throws instead, for code that should not end the JVM.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NativeEncoding {
    /**
     * The name of the system property that holds the operating system's text encoding.
     */
    static final String NATIVE_ENCODING_PROPERTY = "native.encoding";
    /**
     * The exit status of {@link #requireUtf8OrExit()} when the encoding is not UTF-8: 1, the usual "general error"
     * status, so a script that starts the application can tell that it failed.
     */
    static final int EXIT_STATUS = 1;

    /**
     * Requires the operating system's text encoding to be UTF-8, as {@link #requireUtf8()} does, but for a
     * {@code main} method: if it is not, prints the reason as one line to the standard error stream and exits the JVM
     * with status {@value #EXIT_STATUS}.
     * <p>
     * Why not just throw: when Spring Boot's launcher starts the application ({@code java -jar}), it calls
     * {@code main} through reflection and wraps whatever it throws, so the user would see a stack trace with the reason
     * buried several lines down. Example of what is printed instead:
     * <pre>
     * Error: this application requires a UTF-8 locale, but the operating system's text encoding (native.encoding) is
     * US-ASCII; set one, e.g. LANG=C.UTF-8, and run it again
     * </pre>
     * (printed as one line).
     */
    public static void requireUtf8OrExit() {
        requireUtf8OrExit(System.getProperty(NATIVE_ENCODING_PROPERTY), System.err, System::exit);
    }

    /**
     * Implements {@link #requireUtf8OrExit()}, with the encoding name, the error stream, and the exit action passed
     * in. Package-private so the tests can pass stand-ins: exiting for real would end the test run itself.
     *
     * @param nativeEncoding The encoding name; see {@link #requireUtf8(String)}.
     * @param errorStream Where to print the reason, normally {@link System#err}.
     * @param exit What to call with the exit status, normally {@link System#exit(int)}. If it returns (as a test
     * stand-in does), so does this method.
     */
    static void requireUtf8OrExit(final String nativeEncoding, final PrintStream errorStream, final IntConsumer exit) {
        try {
            requireUtf8(nativeEncoding);
        }
        catch (final RequireUtf8Exception exception) {
            errorStream.println("Error: " + exception.getMessage());
            errorStream.flush();
            exit.accept(EXIT_STATUS);
        }
    }

    /**
     * Requires the operating system's text encoding, the system property {@code native.encoding}, to be UTF-8.
     *
     * @throws RequireUtf8Exception When it is not UTF-8.
     */
    public static void requireUtf8() {
        requireUtf8(System.getProperty(NATIVE_ENCODING_PROPERTY));
    }

    /**
     * Requires the given encoding name to name UTF-8; any of the charset's names counts, e.g. {@code UTF-8},
     * {@code utf8}. Package-private so the tests can try encodings this machine does not use.
     *
     * @param nativeEncoding The encoding name; may be {@code null} or not a known charset, which fail the check.
     *
     * @throws RequireUtf8Exception When {@code nativeEncoding} does not name UTF-8.
     */
    static void requireUtf8(final String nativeEncoding) {
        if (! isUtf8(nativeEncoding)) {
            throw new RequireUtf8Exception(nativeEncoding);
        }
    }

    /**
     * Whether {@code encodingName} names UTF-8, by any of its names, e.g. {@code UTF-8}, {@code utf8} or
     * {@code UTF8}: the name is looked up as a {@link Charset}, so its aliases count too, rather than compared as text.
     *
     * @param encodingName The encoding's name, e.g. the {@code native.encoding} system property; {@code null} when it
     * is not set.
     *
     * @return {@code true} if it names UTF-8; {@code false} if it names another charset, none this JVM knows, or is
     * {@code null}.
     */
    private static boolean isUtf8(final String encodingName) {
        if (encodingName == null) {
            return false;
        }
        try {
            final Charset charset = Charset.forName(encodingName);
            return charset.equals(StandardCharsets.UTF_8);
        }
        catch (final IllegalArgumentException _) {
            /* IllegalCharsetNameException or UnsupportedCharsetException: not a charset this JVM knows, so not UTF-8 */
            return false;
        }
    }

    /**
     * Thrown by {@link #requireUtf8(String)} when the encoding is not UTF-8; the message says how to set a UTF-8
     * locale.
     */
    public static final class RequireUtf8Exception extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        RequireUtf8Exception(final String nativeEncoding) {
            super(String.format(
                    "this application requires a UTF-8 locale, but the operating system's text encoding (%s) is %s;"
                            + " set one, e.g. LANG=C.UTF-8, and run it again",
                    NATIVE_ENCODING_PROPERTY,
                    nativeEncoding));
        }
    }
}
