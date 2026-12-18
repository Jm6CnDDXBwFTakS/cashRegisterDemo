package com.example.cashregister.core.shared.io;

import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import org.springframework.stereotype.Component;

import java.io.Writer;

/**
 * Wraps the {@link Writer} methods the project calls through it, so each failure becomes a project exception that
 * names the call, and a test can make a call fail with a mock or spy.
 * <p>
 * A Spring component and final, for the reasons given on {@link FilesWrapper}.
 */
@Component(WriterWrapper.QUALIFIER)
public final class WriterWrapper {
    /**
     * Spring qualifier.
     */
    public static final String QUALIFIER = "com.example.cashregister.core.shared.io.WriterWrapper";

    /**
     * Creates the one instance; only Spring calls it.
     */
    private WriterWrapper() {
    }

    /**
     * Direct wrapper for {@link Writer#write(String)}.
     *
     * @param writer The writer.
     * @param text Per {@link Writer#write(String)}.
     *
     * @throws WriteException When {@link Writer#write(String)} fails; that exception is the cause.
     */
    public void write(final Writer writer, final String text) {
        try {
            writer.write(text);
        }
        catch (final Exception exception) {
            throw new WriteException(exception);
        }
    }

    /**
     * Writes a text, then a new line to the writer.
     * <p>
     * Its failures are those of the two calls, not wrapped again: each already names what failed, so a further
     * wrapper would only add a level to the cause chain.
     *
     * @param writer The writer.
     * @param text The text to write.
     *
     * @throws WriteException When writing the text fails.
     * @throws NewLineException When writing the new line fails.
     */
    public void writeLine(final Writer writer, final String text) {
        this.write(writer, text);
        this.newLine(writer);
    }

    /**
     * Writes a new line to the writer: {@link System#lineSeparator()}.
     *
     * @param writer The writer.
     *
     * @throws NewLineException When {@link Writer#write(String)} fails; that exception is the cause.
     */
    public void newLine(final Writer writer) {
        try {
            writer.write(System.lineSeparator());
        }
        catch (final Exception exception) {
            throw new NewLineException(exception);
        }
    }

    /**
     * Direct wrapper for {@link Writer#flush()}.
     *
     * @param writer The writer.
     *
     * @throws FlushException When {@link Writer#flush()} fails; that exception is the cause.
     */
    public void flush(final Writer writer) {
        try {
            writer.flush();
        }
        catch (final Exception exception) {
            throw new FlushException(exception);
        }
    }

    /**
     * Thrown by {@link #write(Writer, String)}, so also by {@link #writeLine(Writer, String)}, when the writer fails.
     */
    public static final class WriteException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        WriteException(final Throwable cause) {
            super("could not write string", cause);
        }
    }

    /**
     * Thrown by {@link #newLine(Writer)}, so also by {@link #writeLine(Writer, String)}, when the writer fails.
     */
    public static final class NewLineException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        NewLineException(final Throwable cause) {
            super("could not write new line", cause);
        }
    }

    /**
     * Thrown by {@link #flush(Writer)} when the writer fails.
     */
    public static final class FlushException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        FlushException(final Throwable cause) {
            super("could not flush", cause);
        }
    }
}
