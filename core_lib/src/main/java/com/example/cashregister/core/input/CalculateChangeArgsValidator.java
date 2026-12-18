package com.example.cashregister.core.input;

import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.exceptions.CashRegisterExceptionBase;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.util.Collection;
import java.util.Locale;
import java.util.function.Function;

/**
 * Validates calculate change args, recording each reason an args is invalid in the args itself rather than throwing,
 * so one bad row of a batch does not stop the others. Example: owed 5.00 USD, tendered 2.00 USD records a
 * {@link TenderedValueLessThanOwedValueException}, and that row's result reports it.
 * <p>
 * {@link InputParserBase} runs it on every args it parses, and {@code ChangeCalculatorBase} on every args it
 * calculates; each args is validated only once.
 */
@Component(CalculateChangeArgsValidator.QUALIFIER)
public final class CalculateChangeArgsValidator {
    /**
     * Spring qualifier.
     */
    static final String QUALIFIER = "com.example.cashregister.core.input.CalculateChangeArgsValidator";
    /**
     * See {@link PhysicalSetMap}.
     */
    private final PhysicalSetMap physicalSetMap;
    /**
     * See {@link CashRegisterProperties}; for the tendered value limit.
     */
    private final CashRegisterProperties cashRegisterProperties;

    /**
     * Autowired constructor.
     *
     * @param physicalSetMap See {@link PhysicalSetMap}.
     * @param cashRegisterProperties See {@link CashRegisterProperties}.
     */
    @Autowired
    private CalculateChangeArgsValidator(
            final PhysicalSetMap physicalSetMap,
            final CashRegisterProperties cashRegisterProperties) {
        this.physicalSetMap = physicalSetMap;
        this.cashRegisterProperties = cashRegisterProperties;
    }

    /**
     * Validates each args in turn; see {@link #validate(CalculateChangeArgs)}.
     *
     * @param calculateChangeArgsCollection The collection of calculate change args to validate.
     */
    public void validate(final Collection<CalculateChangeArgs> calculateChangeArgsCollection) {
        calculateChangeArgsCollection.forEach(this::validate);
    }

    /**
     * Validates one args: it must not be null, its values must be representable in the configured physical currency
     * sets, owed and tendered must share a currency with tendered covering owed, and tendered must be within the
     * limit. Each reason the args are invalid is recorded in the args rather than thrown, so a batch keeps going.
     * <p>
     * Runs once per args: a flag is set before the checks, and a later call returns at once. If a check throws (a
     * setting that cannot be read), the reasons this call recorded are removed and the flag is cleared, so a retry
     * after the setting is fixed runs every check; reasons a caller added before are kept.
     * <p>
     * Validating one args object from two threads at once is not supported: the second caller does not wait for the
     * first, so it may see only some of the reasons (and calculate args it should reject) or fail the whole call. A
     * workflow validates its args one after another before calculating, so this happens only when a caller shares one
     * args object between threads, e.g. lists it twice in a parallel calculation or hands it to two workflows at once.
     *
     * @param args The calculate change args to validate.
     *
     * @throws ValidateCalculateChangeArgsNullException When args is null.
     * @throws RuntimeException When a check cannot read a setting, e.g. the exception of
     * {@link CashRegisterProperties#getMaxTenderedUnits()} when the maximum tendered setting is not a whole number;
     * rethrown as it is after the args are put back as not validated. Not invalid input.
     */
    public void validate(final CalculateChangeArgs args) {
        if (args == null) {
            throw new ValidateCalculateChangeArgsNullException();
        }

        if (args.tryBeginValidation()) {
            /* reasons from before this attempt, e.g. a caller's, are kept if a check throws */
            final int reasonsBefore = args.getInputArgsExceptionList().size();
            try {
                this.validateImpl(args);
            }
            catch (final RuntimeException exception) {
                /* not validated after all: undo, so a later call runs every check again (see the Javadoc) */
                args.rollbackValidation(reasonsBefore);
                throw exception;
            }
        }
    }

    /**
     * Runs the checks of {@link #validate(CalculateChangeArgs)}, recording each reason the args are invalid.
     *
     * @param args The calculate change args to check; not null.
     */
    private void validateImpl(final CalculateChangeArgs args) {
        this.checkRepresentation(
                args,
                args.getOwed(),
                CheckRepresentationOwedException::new,
                CheckRepresentationOwedFailureException::new);
        this.checkRepresentation(
                args,
                args.getTendered(),
                CheckRepresentationTenderedException::new,
                CheckRepresentationTenderedFailureException::new);
        this.checkSameCurrencyAndTenderedCoversOwed(args);
        this.checkTenderedWithinLimit(args);
    }

    /**
     * Checks that one value of the args, the owed or the tendered, can be given in the available pieces (see
     * {@link PhysicalSetMap#checkRepresentation(CurrencyValue, java.util.function.Supplier)}), and records the reason
     * it cannot, with its causes, in the args. Example: owed 0.32 FJD records a
     * {@link CheckRepresentationOwedException} whose cause says that the smallest Fijian coin is 5 cents.
     * <p>
     * Why here and not in {@link PhysicalSetMap}: the sets know values, not args; checking the args here keeps the
     * physical sets independent of the input model.
     * <p>
     * Why the exceptions come as factories: owed and tendered are checked the same way, but each has its own exception
     * class, so the result says which value was wrong; and each reason is split by cause, a value the user chose
     * (invalid input) or a failure that is not theirs, e.g. an output locale setting, needed for the message, that is
     * not a language tag (see {@link InvalidInputExceptionBase}).
     *
     * @param args Where the reason is recorded.
     * @param currencyValue The value to check, the owed or the tendered value of args.
     * @param invalidInputException Wraps an invalid input reason, e.g. in a {@link CheckRepresentationOwedException}.
     * @param failureException Wraps any other failure, e.g. in a {@link CheckRepresentationOwedFailureException}.
     */
    private void checkRepresentation(
            final CalculateChangeArgs args,
            final CurrencyValue currencyValue,
            final Function<Throwable, InvalidInputExceptionBase> invalidInputException,
            final Function<Throwable, CashRegisterExceptionBase> failureException) {
        final Throwable reason;
        try {
            this.physicalSetMap.checkRepresentation(currencyValue, this.cashRegisterProperties::getOutputLocale);
            return;
        }
        catch (final InvalidInputExceptionBase exception) {
            reason = invalidInputException.apply(exception);
        }
        catch (final Exception exception) {
            reason = failureException.apply(exception);
        }
        final Collection<Throwable> reasonAndCauses = ExceptionUtils.getThrowableList(reason);
        reasonAndCauses.forEach(args::addInputArgsException);
    }

    /**
     * Checks that the tendered value is not above {@link CashRegisterProperties#getMaxTenderedUnits()}, so that one
     * input cannot make a calculation run for minutes or exhaust memory; see that method for why.
     * <p>
     * Example (USD, default limit 10,000,000 cents): tendered $100,000.00 is accepted; $100,000.01 is not.
     *
     * @param args The args to check.
     */
    private void checkTenderedWithinLimit(final CalculateChangeArgs args) {
        final CurrencyValue tendered = args.getTendered();
        final BigInteger tenderedUnits = tendered.getUnitValue().toBigInteger();
        final BigInteger maxTenderedUnits = this.cashRegisterProperties.getMaxTenderedUnits();
        if (tenderedUnits.compareTo(maxTenderedUnits) > 0) {
            final CurrencyValue limit = CurrencyValue.builder()
                    .unitValueAsBigInteger(maxTenderedUnits)
                    .currency(tendered.getCurrency())
                    .build()
                    ;
            final Locale outputLocale = this.cashRegisterProperties.getOutputLocale();
            final TenderedValueAboveLimitException exception =
                    new TenderedValueAboveLimitException(limit, outputLocale);
            args.addInputArgsException(exception);
        }
    }

    /**
     * Checks that the owed and tendered values share one currency and, if they do, that the tendered value is
     * greater than or equal to the owed value; comparing amounts in different currencies has no meaning.
     *
     * @param args The args to check.
     */
    private void checkSameCurrencyAndTenderedCoversOwed(final CalculateChangeArgs args) {
        final CurrencyValue owed = args.getOwed();
        final CurrencyValue tendered = args.getTendered();

        if (! owed.hasSameCurrency(tendered)) {
            final DifferentCurrencyException exception = new DifferentCurrencyException();
            args.addInputArgsException(exception);
            return;
        }
        if (tendered.lessThan(owed)) {
            final TenderedValueLessThanOwedValueException exception = new TenderedValueLessThanOwedValueException();
            args.addInputArgsException(exception);
        }
    }

    /**
     * The base of the different-currency, tendered-less-than-owed and tendered-above-limit reasons, all invalid input;
     * the representation reasons ({@code CheckRepresentation...}) have other bases.
     */
    abstract static class CalculateChangeArgsValidatorException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        CalculateChangeArgsValidatorException(final String message) {
            super(message);
        }
    }

    /**
     * Recorded by {@link #checkRepresentation(CalculateChangeArgs, CurrencyValue, Function, Function)} when the owed
     * value cannot be given in the available pieces.
     */
    static final class CheckRepresentationOwedException extends PhysicalSetMap.CurrencyRepresentationException {
        private static final long serialVersionUID = 1L;

        CheckRepresentationOwedException(final Throwable cause) {
            super("error with representation of owed value", cause);
        }
    }

    /**
     * Recorded by {@link #checkRepresentation(CalculateChangeArgs, CurrencyValue, Function, Function)} when the owed
     * value could not be checked for a reason that is not invalid input, e.g. an output locale setting, needed for the
     * message, that is not a language tag. The invalid input counterpart is {@link CheckRepresentationOwedException}.
     */
    static final class CheckRepresentationOwedFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckRepresentationOwedFailureException(final Throwable cause) {
            super("failed to check the representation of the owed value", cause);
        }
    }

    /**
     * Recorded by {@link #checkRepresentation(CalculateChangeArgs, CurrencyValue, Function, Function)} when the
     * tendered value cannot be given in the available pieces.
     */
    static final class CheckRepresentationTenderedException extends PhysicalSetMap.CurrencyRepresentationException {
        private static final long serialVersionUID = 1L;

        CheckRepresentationTenderedException(final Throwable cause) {
            super("error with representation of tendered value", cause);
        }
    }

    /**
     * Recorded by {@link #checkRepresentation(CalculateChangeArgs, CurrencyValue, Function, Function)} when the
     * tendered value could not be checked for a reason that is not invalid input; see
     * {@link CheckRepresentationOwedFailureException}.
     */
    static final class CheckRepresentationTenderedFailureException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        CheckRepresentationTenderedFailureException(final Throwable cause) {
            super("failed to check the representation of the tendered value", cause);
        }
    }

    /**
     * Thrown by {@link #validate(CalculateChangeArgs)} when the args is null.
     */
    static final class ValidateCalculateChangeArgsNullException extends CashRegisterExceptionBase {
        private static final long serialVersionUID = 1L;

        ValidateCalculateChangeArgsNullException() {
            super("args must not be null");
        }
    }

    /**
     * Recorded by {@link #validate(CalculateChangeArgs)} when the owed and tendered values have different currencies.
     */
    static final class DifferentCurrencyException extends CalculateChangeArgsValidatorException {
        private static final long serialVersionUID = 1L;

        DifferentCurrencyException() {
            super("owed and tendered values must be the same currency");
        }
    }

    /**
     * Recorded by {@link #validate(CalculateChangeArgs)} when the tendered value is less than the owed value.
     */
    static final class TenderedValueLessThanOwedValueException extends CalculateChangeArgsValidatorException {
        private static final long serialVersionUID = 1L;

        TenderedValueLessThanOwedValueException() {
            super("the tendered value must not be less than the owed value");
        }
    }

    /**
     * Recorded by {@link #validate(CalculateChangeArgs)} when the tendered value is above
     * {@link CashRegisterProperties#getMaxTenderedUnits()}.
     */
    static final class TenderedValueAboveLimitException extends CalculateChangeArgsValidatorException {
        private static final long serialVersionUID = 1L;

        /**
         * Creates the exception, with a message that names the limit and the property that sets it.
         *
         * @param limit The limit, in the tendered value's currency; e.g. "$100,000.00 (USD)".
         * @param outputLocale The locale the message writes the limit in, i.e. the configured output locale.
         */
        TenderedValueAboveLimitException(final CurrencyValue limit, final Locale outputLocale) {
            super("the tendered value must not be more than " + limit.toString(outputLocale) + "; see the "
                    + CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME + " property");
        }
    }
}
