package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.physical.PhysicalSetMap;
import com.example.cashregister.core.shared.properties.SystemPropertyOverride;
import org.hamcrest.MatcherAssert;
import org.hamcrest.collection.IsEmptyCollection;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Collection;
import java.util.Iterator;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.shared.exceptions.OnlyOneException.ForCollectionOfThrowable.collectionOfThrowableOnlyOneException;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsIterableContaining.hasItem;
import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.IsSame.sameInstance;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link CalculateChangeArgsValidator}: valid args pass, and each kind of invalid args is recorded in the
 * args' exception list.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeArgsValidatorTests {
    @Autowired
    private CalculateChangeArgsValidator validator;
    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * Removes the setting overrides the tests set.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }

    /**
     * A check that throws, here because the maximum tendered setting is not a whole number, leaves the args not
     * validated, with no reasons recorded; so after the setting is fixed, validating again runs every check, and a
     * tendered over the new limit is caught rather than skipped as already checked.
     */
    @Test
    public void validate_checkThrows_argsNotValidated_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(USD_NICKEL_VALUE)
                .build()
                ;
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "abc", this.cashRegisterProperties::reload)) {
            assertThrows(CashRegisterProperties.PositiveWholeNumberParseException.class, () -> {
                this.validator.validate(args);
            });
            assertThrows(CalculateChangeArgs.IsValidNotValidatedException.class, args::isValid);
            MatcherAssert.assertThat(args.getInputArgsExceptionList(), IsEmptyCollection.empty());
        }

        /* a nickel is 5 units, over a limit of 4 */
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "4", this.cashRegisterProperties::reload)) {
            this.validator.validate(args);
            MatcherAssert.assertThat(args.isValid(), equalTo(false));
            MatcherAssert.assertThat(
                    args.getInputArgsExceptionList(),
                    collectionOfThrowableOnlyOneException(
                            CalculateChangeArgsValidator.TenderedValueAboveLimitException.class));
        }
    }

    /**
     * A check that throws removes only the reasons its own attempt recorded: a reason a caller added before
     * validation, through {@link CalculateChangeArgs#addInputArgsException(Throwable)}, is kept. Here the attempt
     * records "tendered less than owed" (a penny tendered for a nickel owed), then the tendered-limit check throws;
     * only the earlier reason is left.
     */
    @Test
    public void validate_checkThrows_keepsEarlierReasons_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_NICKEL_VALUE)
                .tendered(USD_PENNY_VALUE)
                .build()
                ;
        final IllegalStateException earlierReason = new IllegalStateException("added by a caller");
        args.addInputArgsException(earlierReason);
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME, "abc", this.cashRegisterProperties::reload)) {
            assertThrows(CashRegisterProperties.PositiveWholeNumberParseException.class, () -> {
                this.validator.validate(args);
            });
            assertThrows(CalculateChangeArgs.IsValidNotValidatedException.class, args::isValid);
            MatcherAssert.assertThat(args.getInputArgsExceptionList(), contains(sameInstance(earlierReason)));
        }
    }

    /**
     * Valid args, a penny owed and a nickel tendered, leave the args' exception list empty.
     */
    @Test
    public void validate_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(USD_NICKEL_VALUE)
                .build()
                ;
        this.validator.validate(args);
        MatcherAssert.assertThat(args.getInputArgsExceptionList(), IsEmptyCollection.empty());
    }

    /**
     * A zero owed value, with one cent tendered, records two exceptions in order: the owed value cannot be
     * represented, and it is not positive. The args are not valid.
     */
    @Test
    public void validate_invalidOwed_test() {
        final CurrencyValue ZERO = CurrencyValue.getZero(USD_CURRENCY);
        final CurrencyValue ONE = CurrencyValue.builder()
                .unitValueAsLong(1)
                .currency(USD_CURRENCY)
                .build()
                ;
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(ZERO)
                .tendered(ONE)
                .build()
                ;
        this.validator.validate(args);

        MatcherAssert.assertThat(args.isValid(), equalTo(false));
        MatcherAssert.assertThat(args.getInputArgsExceptionList(), hasSize(2));

        final Iterator<Throwable> iterator = args.getInputArgsExceptionList().iterator();
        final Throwable firstException = iterator.next();
        final Throwable secondException = iterator.next();
        MatcherAssert.assertThat(firstException, instanceOf(CalculateChangeArgsValidator.CheckRepresentationOwedException.class));
        MatcherAssert.assertThat(secondException, instanceOf(PhysicalSetMap.CheckRepresentationCurrencyValueNonPositiveException.class));
    }

    /**
     * A zero tendered value, with one cent owed, records three exceptions in order: the tendered value cannot be
     * represented, it is not positive, and it is less than the owed value. The args are not valid.
     */
    @Test
    public void validate_invalidTendered_test() {
        final CurrencyValue ZERO = CurrencyValue.getZero(USD_CURRENCY);
        final CurrencyValue ONE = CurrencyValue.builder()
                .unitValueAsLong(1)
                .currency(USD_CURRENCY)
                .build()
                ;
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(ONE)
                .tendered(ZERO)
                .build()
                ;
        this.validator.validate(args);

        MatcherAssert.assertThat(args.isValid(), equalTo(false));
        MatcherAssert.assertThat(args.getInputArgsExceptionList(), hasSize(3));

        final Iterator<Throwable> iterator = args.getInputArgsExceptionList().iterator();
        final Throwable firstException = iterator.next();
        final Throwable secondException = iterator.next();
        final Throwable thirdException = iterator.next();
        MatcherAssert.assertThat(firstException, instanceOf(CalculateChangeArgsValidator.CheckRepresentationTenderedException.class));
        MatcherAssert.assertThat(secondException, instanceOf(PhysicalSetMap.CheckRepresentationCurrencyValueNonPositiveException.class));
        MatcherAssert.assertThat(thirdException, instanceOf(CalculateChangeArgsValidator.TenderedValueLessThanOwedValueException.class));
    }

    /**
     * A value that cannot be checked because of the configuration, here an output locale that is not a language tag
     * (needed for the message about a value not divisible by the smallest piece), is not the user's fault: each value
     * records a failure exception, not its invalid input counterpart.
     */
    @Test
    public void validate_badOutputLocale_failureExceptions_test() {
        try (final SystemPropertyOverride _ = SystemPropertyOverride.set(
                CashRegisterProperties.OUTPUT_LOCALE_LANGUAGE_TAG_PROPERTY_NAME,
                "not a language tag",
                this.cashRegisterProperties::reload)) {
            final CurrencyValue notDivisible = CurrencyValue.builder()
                    .currencyCode("FJD")
                    .unitValueAsLong(13)
                    .build()
                    ;
            final CalculateChangeArgs args = CalculateChangeArgs.builder()
                    .owed(notDivisible)
                    .tendered(notDivisible)
                    .build()
                    ;
            this.validator.validate(args);

            final Collection<Throwable> reasons = args.getInputArgsExceptionList();
            MatcherAssert.assertThat(reasons, hasItem(
                    instanceOf(CalculateChangeArgsValidator.CheckRepresentationOwedFailureException.class)));
            MatcherAssert.assertThat(reasons, hasItem(
                    instanceOf(CalculateChangeArgsValidator.CheckRepresentationTenderedFailureException.class)));
            MatcherAssert.assertThat(reasons, not(hasItem(
                    instanceOf(CalculateChangeArgsValidator.CheckRepresentationOwedException.class))));
            MatcherAssert.assertThat(reasons, not(hasItem(
                    instanceOf(CalculateChangeArgsValidator.CheckRepresentationTenderedException.class))));
        }
    }

    /**
     * Owed in USD and tendered in EUR records a {@code DifferentCurrencyException}, as the only exception, in the args.
     */
    @Test
    public void validate_DifferentCurrencyException_test() {
        assertThrows(CalculateChangeArgsValidator.DifferentCurrencyException.class, () -> {
            final CalculateChangeArgs args = CalculateChangeArgs.builder()
                    .owed(USD_PENNY_VALUE)
                    .tendered(EUR_ONE_CENT_COIN_VALUE)
                    .build()
                    ;
            this.validator.validate(args);
            MatcherAssert.assertThat(
                    args.getInputArgsExceptionList(),
                    collectionOfThrowableOnlyOneException(CalculateChangeArgsValidator.DifferentCurrencyException.class));
            throw (CalculateChangeArgsValidator.DifferentCurrencyException) args.getInputArgsExceptionList().iterator().next();
        });
    }

    /**
     * {@code null} args are rejected with a {@code ValidateCalculateChangeArgsNullException}.
     */
    @Test
    public void validate_ValidateCalculateChangeArgsNullException_test() {
        assertThrows(CalculateChangeArgsValidator.ValidateCalculateChangeArgsNullException.class, () -> {
            this.validator.validate((CalculateChangeArgs) null);
        });
    }

    /**
     * A penny tendered for a nickel owed records a {@code TenderedValueLessThanOwedValueException}, as the only
     * exception, in the args.
     */
    @Test
    public void validate_TenderedValueLessThanOwedValueException_test() {
        assertThrows(CalculateChangeArgsValidator.TenderedValueLessThanOwedValueException.class, () -> {
            final CalculateChangeArgs args = CalculateChangeArgs.builder()
                    .owed(USD_NICKEL_VALUE)
                    .tendered(USD_PENNY_VALUE)
                    .build()
                    ;
            this.validator.validate(args);
            MatcherAssert.assertThat(
                    args.getInputArgsExceptionList(),
                    collectionOfThrowableOnlyOneException(CalculateChangeArgsValidator.TenderedValueLessThanOwedValueException.class));
            throw (CalculateChangeArgsValidator.TenderedValueLessThanOwedValueException) args.getInputArgsExceptionList().iterator().next();
        });
    }

    /**
     * The default limit is 10,000,000 cents: tendered $100,000.00 is accepted.
     */
    @Test
    public void validate_tenderedAtLimit_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(usdCents(10_000_000L))
                .build()
                ;
        this.validator.validate(args);
        MatcherAssert.assertThat(args.getInputArgsExceptionList(), IsEmptyCollection.empty());
    }

    /**
     * One cent over the default limit, tendered $100,000.01, is rejected, and the message names the limit in the
     * tendered currency and the property that sets it.
     */
    @Test
    public void validate_TenderedValueAboveLimitException_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(USD_PENNY_VALUE)
                .tendered(usdCents(10_000_001L))
                .build()
                ;
        this.validator.validate(args);
        MatcherAssert.assertThat(
                args.getInputArgsExceptionList(),
                collectionOfThrowableOnlyOneException(CalculateChangeArgsValidator.TenderedValueAboveLimitException.class));
        final Throwable exception = args.getInputArgsExceptionList().iterator().next();
        MatcherAssert.assertThat(exception.getMessage(), equalTo(
                "the tendered value must not be more than $100,000.00 (USD); see the "
                        + CashRegisterProperties.MAX_TENDERED_UNITS_PROPERTY_NAME + " property"));
    }

    /**
     * A USD value in cents.
     *
     * @param cents The value in cents; e.g. 150 for $1.50.
     *
     * @return The USD value.
     */
    private static CurrencyValue usdCents(final long cents) {
        return CurrencyValue.builder()
                .unitValueAsLong(cents)
                .currencyCode("USD")
                .build()
                ;
    }
}
