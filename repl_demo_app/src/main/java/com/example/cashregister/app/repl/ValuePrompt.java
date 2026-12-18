package com.example.cashregister.app.repl;

import java.util.Currency;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Asks for an amount, e.g. {@code 4.35}, read in the current input locale and currency; one class for the two amounts
 * of the REPL, as two beans made by {@link ReplPromptConfig}, which differ only in the amount they name and set: the
 * owed value ({@link ReplPromptConfig#OWED_PROMPT_QUALIFIER}) and the tendered value
 * ({@link ReplPromptConfig#TENDERED_PROMPT_QUALIFIER}).
 * <p>
 * Unlike the other prompts, a blank line asks again rather than keeping a current value: the amounts have none (they
 * are {@code null} until entered), and the change cannot be calculated without them.
 */
final class ValuePrompt extends PromptBase {
    /**
     * Gives the input locale and currency the amount is read in.
     */
    private final ReplState replState;
    /**
     * Which amount this is, as the prompt names it: {@code owed} or {@code tendered}.
     */
    private final String valueName;
    /**
     * Stores the amount entered, e.g. {@link ReplState#setOwed(String)}.
     */
    private final Consumer<String> valueSetter;

    /**
     * Creates the prompt; {@link ReplPromptConfig} calls it, once per amount.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param replState See {@link #replState}.
     * @param valueName See {@link #valueName}.
     * @param valueSetter See {@link #valueSetter}.
     */
    ValuePrompt(
            final ReplInputOutput replInputOutput,
            final ReplState replState,
            final String valueName,
            final Consumer<String> valueSetter) {
        super(replInputOutput);
        this.replState = replState;
        this.valueName = valueName;
        this.valueSetter = valueSetter;
    }

    /**
     * Asks for the amount until a line is not blank, e.g. {@code Enter owed value [input locale: en-US, currency:
     * USD] -> }, and stores it.
     */
    @Override
    void ask() {
        final Locale inputLocale = this.replState.getInputLocale();
        final String inputLanguageTag = inputLocale.toLanguageTag();
        final Currency currency = this.replState.getCurrency();
        final String promptText = String.format(
                "Enter %s value [input locale: %s, currency: %s] -> ",
                this.valueName,
                inputLanguageTag,
                currency);
        final String valueString = this.promptUntilNotBlank(promptText);
        this.valueSetter.accept(valueString);
    }
}
