package com.example.cashregister.app.repl;

import org.apache.commons.lang3.StringUtils;

import java.util.Optional;

/**
 * Base class of one step of the REPL: a subclass asks the user for one value, e.g. the currency, and stores it in the
 * {@link ReplState}. Where the value has a current one, a blank line keeps it:
 * <pre>
 * Enter currency code [current: USD] -&gt;
 * </pre>
 * A subclass implements {@link #ask()}, one attempt; {@link CompleteRepl} runs it through {@link ReplRetry}, which
 * reports a mistyped value and asks again instead of ending the REPL.
 */
abstract class PromptBase {
    /**
     * The console every prompt of the application reads from and writes to; one shared bean, so the prompts see the
     * same input position and their output is in order.
     */
    private final ReplInputOutput replInputOutput;

    /**
     * Creates the base part of a subclass; only subclasses call it.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     */
    protected PromptBase(final ReplInputOutput replInputOutput) {
        this.replInputOutput = replInputOutput;
    }

    /**
     * Writes to the shared console, without a line end; see {@link ReplInputOutput#write(String)}.
     *
     * @param str Per {@link ReplInputOutput#write(String)}.
     */
    final void write(final String str) {
        this.replInputOutput.write(str);
    }

    /**
     * Writes a line to the shared console; see {@link ReplInputOutput#writeLine(String)}.
     *
     * @param line Per {@link ReplInputOutput#writeLine(String)}.
     */
    final void writeLine(final String line) {
        this.replInputOutput.writeLine(line);
    }

    /**
     * Writes the prompt, flushes it so the user sees it before typing, and reads the answer.
     * <p>
     * Example: {@code prompt("Enter currency code [current: USD] -> ")} gives {@code Optional[EUR]} when the user
     * types {@code EUR}, and an empty {@link Optional} when the user just presses Enter (or types only spaces).
     *
     * @param promptText The text to show, e.g. {@code Enter owed value [...] -> }.
     *
     * @return The line as typed, not stripped; empty when the line is blank.
     *
     * @throws ReplInputOutput.ExitInterruptExceptionBase When the user enters {@code /exit}, or the input ends.
     */
    final Optional<String> prompt(final String promptText) {
        this.replInputOutput.write(promptText);
        this.replInputOutput.flush();

        final String input = this.replInputOutput.readLine();
        if (StringUtils.isBlank(input)) {
            return Optional.empty();
        }
        return Optional.of(input);
    }

    /**
     * Like {@link #prompt(String)}, but asks again until the line is not blank; for a value that has no current one
     * to keep, e.g. the owed value.
     *
     * @param promptText The text to show, again on each blank line.
     *
     * @return The first line that is not blank, as typed.
     *
     * @throws ReplInputOutput.ExitInterruptExceptionBase When the user enters {@code /exit}, or the input ends.
     */
    final String promptUntilNotBlank(final String promptText) {
        Optional<String> input;
        do {
            input = this.prompt(promptText);
        } while (input.isEmpty());
        return input.orElseThrow();
    }

    /**
     * One attempt at the step: asks for the value and stores it; throws when what the user typed is not valid, and
     * {@link ReplRetry} then reports it and asks again.
     */
    abstract void ask();
}
