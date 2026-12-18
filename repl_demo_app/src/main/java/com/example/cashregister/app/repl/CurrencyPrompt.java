package com.example.cashregister.app.repl;

import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Currency;
import java.util.Locale;
import java.util.Optional;

/**
 * Asks for the currency, as an ISO 4217 code in any case, e.g. {@code EUR} or {@code eur}; a blank line keeps the
 * current one. A code Java knows but the project has no coins and notes for, e.g. {@code GBP}, is rejected and asked
 * for again.
 */
@Component(CurrencyPrompt.QUALIFIER)
final class CurrencyPrompt extends PromptBase {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.CurrencyPrompt";
    /**
     * Checks that the entered currency has a physical currency set (its coins and notes).
     */
    private final PhysicalSetMap physicalSetMap;
    /**
     * Where the currency is stored.
     */
    private final ReplState replState;

    /**
     * Autowired constructor.
     *
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param physicalSetMap See {@link PhysicalSetMap}.
     * @param replState See {@link ReplState}.
     */
    @Autowired
    private CurrencyPrompt(
            final ReplInputOutput replInputOutput,
            final PhysicalSetMap physicalSetMap,
            final ReplState replState) {
        super(replInputOutput);
        this.physicalSetMap = physicalSetMap;
        this.replState = replState;
    }

    /**
     * Asks for the currency code and sets it in the {@link ReplState}.
     *
     * @throws AskInvalidCurrencyCodeException When the input is not an ISO 4217 currency code.
     * @throws PhysicalSetMap.CheckRepresentationCurrencyKeyNotPresentException When the currency has no physical
     * currency set, e.g. GBP; see {@link PhysicalSetMap#checkRepresentation(Currency)}.
     */
    @Override
    void ask() {
        final Currency currentCurrency = this.replState.getCurrency();
        final String promptText = String.format("Enter currency code [current: %s] -> ", currentCurrency);
        final Optional<String> input = this.prompt(promptText);
        if (input.isEmpty()) {
            return;
        }
        /* ISO 4217 codes are upper case; e.g. " eur " is taken as EUR, as an amount is taken without its spaces */
        final String typed = input.get();
        final String currencyCode = typed.strip().toUpperCase(Locale.ROOT);
        final Currency currency;
        try {
            currency = Currency.getInstance(currencyCode);
        }
        catch (final IllegalArgumentException exception) {
            throw new AskInvalidCurrencyCodeException(currencyCode, exception);
        }
        this.physicalSetMap.checkRepresentation(currency);
        this.replState.setCurrency(currency);
    }

    /**
     * Thrown by {@link #ask()} when the user typed something that is not an ISO 4217 currency code, e.g.
     * {@code XYZ}. Wrapped, so it is an invalid input exception like the user's other mistakes, rather than the JDK's
     * {@link IllegalArgumentException}; the REPL shows both messages:
     * <pre>
     *  E: not a currency code: XYZ
     *  E:   The input currency code: "XYZ" is not a valid ISO 4217 code
     * </pre>
     */
    static final class AskInvalidCurrencyCodeException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param input The text entered, e.g. {@code XYZ}.
         * @param cause The failure from {@link java.util.Currency#getInstance(String)}.
         */
        AskInvalidCurrencyCodeException(final String input, final IllegalArgumentException cause) {
            super("not a currency code: " + input, cause);
        }
    }
}
