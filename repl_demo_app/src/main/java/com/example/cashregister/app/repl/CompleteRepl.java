package com.example.cashregister.app.repl;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.shell.core.command.annotation.Command;
import org.springframework.stereotype.Component;

/**
 * The REPL itself: loops over the prompts, one per value, then calculates and prints the change, and starts again.
 * Provides the {@code repl} command to Spring Shell.
 * <p>
 * Not a prompt itself: it runs the prompts, which share its console ({@link ReplInputOutput}), and wraps them in the
 * retry ({@link ReplRetry}). The retry is used at two levels:
 * <ul>
 *     <li>around each prompt, so a mistyped value is reported and asked for again;</li>
 *     <li>around a whole round, so an unsuccessful calculation, e.g. a tendered value less than the owed value, is
 *     reported and the REPL starts again from the first prompt.</li>
 * </ul>
 * Spring Shell 4 discovers commands by scanning every Spring bean for methods annotated with {@link Command}, so a
 * plain {@link Component} is enough, with no Shell-specific class annotation; see {@link #repl()}.
 */
@Component(CompleteRepl.QUALIFIER)
public final class CompleteRepl {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.CompleteRepl";
    /**
     * The console, for the blank line written when the REPL starts, and again after an unsuccessful calculation (see
     * {@link #runRounds()}), and the message when the REPL is exited.
     */
    private final ReplInputOutput replInputOutput;
    /**
     * Reports a failed prompt or round and runs it again.
     */
    private final ReplRetry replRetry;
    /**
     * Asks for the change calculator.
     */
    private final CalculatorPrompt calculatorPrompt;
    /**
     * Asks for the currency.
     */
    private final CurrencyPrompt currencyPrompt;
    /**
     * Asks for the input locale.
     */
    private final LocalePrompt inputLocalePrompt;
    /**
     * Asks for the output locale.
     */
    private final LocalePrompt outputLocalePrompt;
    /**
     * Asks for the owed value.
     */
    private final ValuePrompt owedPrompt;
    /**
     * Asks for the tendered value.
     */
    private final ValuePrompt tenderedPrompt;
    /**
     * Calculates the change from the values entered and prints it.
     */
    private final ReplWorkflowRunner replWorkflowRunner;

    /**
     * Autowired constructor.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replRetry See {@link ReplRetry}.
     * @param calculatorPrompt See {@link CalculatorPrompt}.
     * @param currencyPrompt See {@link CurrencyPrompt}.
     * @param inputLocalePrompt See {@link ReplPromptConfig#inputLocalePrompt(ReplInputOutput, ReplState)}.
     * @param outputLocalePrompt See {@link ReplPromptConfig#outputLocalePrompt(ReplInputOutput, ReplState)}.
     * @param owedPrompt See {@link ReplPromptConfig#owedPrompt(ReplInputOutput, ReplState)}.
     * @param tenderedPrompt See {@link ReplPromptConfig#tenderedPrompt(ReplInputOutput, ReplState)}.
     * @param replWorkflowRunner See {@link ReplWorkflowRunner}.
     */
    @Autowired
    private CompleteRepl(
            final ReplInputOutput replInputOutput,
            final ReplRetry replRetry,
            final CalculatorPrompt calculatorPrompt,
            final CurrencyPrompt currencyPrompt,
            @Qualifier(ReplPromptConfig.INPUT_LOCALE_PROMPT_QUALIFIER) final LocalePrompt inputLocalePrompt,
            @Qualifier(ReplPromptConfig.OUTPUT_LOCALE_PROMPT_QUALIFIER) final LocalePrompt outputLocalePrompt,
            @Qualifier(ReplPromptConfig.OWED_PROMPT_QUALIFIER) final ValuePrompt owedPrompt,
            @Qualifier(ReplPromptConfig.TENDERED_PROMPT_QUALIFIER) final ValuePrompt tenderedPrompt,
            final ReplWorkflowRunner replWorkflowRunner) {
        this.replInputOutput = replInputOutput;
        this.replRetry = replRetry;
        this.calculatorPrompt = calculatorPrompt;
        this.currencyPrompt = currencyPrompt;
        this.inputLocalePrompt = inputLocalePrompt;
        this.outputLocalePrompt = outputLocalePrompt;
        this.owedPrompt = owedPrompt;
        this.tenderedPrompt = tenderedPrompt;
        this.replWorkflowRunner = replWorkflowRunner;
    }

    /**
     * The Spring Shell command {@code repl}, entered at the shell prompt, which runs the REPL until the user leaves
     * it, then writes {@code  I: exited the REPL}; the user is back at the shell prompt.
     */
    @Command(name = "repl", description = "Starts the REPL loop")
    public void repl() {
        this.runUntilExit();
        this.replInputOutput.writeInfo("exited the REPL");
        this.replInputOutput.flush();
    }

    /**
     * Runs rounds of the REPL until the user enters {@code /exit} or the input ends, and returns how it ended.
     * <p>
     * Why it returns the exit rather than throwing it: {@code /exit} (or the end of the input) leaves the REPL by
     * throwing a {@link ReplInputOutput.ExitInterruptExceptionBase} from wherever the line was read. Thrown out of
     * {@link #repl()}, Spring Shell would report it as a failed command ({@code Unable to run command repl}); caught
     * here, the only way out of the loop is that catch, so {@link #repl()} has a single path, and a test can still
     * tell which exit it was, e.g. {@link ReplInputOutput.ReadLineEndOfInputException} at the end of the input.
     *
     * @return The exception that ended the REPL.
     *
     * @throws RuntimeException When a round fails before reading any input; see {@link ReplRetry#runOnce(Runnable)}.
     */
    ReplInputOutput.ExitInterruptExceptionBase runUntilExit() {
        try {
            /* runOnce reports a failed round, so the loop starts the next; a round itself never ends normally */
            while (true) {
                this.replRetry.runOnce(this::runRounds);
            }
        }
        catch (final ReplInputOutput.ExitInterruptExceptionBase exception) {
            return exception;
        }
    }

    /**
     * Writes a blank line, then runs every prompt in turn and the calculation, over and over; it ends only by
     * throwing, on {@code /exit}, at the end of the input, or when a calculation is unsuccessful, which
     * {@link #runUntilExit()} reports before running this again.
     */
    private void runRounds() {
        this.replInputOutput.newLine();
        while (true) {
            this.replRetry.runUntilSucceeded(this.currencyPrompt::ask);
            this.replRetry.runUntilSucceeded(this.inputLocalePrompt::ask);
            this.replRetry.runUntilSucceeded(this.outputLocalePrompt::ask);
            this.replRetry.runUntilSucceeded(this.owedPrompt::ask);
            this.replRetry.runUntilSucceeded(this.tenderedPrompt::ask);
            this.replRetry.runUntilSucceeded(this.calculatorPrompt::ask);
            this.replWorkflowRunner.runWorkflow();
        }
    }
}
