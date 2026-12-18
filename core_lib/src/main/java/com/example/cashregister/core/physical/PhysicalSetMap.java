package com.example.cashregister.core.physical;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import com.google.common.collect.ForwardingSortedSetMultimap;
import com.google.common.collect.Multimaps;
import com.google.common.collect.SortedSetMultimap;
import org.apache.commons.text.TextStringBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Currency;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.SortedSet;
import java.util.function.Supplier;

/**
 * The physical currency sets: for each currency, its coins and notes, largest first. Example: USD maps to the
 * {@code $100} note down to the penny.
 * <p>
 * Loaded once, when Spring creates it, from every {@code .json} file under {@code physical_sets} on the class path,
 * one per currency, e.g. {@code physical_sets/USD.json}; adding a currency needs only a new file there. Its
 * {@code checkRepresentation} methods tell whether a value can be given in the available pieces, e.g. 0.32 FJD cannot,
 * as the smallest Fijian coin is 5 cents.
 * <p>
 * It also creates and caches a {@link FewestPieces} for each set when it loads, so that
 * {@link PhysicalConverterFewest} never has to recompute it; see {@link #getFewestPieces(Currency)}.
 * <p>
 * Why it depends on no settings: {@link CashRegisterProperties} is in the {@code config} layer, below this one, so it
 * cannot use the sets; the settings never wait for the sets to load, and the sets never ask the settings. The one
 * setting a check here needs, the output locale of a message, is passed in by the caller (see
 * {@link #checkRepresentation(CurrencyValue, Supplier)}), and whether the configured currency has a set is checked
 * where the configured currency is used (see {@link #checkConfiguredCurrency(Currency)}).
 */
@Component(PhysicalSetMap.QUALIFIER)
public final class PhysicalSetMap extends ForwardingSortedSetMultimap<Currency, PhysicalCurrency> {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.core.physical.PhysicalSetMap";
    /**
     * Where the physical set files are found on the class path, a Spring resource pattern: every {@code .json} file
     * under {@code physical_sets}, one file per currency, e.g. {@code physical_sets/USD.json}.
     */
    static final String PHYSICAL_SETS_LOCATION_PATTERN =
            "/com/example/cashregister/core/physical/physical_sets/**/*.json";
    /**
     * The sets, unmodifiable; every map method forwards to it.
     */
    private final SortedSetMultimap<Currency, PhysicalCurrency> delegate;
    /**
     * The fewest pieces finder of each set, created once at load; immutable, so it is safe to share between threads.
     *
     * @see FewestPieces
     */
    private final Map<Currency, FewestPieces> fewestPiecesMap;

    /**
     * Autowired constructor. Loads every set and builds its fewest pieces finder here, so a bad set file stops the
     * application at startup instead of failing a user's calculation.
     *
     * @param physicalSetConfigParser See {@link PhysicalSetConfigParser}.
     */
    @Autowired
    private PhysicalSetMap(final PhysicalSetConfigParser physicalSetConfigParser) {
        final PhysicalSetConfigParserResultCollection parserResultCollection =
                physicalSetConfigParser.parseResources(PHYSICAL_SETS_LOCATION_PATTERN);
        final SortedSetMultimap<Currency, PhysicalCurrency> physicalSets = parserResultCollection.toPhysicalSets();
        this.delegate = Multimaps.unmodifiableSortedSetMultimap(physicalSets);

        final Map<Currency, FewestPieces> fewestPiecesFinders = new HashMap<>();
        for (final Currency currency : this.delegate.keySet()) {
            final SortedSet<PhysicalCurrency> physicalSet = this.delegate.get(currency);
            final FewestPieces fewestPieces = FewestPieces.create(physicalSet);
            fewestPiecesFinders.put(currency, fewestPieces);
        }
        this.fewestPiecesMap = Map.copyOf(fewestPiecesFinders);
    }

    /**
     * The fewest pieces finder built for a currency's set at load, e.g. a {@link TableFewest} for TJS; cached, so
     * converting a value never builds tables.
     *
     * @param currency The currency, e.g. TJS.
     *
     * @return The fewest pieces finder.
     *
     * @throws CheckRepresentationNullCurrencyException When currency is null.
     * @throws CheckRepresentationCurrencyKeyNotPresentException When currency has no physical currency set.
     * @see FewestPieces
     */
    FewestPieces getFewestPieces(final Currency currency) {
        this.checkRepresentation(currency);
        return this.fewestPiecesMap.get(currency);
    }

    /**
     * Gives the map every {@link ForwardingSortedSetMultimap} method forwards to.
     *
     * @return The delegate.
     */
    @Override
    protected SortedSetMultimap<Currency, PhysicalCurrency> delegate() {
        return this.delegate;
    }

    /**
     * Checks that the configured currency, {@link CashRegisterProperties#getCurrency()}, has a physical currency set;
     * for the places that use the configured currency because the input names none, e.g. a JSON input without a
     * {@code currency}.
     * <p>
     * Why not {@link #checkRepresentation(Currency)}: that throws an invalid input exception, which would make a
     * configuration error, e.g. GBP configured while no GBP set exists, look like the user's fault; see
     * {@link InvalidInputExceptionBase}. Why here and not in {@link CashRegisterProperties}: the settings would then
     * depend on the sets; see the class comment.
     *
     * @param configuredCurrency The configured currency, e.g. USD.
     *
     * @throws CheckConfiguredCurrencyNoPhysicalSetException When the currency has no physical currency set, e.g. GBP;
     * the message names the property to fix and the currencies that have sets.
     */
    public void checkConfiguredCurrency(final Currency configuredCurrency) {
        if (! this.containsKey(configuredCurrency)) {
            final String message = new TextStringBuilder()
                    .append("the currency configured via properties is not present in the")
                    .append(" available physical currency sets for this lib.  check the resource properties file,")
                    .append(" any system property overrides, and physical currency sets configurations.")
                    .appendln(" currencies are ISO 4217 values.")
                    .appendNewLine()
                    .append("   configured currency => ").appendln(configuredCurrency)
                    .append("   property => ").appendln(CashRegisterProperties.CURRENCY_PROPERTY_NAME)
                    .append("   resource properties file => ").appendln(CashRegisterProperties.PROPERTIES_RESOURCE_NAME)
                    .append("   available physical currency sets => ").appendln(this.keySet())
                    .get();
            throw new CheckConfiguredCurrencyNoPhysicalSetException(message);
        }
    }

    /**
     * Checks that a value can be given in the available pieces: its currency has a set, and it is positive and a
     * multiple of the smallest piece. Example: 0.30 FJD passes; 0.32 FJD fails, as the smallest Fijian coin is 5 cents.
     *
     * @param currencyValue The currency value to check.
     * @param outputLocale Gives the locale the values are written in, in the message about a value that is not a
     * multiple of the smallest piece, e.g. {@code cashRegisterProperties::getOutputLocale}. Why a supplier: it is
     * asked only when that message is written, so a broken output locale setting fails only a value that needs it,
     * and a check that passes reads no setting.
     *
     * @throws CheckRepresentationNullCurrencyValueException When currencyValue is null.
     * @throws CheckRepresentationCurrencyKeyNotPresentException When the currency has no physical currency set.
     * @throws CheckRepresentationCurrencyValueNonPositiveException When currencyValue is non-positive.
     * @throws CheckRepresentationNotDivisibleException When currencyValue is not a multiple of the smallest available
     * piece.
     * @see CurrencyValue
     * @see #checkRepresentation(Currency)
     */
    public void checkRepresentation(final CurrencyValue currencyValue, final Supplier<Locale> outputLocale) {
        if (currencyValue == null) {
            throw new CheckRepresentationNullCurrencyValueException();
        }

        final Currency currency = currencyValue.getCurrency();
        this.checkRepresentation(currency);

        final UnitValue unitValue = currencyValue.getUnitValue();
        if (! unitValue.isPositive()) {
            throw new CheckRepresentationCurrencyValueNonPositiveException();
        }

        final PhysicalCurrency smallestAvailable = this.get(currency).last();
        if (! currencyValue.isDivisibleBy(smallestAvailable)) {
            final Locale locale = outputLocale.get();
            final String message = new TextStringBuilder()
                    .append("provided currencyValue is not divisible by the smallest available physical currency")
                    .appendln(" denomination.")
                    .append(" currency value                  => ").appendln(currencyValue.toString(locale))
                    .append(" smallest available denomination => ").appendln(smallestAvailable.toString(locale))
                    .get();
            throw new CheckRepresentationNotDivisibleException(message);
        }
    }

    /**
     * Checks that a currency has a physical currency set, e.g. USD does and XAU (gold) does not.
     *
     * @param currency The currency to check.
     *
     * @throws CheckRepresentationNullCurrencyException When currency is null.
     * @throws CheckRepresentationCurrencyKeyNotPresentException When there is no physical currency set for currency.
     */
    public void checkRepresentation(final Currency currency) {
        if (currency == null) {
            throw new CheckRepresentationNullCurrencyException();
        }

        if (! this.containsKey(currency)) {
            final String message = "no physical currency set (coins and notes) for currency: " + currency;
            throw new CheckRepresentationCurrencyKeyNotPresentException(message);
        }
    }

    /**
     * The base of the reasons a value cannot be given in the available pieces; all of them are invalid input.
     */
    public abstract static class CurrencyRepresentationException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception.
         *
         * @param message The reason, e.g. that the value is not positive.
         */
        protected CurrencyRepresentationException(final String message) {
            super(message);
        }

        /**
         * Creates the exception, with the cause it reports.
         *
         * @param message The reason.
         * @param cause The cause, e.g. the reason one value of an args cannot be given in the available pieces.
         */
        protected CurrencyRepresentationException(final String message, final Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * Thrown by {@link #checkConfiguredCurrency(Currency)} when the configured currency has no physical currency set,
     * e.g. GBP. Not invalid input: the configuration is wrong.
     */
    public static final class CheckConfiguredCurrencyNoPhysicalSetException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckConfiguredCurrencyNoPhysicalSetException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #checkRepresentation(CurrencyValue, Supplier)} when the value is {@code null}.
     */
    static final class CheckRepresentationNullCurrencyValueException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckRepresentationNullCurrencyValueException() {
            super("currencyValue must not be null");
        }
    }

    /**
     * Thrown by {@link #checkRepresentation(CurrencyValue, Supplier)} when the value is zero or negative.
     */
    public static final class CheckRepresentationCurrencyValueNonPositiveException
            extends CurrencyRepresentationException {
        private static final long serialVersionUID = 1L;

        CheckRepresentationCurrencyValueNonPositiveException() {
            super("currency value must be positive");
        }
    }

    /**
     * Thrown by {@link #checkRepresentation(CurrencyValue, Supplier)} when the value is not a multiple of the smallest
     * piece, e.g. 0.32 FJD, whose smallest coin is 5 cents.
     */
    public static final class CheckRepresentationNotDivisibleException extends CurrencyRepresentationException {
        private static final long serialVersionUID = 1L;

        CheckRepresentationNotDivisibleException(final String message) {
            super(message);
        }
    }

    /**
     * Thrown by {@link #checkRepresentation(Currency)} when the currency is {@code null}.
     */
    public static final class CheckRepresentationNullCurrencyException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckRepresentationNullCurrencyException() {
            super("currency must not be null");
        }
    }

    /**
     * Thrown by {@link #checkRepresentation(Currency)} when the currency has no physical currency set.
     */
    public static final class CheckRepresentationCurrencyKeyNotPresentException
            extends CurrencyRepresentationException {
        private static final long serialVersionUID = 1L;

        CheckRepresentationCurrencyKeyNotPresentException(final String message) {
            super(message);
        }
    }
}
