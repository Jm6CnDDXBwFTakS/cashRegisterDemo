package com.example.cashregister.app.repl;

import com.example.cashregister.core.shared.io.WriterWrapper;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.io.BufferedWriter;
import java.io.ByteArrayInputStream;
import java.io.Console;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.Scanner;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link ReplInputOutput#readLine()} at the end of the input, and of
 * {@link ReplIoConfig#newScanner(InputStream, Console)}, which reads the console's reader when the stream is the
 * standard input and that is a terminal, and the stream itself otherwise. No Spring context is needed, since reading
 * uses neither the writer wrapper nor the output writer, which are mocks here.
 */
public class ReplInputOutputTests {
    /**
     * After the input ends once, as Ctrl-D at a terminal does, lines typed next are read again: the first call reports
     * the end, the next one reads {@code USD}. A scanner remembers the end for good, so without replacing the
     * scanner, the second call would report the end too, and entering {@code repl} again after Ctrl-D would end the
     * REPL at its first prompt.
     */
    @Test
    public void readLine_afterEndOfInput_readsNextLine_test() {
        final InputStream terminal = new EndOnceInputStream("USD\n");
        final ReplInputOutput replInputOutput = new ReplInputOutput(
                Mockito.mock(WriterWrapper.class),
                ReplIoConfig.newScanner(terminal),
                terminal,
                Mockito.mock(BufferedWriter.class));

        assertThrows(ReplInputOutput.ReadLineEndOfInputException.class, () -> {
            replInputOutput.readLine();
        });
        MatcherAssert.assertThat(replInputOutput.readLine(), equalTo("USD"));
        MatcherAssert.assertThat(replInputOutput.getLinesRead(), equalTo(1L));
    }

    /**
     * On a terminal, the scanner for the standard input reads the console's reader, the one Spring Shell reads its
     * commands from, so both take lines from one queue: here the console's reader gives {@code console line} while the
     * standard input would give something else. A mock console stands in for the terminal, since the test JVM has
     * none.
     */
    @Test
    public void newScanner_standardInputTerminal_readsConsoleReader_test() {
        final Console console = Mockito.mock(Console.class);
        Mockito.when(console.isTerminal()).thenReturn(true);
        Mockito.when(console.reader()).thenReturn(new StringReader("console line\n"));
        final Scanner scanner = ReplIoConfig.newScanner(System.in, console);
        MatcherAssert.assertThat(scanner.nextLine(), equalTo("console line"));
    }

    /**
     * Without a terminal, or for any stream other than the standard input, the scanner reads the stream itself: the
     * console's reader, which would give {@code console line}, is not used.
     * <p>
     * Each case changes one condition only. For the no-terminal and no-console cases the stream must be the standard
     * input itself, or the first condition alone would decide, so {@link System#in} is replaced for the test by a
     * stream of {@code stream line}, and put back after.
     */
    @Test
    public void newScanner_notStandardInputTerminal_readsStream_test() {
        final Console console = Mockito.mock(Console.class);
        Mockito
                .when(console.reader())
                .thenReturn(new StringReader("console line\n"))
                ;

        Mockito
                .when(console.isTerminal())
                .thenReturn(true)
                ;
        final InputStream otherStream = new ByteArrayInputStream("stream line\n".getBytes(StandardCharsets.UTF_8));
        final Scanner otherStreamScanner = ReplIoConfig.newScanner(otherStream, console);
        MatcherAssert.assertThat(otherStreamScanner.nextLine(), equalTo("stream line"));

        final InputStream originalIn = System.in;
        try {
            System.setIn(new ByteArrayInputStream("stream line\n".getBytes(StandardCharsets.UTF_8)));
            Mockito
                    .when(console.isTerminal())
                    .thenReturn(false)
                    ;
            final Scanner notTerminalScanner = ReplIoConfig.newScanner(System.in, console);
            MatcherAssert.assertThat(notTerminalScanner.nextLine(), equalTo("stream line"));

            System.setIn(new ByteArrayInputStream("stream line\n".getBytes(StandardCharsets.UTF_8)));
            final Scanner noConsoleScanner = ReplIoConfig.newScanner(System.in, null);
            MatcherAssert.assertThat(noConsoleScanner.nextLine(), equalTo("stream line"));
        }
        finally {
            System.setIn(originalIn);
        }
        Mockito
                .verify(console, Mockito.never())
                .reader()
                ;
    }

    /**
     * Acts like a terminal on which Ctrl-D is pressed once before anything else: the first read finds the end of the
     * input, and later reads give the given text, then the end again.
     */
    private static final class EndOnceInputStream extends InputStream {
        /**
         * The text after the first end, as UTF-8 bytes.
         */
        private final byte[] bytes;
        /**
         * Whether the first end was given yet.
         */
        private boolean endGiven = false;
        /**
         * The next byte of {@link #bytes} to give.
         */
        private int position = 0;

        /**
         * Creates the stream.
         *
         * @param text The text after the first end.
         */
        private EndOnceInputStream(final String text) {
            this.bytes = text.getBytes(StandardCharsets.UTF_8);
        }

        /**
         * Gives the end once, then the text's bytes, then the end again.
         *
         * @return The next byte, 0 to 255, or -1 for the end. A byte is widened with {@code & 0xFF}, as
         * {@link InputStream#read()} requires: a Java {@code byte} is signed, so e.g. the first byte of {@code €} would
         * otherwise be negative, and a negative value other than -1 is not a byte.
         */
        @Override
        public int read() {
            if (! this.endGiven) {
                this.endGiven = true;
                return -1;
            }
            if (this.position < this.bytes.length) {
                final int value = this.bytes[this.position] & 0xFF;
                this.position++;
                return value;
            }
            return -1;
        }
    }
}
