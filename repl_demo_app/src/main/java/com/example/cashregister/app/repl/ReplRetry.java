package com.example.cashregister.app.repl;

import com.example.cashregister.core.shared.exceptions.CompoundExceptionBase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/**
 * Runs one step of the REPL, e.g. a prompt's {@link PromptBase#ask()}, and when it fails, reports the error on the
 * console instead of ending the REPL; {@link CompleteRepl} runs every step through it.
 * <p>
 * Why: each prompt turns what the user typed into a value, and a typo (e.g. {@code XYZ} as a currency code) throws.
 * Reporting it and asking again keeps the user in the REPL, instead of the exception ending the whole {@code repl}
 * command. Example:
 * <pre>
 * Enter currency code [current: USD] -&gt; XYZ
 *  E: not a currency code: XYZ
 *  E:   The input currency code: "XYZ" is not a valid ISO 4217 code
 * Enter currency code [current: USD] -&gt;
 * </pre>
 * Two exceptions are not reported but passed on:
 * <ul>
 *     <li>{@link ReplInputOutput.ExitInterruptExceptionBase}, which is how {@code /exit} and the end of the input
 *     leave the REPL.</li>
 *     <li>A failure in an attempt that read no input: running it again would fail the same way, forever.</li>
 * </ul>
 */
@Component(ReplRetry.QUALIFIER)
final class ReplRetry {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.ReplRetry";
    /**
     * The console the errors are written to, and whose line count tells whether an attempt read input.
     */
    private final ReplInputOutput replInputOutput;

    /**
     * Autowired constructor.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     */
    @Autowired
    private ReplRetry(final ReplInputOutput replInputOutput) {
        this.replInputOutput = replInputOutput;
    }

    /**
     * Runs the attempt until it succeeds, reporting each failure; see {@link #runOnce(Runnable)}. For a prompt, e.g.
     * {@code replRetry.runUntilSucceeded(currencyPrompt::ask)} asks for the currency until a valid one is entered.
     *
     * @param attempt One attempt at the step.
     *
     * @throws ReplInputOutput.ExitInterruptExceptionBase When the user enters {@code /exit}, or the input ends.
     * @throws RuntimeException When an attempt fails without reading any input.
     */
    void runUntilSucceeded(final Runnable attempt) {
        boolean succeeded;
        do {
            succeeded = this.runOnce(attempt);
        } while (! succeeded);
    }

    /**
     * Runs the attempt once; if it fails after reading input, reports the error and returns {@code false}, so the
     * caller can run it again.
     *
     * @param attempt One attempt at the step.
     *
     * @return {@code true} when the attempt succeeded; {@code false} when it failed and the error was reported.
     *
     * @throws ReplInputOutput.ExitInterruptExceptionBase When the user enters {@code /exit}, or the input ends.
     * @throws RuntimeException When the attempt fails without reading any input.
     */
    boolean runOnce(final Runnable attempt) {
        final long linesReadBefore = this.replInputOutput.getLinesRead();
        try {
            attempt.run();
            return true;
        }
        catch (final ReplInputOutput.ExitInterruptExceptionBase exception) {
            throw exception;
        }
        catch (final RuntimeException exception) {
            final boolean readInput = this.replInputOutput.getLinesRead() > linesReadBefore;
            if (! readInput) {
                throw exception;
            }
            this.writeError(exception);
            return false;
        }
    }

    /**
     * Writes the message of a failed attempt as {@code " E: "} lines: the exception, then its causes, each indented
     * one level more than the exception it caused, then flushes them.
     * <p>
     * Why the causes: the useful reason is often several levels down. E.g. for an owed value more than the tendered
     * value, the REPL gets "calculate change result was unsuccessful", caused by a {@link CompoundExceptionBase} of the
     * result's exceptions, one of which is "calculate change args are invalid", caused by another
     * {@link CompoundExceptionBase} that holds the actual reason:
     * <pre>
     *  E: calculate change result was unsuccessful
     *  E:   calculate change args are invalid
     *  E:     the tendered value must not be less than the owed value
     * </pre>
     *
     * @param exception The exception to report.
     */
    private void writeError(final RuntimeException exception) {
        final Set<Throwable> written = Collections.newSetFromMap(new IdentityHashMap<>());
        this.writeThrowable(exception, 0, written);
        this.replInputOutput.flush();
    }

    /**
     * Writes one throwable and its causes, for {@link #writeError(RuntimeException)}.
     * <ul>
     *     <li>A {@link CompoundExceptionBase} is not written itself, since its message is only a count
     *     ({@code "1 exception(s) occurred"}); each exception it contains is written instead, at its depth.</li>
     *     <li>Any other throwable is written at its depth, then its cause one level deeper.</li>
     *     <li>A throwable already written is skipped. An unsuccessful result lists an exception and its cause side by
     *     side, so without this the cause would be written twice.</li>
     *     <li>A message of several lines is written as several {@code " E: "} lines at the same depth, without the
     *     trailing newline some messages end with. Otherwise its later lines, e.g. the details of a number that could
     *     not be parsed, would lose the prefix and the indent, and a blank line would follow:
     *     <pre>
     *  E: could not parse a number from the start of the string
     *  E:  bigDecimalString => abc
     *  E:  locale => en_US
     *  E:  decimal separator of the locale => '.' (U+002E)
     *  E:  digit group separator of the locale => ',' (U+002C)
     *  E:  zero digit of the locale => '0' (U+0030)
     *     </pre></li>
     * </ul>
     *
     * @param throwable The throwable to write.
     * @param depth How many levels to indent it; 0 for the exception the attempt threw.
     * @param written The throwables already written, compared by identity.
     */
    private void writeThrowable(final Throwable throwable, final int depth, final Set<Throwable> written) {
        if (! written.add(throwable)) {
            return;
        }
        if (throwable instanceof final CompoundExceptionBase compoundException) {
            for (final Throwable contained : compoundException.getExceptionList()) {
                this.writeThrowable(contained, depth, written);
            }
            return;
        }
        final String indent = "  ".repeat(depth);
        final String message = messageOf(throwable).stripTrailing();
        message
                .lines()
                .forEach((final String line) -> {
                    this.replInputOutput.writeError(indent + line);
                })
                ;
        final Throwable cause = throwable.getCause();
        if (cause != null) {
            this.writeThrowable(cause, depth + 1, written);
        }
    }

    /**
     * The message of a throwable, or its class name when it has no message (e.g. a bare
     * {@link NullPointerException}), so an error line is never just {@code " E: null"}.
     *
     * @param throwable The throwable.
     *
     * @return The message, or the simple class name.
     */
    private static String messageOf(final Throwable throwable) {
        final String message = throwable.getMessage();
        if (message == null) {
            return throwable.getClass().getSimpleName();
        }
        return message;
    }
}
