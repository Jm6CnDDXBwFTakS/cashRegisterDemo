package com.example.cashregister.app.repl;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.io.WriterWrapper;
import lombok.AccessLevel;
import lombok.Getter;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.io.InputStream;
import java.io.Writer;
import java.util.NoSuchElementException;
import java.util.Scanner;

/**
 * The REPL's console: reads the user's lines, writes prompts and messages, and turns {@code /exit} and the end of the
 * input into the signal that leaves the REPL.
 * <p>
 * Messages start with a prefix that tells their kind: {@code " I: "} for information, e.g.
 * {@code  I: currency set to EUR}, and {@code " E: "} for errors, e.g. {@code  E: not a currency code: XYZ}.
 */
@Component(ReplInputOutput.QUALIFIER)
class ReplInputOutput {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.ReplInputOutput";
    /**
     * The line that leaves the REPL and goes back to the Spring Shell prompt.
     */
    static final String EXIT_COMMAND = "/exit";
    /**
     * The start of an information line; see {@link #writeInfo(String)}.
     */
    private static final String INFO_PREFIX = " I: ";
    /**
     * The start of an error line; see {@link #writeError(String)}.
     */
    private static final String ERROR_PREFIX = " E: ";
    /**
     * See {@link WriterWrapper}.
     */
    private final WriterWrapper writerWrapper;
    /**
     * The {@link Scanner} for processing input; replaced by a fresh one after the input ends, see {@link #readLine()}.
     */
    private Scanner scanner;
    /**
     * The stream {@link #scanner} reads; a fresh scanner after the end of the input reads it too.
     */
    private final InputStream inputStream;
    /**
     * The {@link BufferedWriter} for processing output.
     */
    private final BufferedWriter outputWriter;
    // Lombok copies the @return tag of a field's Javadoc to the getter it generates.
    /**
     * How many lines {@link #readLine()} has read so far; {@link ReplRetry#runOnce(Runnable)} compares it before and
     * after a failed attempt, to tell whether the attempt read any input.
     *
     * @return How many lines have been read so far.
     */
    @Getter(AccessLevel.PACKAGE)
    private long linesRead = 0;

    /**
     * Autowired constructor. Package-private rather than private, as {@code ReplInputOutputTests} creates one
     * directly.
     *
     * @param writerWrapper See {@link WriterWrapper}.
     * @param scanner The {@link Scanner} for processing input; see {@link ReplIoConfig#scanner(InputStream)}.
     * @param inputStream The stream the scanner reads; see {@link ReplIoConfig#inputStream()}.
     * @param outputWriter The {@link BufferedWriter} for processing output; see
     * {@link ReplIoConfig#outputWriter(java.io.OutputStream)}.
     */
    @Autowired
    ReplInputOutput(
            final WriterWrapper writerWrapper,
            @Qualifier(ReplIoConfig.SCANNER_QUALIFIER) final Scanner scanner,
            @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER) final InputStream inputStream,
            @Qualifier(ReplIoConfig.OUTPUT_WRITER_QUALIFIER) final BufferedWriter outputWriter) {
        this.writerWrapper = writerWrapper;
        this.scanner = scanner;
        this.inputStream = inputStream;
        this.outputWriter = outputWriter;
    }

    /**
     * Reads a line.
     * <p>
     * The end of the input (Ctrl-D at a terminal, or the end of a test's in-memory input) is treated like
     * {@code /exit}:
     * {@link Scanner#nextLine()} throws {@link NoSuchElementException} there, and every later call would throw it
     * again, so the REPL could never read another line. Without this, the exception would end the {@code repl}
     * command with an error: {@link ReplRetry#runOnce(Runnable)} rethrows a failure of an attempt that read no input.
     * <p>
     * The scanner is then replaced by a fresh one over the same input (see
     * {@link ReplIoConfig#newScanner(InputStream)}). Why: a scanner remembers the end of its input for good, but a
     * terminal does not end; after Ctrl-D it goes on giving the lines typed next. Without the fresh scanner, entering
     * {@code repl} again after Ctrl-D would end the REPL at its first prompt, every time, although the README
     * ("Modules", {@code repl_demo_app}) says it can be entered again with its state intact, as after
     * {@code /exit}. (At the end of an input that does end, the fresh scanner just finds the end again. Piped input
     * never reaches the REPL: without a terminal, the shell reads no commands, see {@code ReplApplicationTests}.) The
     * old scanner is not closed, which would close the stream.
     *
     * @return The string that was read.
     *
     * @throws ReadLineEndOfInputException When there is no more input.
     * @throws CheckExitException When the line is {@code /exit}.
     * @see #checkExit(String)
     */
    String readLine() {
        final String line;
        try {
            line = this.scanner.nextLine();
        }
        catch (final NoSuchElementException _) {
            this.scanner = ReplIoConfig.newScanner(this.inputStream);
            throw new ReadLineEndOfInputException();
        }
        this.linesRead++;
        this.checkExit(line);
        return line;
    }

    /**
     * Writes the provided string to the output writer.
     *
     * @param str The string to write.
     *
     * @see WriterWrapper#write(Writer, String)
     * @see #outputWriter
     */
    void write(final String str) {
        this.writerWrapper.write(this.outputWriter, str);
    }

    /**
     * Writes the provided line to the output writer followed by a new line.
     *
     * @param line The line to write.
     *
     * @see WriterWrapper#writeLine(Writer, String)
     * @see #outputWriter
     */
    void writeLine(final String line) {
        this.writerWrapper.writeLine(this.outputWriter, line);
    }

    /**
     * Writes an information line: {@code " I: "}, then the message; e.g. {@code writeInfo("exited the REPL")} writes
     * {@code  I: exited the REPL}.
     *
     * @param message The message, without the prefix.
     */
    void writeInfo(final String message) {
        this.writeLine(INFO_PREFIX + message);
    }

    /**
     * Writes an error line: {@code " E: "}, then the message; e.g. {@code writeError("not a currency code: XYZ")}
     * writes {@code  E: not a currency code: XYZ}. Not flushed; see {@link ReplRetry#runOnce(Runnable)}, which writes a
     * whole error, several lines, and then flushes.
     *
     * @param message The message, without the prefix.
     */
    void writeError(final String message) {
        this.writeLine(ERROR_PREFIX + message);
    }

    /**
     * Writes a new line to the output writer.
     *
     * @see WriterWrapper#newLine(Writer)
     * @see #outputWriter
     */
    void newLine() {
        this.writerWrapper.newLine(this.outputWriter);
    }

    /**
     * Flushes the output writer, so text written so far shows before the REPL waits for input, e.g. a prompt.
     *
     * @see WriterWrapper#flush(Writer)
     * @see #outputWriter
     */
    void flush() {
        this.writerWrapper.flush(this.outputWriter);
    }

    /**
     * Leaves the REPL when the line is {@link #EXIT_COMMAND}, by throwing a {@link CheckExitException}.
     *
     * @param input The line read.
     *
     * @throws CheckExitException When the line is {@code /exit}; intentionally, to go back to the Spring Shell.
     */
    private void checkExit(final String input) {
        if (Strings.CS.equals(EXIT_COMMAND, input)) {
            throw new CheckExitException();
        }
    }

    /**
     * The base of the signals that leave the REPL and go back to the Spring Shell; not errors. Each place that leaves
     * has its own final subclass, named after its method ({@link ReadLineEndOfInputException},
     * {@link CheckExitException}), so a test can tell why the REPL ended, while {@link CompleteRepl#runUntilExit()}
     * catches this base class and handles both the same way.
     * <p>
     * Like every exception of the project it extends {@link CashRegisterExceptionBase}, although it reports no
     * failure; the REPL's retry lets it through before its general error handling (see
     * {@link ReplRetry#runOnce(Runnable)}), so it is never shown as an error.
     */
    abstract static class ExitInterruptExceptionBase extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception; for the subclasses.
         *
         * @param message What ended the REPL, e.g. {@code the input ended}.
         */
        ExitInterruptExceptionBase(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #readLine()} when the input has ended, e.g. Ctrl-D at a terminal.
     */
    static final class ReadLineEndOfInputException extends ExitInterruptExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception, with the message {@code the input ended}.
         */
        ReadLineEndOfInputException() {
            super("the input ended");
        }
    }

    /**
     * Thrown by {@link #checkExit(String)} when the user entered {@code /exit}.
     */
    static final class CheckExitException extends ExitInterruptExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception, with the message {@code the user entered /exit}.
         */
        CheckExitException() {
            super("the user entered /exit");
        }
    }
}
