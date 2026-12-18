package com.example.cashregister.app.repl;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.BufferedWriter;
import java.io.Console;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

/**
 * Spring beans for the REPL's input and output: the standard streams, the {@link Scanner} that reads the input, and
 * the {@link BufferedWriter} that writes the output; {@link ReplInputOutput} takes them.
 * <p>
 * Each bean has a name of its own, e.g. {@link #INPUT_STREAM_QUALIFIER}, and is injected by it with
 * {@link Qualifier}, so a test replaces one by declaring a {@code @Primary} bean with that {@code @Qualifier}, e.g. an
 * in-memory input stream. Both beans then match the qualifier (this one by its name, the test's by its
 * {@code @Qualifier}), and of two matches Spring injects the {@code @Primary} one, so no bean definition is
 * overridden:
 * <pre>{@code
 * @Bean
 * @Primary
 * @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
 * InputStream inputStream() {
 *     return new ByteArrayInputStream("EUR\n/exit\n".getBytes(StandardCharsets.UTF_8));
 * }
 * }</pre>
 * <p>
 * None of these beans is closed when the application stops: the streams are the JVM's standard streams, which the JVM
 * owns (closing {@link System#out} would, e.g., lose anything written while the application shuts down), and the
 * scanner and the writer would close them with themselves. For a {@code @Bean} method Spring by default calls a public
 * {@code close()} method, so each says what to call instead: nothing ({@code destroyMethod = ""}), or, for the writer,
 * {@code flush}.
 */
@Configuration
class ReplIoConfig {
    /**
     * Name of the {@link #inputStream()} bean.
     */
    static final String INPUT_STREAM_QUALIFIER = "com.example.cashregister.app.repl.ReplIoConfig.inputStream";
    /**
     * Name of the {@link #outputStream()} bean.
     */
    static final String OUTPUT_STREAM_QUALIFIER = "com.example.cashregister.app.repl.ReplIoConfig.outputStream";
    /**
     * Name of the {@link #scanner(InputStream)} bean.
     */
    static final String SCANNER_QUALIFIER = "com.example.cashregister.app.repl.ReplIoConfig.scanner";
    /**
     * Name of the {@link #outputWriter(OutputStream)} bean.
     */
    static final String OUTPUT_WRITER_QUALIFIER = "com.example.cashregister.app.repl.ReplIoConfig.outputWriter";

    /**
     * Creates the one instance; only Spring calls it.
     */
    ReplIoConfig() {
    }

    /**
     * The stream the REPL reads: the standard input; tests replace it with their own.
     *
     * @return {@link System#in}.
     */
    @Bean(name = INPUT_STREAM_QUALIFIER, destroyMethod = "")
    InputStream inputStream() {
        return System.in;
    }

    /**
     * The stream the REPL writes to: the standard output; tests replace it with an in-memory one.
     *
     * @return {@link System#out}.
     */
    @Bean(name = OUTPUT_STREAM_QUALIFIER, destroyMethod = "")
    OutputStream outputStream() {
        return System.out;
    }

    /**
     * The {@link Scanner} the REPL reads its lines with.
     * <p>
     * Why it must not be closed ({@code destroyMethod = ""}), beyond the stream it would close: {@link Scanner#close()}
     * of a scanner over a stream, e.g. {@link System#in} when it is not a terminal, or a test's stream, would hang the
     * application:
     * <ul>
     *     <li>While the REPL waits for input, the main thread is inside {@link Scanner#nextLine()}, holding the lock
     *     of the reader beneath the scanner.</li>
     *     <li>Control-C runs Spring's shutdown hook, whose {@link Scanner#close()} waits for that same lock, so it
     *     waits for the user to press Enter.</li>
     *     <li>The JVM in turn waits for the shutdown hook, so the application neither ends nor works: it reads at
     *     most one more line, and then the scanner is closed.</li>
     * </ul>
     * At a terminal closing would be harmless (the scanner reads the console's reader, whose {@code close()} does
     * nothing; see {@link #newScanner(InputStream, Console)}), but it is never needed.
     * <p>
     * The scanner always decodes UTF-8, by one of two routes (see {@link #newScanner(InputStream, Console)}). Off a
     * terminal, UTF-8 is named explicitly rather than taken from the JVM's default charset, which a
     * {@code -Dfile.encoding} option could change. At a terminal it reads the console's reader, whose charset follows
     * the operating system's text encoding ({@code native.encoding}), which the application checks at startup is UTF-8
     * (see {@link com.example.cashregister.core.shared.io.NativeEncoding}); the terminal is expected to match it.
     *
     * @param inputStream The input stream bean, e.g. {@link #inputStream()} or a test's stream.
     *
     * @return The scanner.
     */
    @Bean(name = SCANNER_QUALIFIER, destroyMethod = "")
    Scanner scanner(@Qualifier(INPUT_STREAM_QUALIFIER) final InputStream inputStream) {
        return newScanner(inputStream);
    }

    /**
     * The writer the REPL writes through.
     * <p>
     * {@code destroyMethod = "flush"}: when the application stops, Spring flushes the writer instead of closing it, so
     * output still in the buffer is written, but the standard output beneath it stays open.
     * <p>
     * The writer encodes as UTF-8, named explicitly for the reason given at {@link #scanner(InputStream)}.
     *
     * @param outputStream The output stream bean, e.g. {@link #outputStream()} or a test's in-memory stream.
     *
     * @return The writer.
     */
    @Bean(name = OUTPUT_WRITER_QUALIFIER, destroyMethod = "flush")
    BufferedWriter outputWriter(@Qualifier(OUTPUT_STREAM_QUALIFIER) final OutputStream outputStream) {
        final OutputStreamWriter outputStreamWriter = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8);
        return new BufferedWriter(outputStreamWriter);
    }

    /**
     * Creates a scanner that decodes the given stream as UTF-8 (see {@link #newScanner(InputStream, Console)} for
     * how); used for the bean, and by {@link ReplInputOutput} for a fresh scanner after the input ended (see
     * {@link ReplInputOutput#readLine()}). Such a scanner is not a bean, so Spring never closes it, as
     * {@link #scanner(InputStream)} requires.
     *
     * @param inputStream The stream to read; not closed by the scanner unless the scanner itself is closed.
     *
     * @return A new scanner.
     *
     * @see #newScanner(InputStream, Console)
     */
    static Scanner newScanner(final InputStream inputStream) {
        final Console console = System.console();
        return newScanner(inputStream, console);
    }

    /**
     * Creates a scanner for the given stream: when the stream is the standard input and that is a terminal, the
     * scanner reads the console's reader instead of the stream.
     * <p>
     * Why: Spring Shell's console shell reads its commands with {@link Console#readLine()}, which reads the terminal
     * through the console's own buffered reader, while a scanner over {@link System#in} reads it through another
     * buffer. Each buffer may take more than one line at a time, e.g. when several lines are pasted at once, so lines
     * meant for the REPL could reach the shell, and lines after {@code /exit} meant for the shell could stay in the
     * REPL's buffer. Reading the same reader as the shell keeps every line in one queue, in order.
     * <p>
     * Any other stream, e.g. a test's in-memory one, or the standard input when it is not a terminal, is read
     * directly, with UTF-8 named explicitly. Either way the input is decoded as UTF-8: the console's reader uses the
     * console's encoding, which follows the operating system's text encoding ({@code native.encoding}), and the
     * application checks at startup that this encoding is UTF-8; the terminal is expected to match it (see
     * {@link com.example.cashregister.core.shared.io.NativeEncoding}).
     *
     * @param inputStream The stream to read, e.g. {@link System#in}.
     * @param console The JVM's console, see {@link System#console()}; {@code null} when there is none.
     *
     * @return A new scanner.
     */
    static Scanner newScanner(final InputStream inputStream, final Console console) {
        final boolean isStandardInputTerminal = inputStream == System.in && console != null && console.isTerminal();
        if (isStandardInputTerminal) {
            final Reader consoleReader = console.reader();
            return new Scanner(consoleReader);
        }
        return new Scanner(inputStream, StandardCharsets.UTF_8);
    }
}
