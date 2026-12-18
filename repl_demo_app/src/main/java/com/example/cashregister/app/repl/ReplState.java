package com.example.cashregister.app.repl;

import com.example.cashregister.core.calc.ChangeCalculatorBase;
import com.example.cashregister.core.calc.ChangeCalculatorFewest;
import com.example.cashregister.core.calc.ChangeCalculatorRegistry;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import lombok.AccessLevel;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Currency;
import java.util.Locale;

/**
 * What the user has entered in the REPL: the currency, the locales, the owed and tendered values, and the calculator.
 * Each setter reports the new value, e.g. {@code  I: currency set to EUR}.
 * <p>
 * The currency and locales are kept in {@link CashRegisterProperties}, not here: it is the settings bean the library
 * reads too, e.g. the validator formats the tendered value limit in the output locale.
 */
@Component(ReplState.QUALIFIER)
class ReplState {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.app.repl.ReplState";
    /**
     * Holds the currency and the locales, so they are the same ones the rest of the application uses.
     */
    private final CashRegisterProperties cashRegisterProperties;
    /**
     * Where a change is reported.
     */
    private final ReplInputOutput replInputOutput;
    /**
     * Looks up a calculator by name.
     */
    private final ChangeCalculatorRegistry changeCalculatorRegistry;

    // Lombok copies the @return tag of a field's Javadoc to the getter it generates.
    /**
     * The owed value; {@code null} until it is entered.
     *
     * @return The owed value; {@code null} until it is entered.
     */
    @Getter(AccessLevel.PACKAGE)
    private CurrencyValue owed;
    /**
     * The tendered value; {@code null} until it is entered.
     *
     * @return The tendered value; {@code null} until it is entered.
     */
    @Getter(AccessLevel.PACKAGE)
    private CurrencyValue tendered;
    /**
     * The change calculator; {@code FEWEST} until another is chosen.
     *
     * @return The change calculator; {@code FEWEST} until another is chosen.
     */
    @Getter(AccessLevel.PACKAGE)
    private ChangeCalculatorBase changeCalculator;

    /**
     * Autowired constructor.
     *
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     * @param replInputOutput See {@link ReplInputOutput}.
     * @param changeCalculatorRegistry See {@link ChangeCalculatorRegistry}.
     */
    @Autowired
    private ReplState(
            final CashRegisterProperties cashRegisterProperties,
            final ReplInputOutput replInputOutput,
            final ChangeCalculatorRegistry changeCalculatorRegistry) {
        this.cashRegisterProperties = cashRegisterProperties;
        this.replInputOutput = replInputOutput;
        this.changeCalculatorRegistry = changeCalculatorRegistry;
        this.changeCalculator = changeCalculatorRegistry.get(ChangeCalculatorFewest.NAME);
    }

    /**
     * The input locale, which amounts are typed in; e.g. {@code de-DE} reads {@code 4,35} as four point three five.
     *
     * @return The input locale.
     */
    Locale getInputLocale() {
        return this.cashRegisterProperties.getInputLocale();
    }

    /**
     * The output locale, which formats the change in the output; e.g. {@code de-DE} formats five euros as
     * {@code 5,00 € (EUR)}.
     *
     * @return The output locale.
     *
     * @see CashRegisterProperties#getOutputLocale()
     */
    Locale getOutputLocale() {
        return this.cashRegisterProperties.getOutputLocale();
    }

    /**
     * The currency of the owed and tendered values.
     *
     * @return The currency.
     */
    Currency getCurrency() {
        return this.cashRegisterProperties.getCurrency();
    }

    /**
     * Sets the currency, and reports it, e.g. {@code  I: currency set to EUR}.
     *
     * @param currency The currency.
     */
    void setCurrency(final Currency currency) {
        this.cashRegisterProperties.setCurrencyCode(currency.getCurrencyCode());

        final Currency newCurrency = this.cashRegisterProperties.getCurrency();
        this.reportSet("currency", newCurrency);
    }

    /**
     * Sets the input locale, and reports it, e.g. {@code  I: input locale set to de-DE}.
     *
     * @param languageTag The language tag, e.g. {@code de-DE}.
     *
     * @see CashRegisterProperties#setInputLocaleLanguageTag(String)
     */
    void setInputLocaleLanguageTag(final String languageTag) {
        this.cashRegisterProperties.setInputLocaleLanguageTag(languageTag);

        final Locale newInputLocale = this.cashRegisterProperties.getInputLocale();
        final String newLanguageTag = newInputLocale.toLanguageTag();
        this.reportSet("input locale", newLanguageTag);
    }

    /**
     * Sets the output locale, and reports it, e.g. {@code  I: output locale set to de-DE}.
     *
     * @param languageTag The language tag, e.g. {@code de-DE}.
     *
     * @see CashRegisterProperties#setOutputLocaleLanguageTag(String)
     */
    void setOutputLocaleLanguageTag(final String languageTag) {
        this.cashRegisterProperties.setOutputLocaleLanguageTag(languageTag);

        final Locale newOutputLocale = this.cashRegisterProperties.getOutputLocale();
        final String newLanguageTag = newOutputLocale.toLanguageTag();
        this.reportSet("output locale", newLanguageTag);
    }

    /**
     * Sets the owed value; the current input locale and currency determine how it is parsed, and the current output
     * locale how it is reported, e.g. {@code  I: owed set to $4.35 (USD)}.
     *
     * @param owedString The owed value as typed, e.g. {@code 4.35}.
     */
    void setOwed(final String owedString) {
        this.owed = this.parseValue(owedString);
        this.reportSetValue("owed", this.owed);
    }

    /**
     * Sets the tendered value; parsed and reported as {@link #setOwed(String)} describes.
     *
     * @param tenderedString The tendered value as typed, e.g. {@code 5.00}.
     */
    void setTendered(final String tenderedString) {
        this.tendered = this.parseValue(tenderedString);
        this.reportSetValue("tendered", this.tendered);
    }

    /**
     * Sets the change calculator, and reports it, e.g. {@code  I: change calculator set to MOST}.
     *
     * @param calculatorName The calculator's name, e.g. {@code MOST}; see {@link ChangeCalculatorRegistry}.
     *
     * @throws ChangeCalculatorRegistry.GetUnknownNameException When no calculator has that name, e.g. {@code BOGUS};
     * its message lists the names there are.
     */
    void setChangeCalculator(final String calculatorName) {
        this.changeCalculator = this.changeCalculatorRegistry.get(calculatorName);

        final String newName = this.changeCalculator.getName();
        this.reportSet("change calculator", newName);
    }

    /**
     * Parses an amount as typed, in the current currency and input locale; e.g. {@code 4,35} in {@code de-DE}.
     *
     * @param valueString The amount as typed.
     *
     * @return The parsed value.
     *
     * @see CurrencyValue.CurrencyValueBuilder#currencyAndBigDecimalString(Currency, String, Locale)
     */
    private CurrencyValue parseValue(final String valueString) {
        final Currency currency = this.getCurrency();
        final Locale inputLocale = this.getInputLocale();
        return CurrencyValue.builder()
                .currencyAndBigDecimalString(currency, valueString, inputLocale)
                .build()
                ;
    }

    /**
     * Reports a value that was set, written in the current output locale; e.g. {@code  I: owed set to $4.35 (USD)}.
     *
     * @param setting What was set, e.g. {@code owed}.
     * @param value The value it was set to.
     */
    private void reportSetValue(final String setting, final CurrencyValue value) {
        final Locale outputLocale = this.getOutputLocale();
        final String formattedValue = value.toString(outputLocale);
        this.reportSet(setting, formattedValue);
    }

    /**
     * Reports a setting that was changed, as an information line and at once (flushed), so the user sees that the
     * value took before the next prompt; e.g. {@code reportSet("currency", EUR)} writes
     * {@code  I: currency set to EUR}.
     *
     * @param setting What was set, e.g. {@code currency}.
     * @param value The value it was set to; written with {@link String#valueOf(Object)}.
     */
    private void reportSet(final String setting, final Object value) {
        final String message = String.format("%s set to %s", setting, value);
        this.replInputOutput.writeInfo(message);
        this.replInputOutput.flush();
    }
}
