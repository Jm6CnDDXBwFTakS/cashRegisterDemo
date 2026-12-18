package com.example.cashregister.core.calc;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.physical.PhysicalConverterFewest;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_DOLLAR_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests failure isolation in {@link ChangeCalculatorBase#calculate(CalculateChangeArgs)}: a {@link RuntimeException}
 * thrown by {@code calculateImpl} for one set of args becomes an unsuccessful result for those args only, instead of
 * escaping and failing every other calculation in the same batch; an {@link Error} still propagates.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorBaseFailureIsolationTests {
    @Autowired
    private AutowireCapableBeanFactory beanFactory;

    /**
     * Of three args in one batch, only the nickel-owed one fails, with a {@code CalculateImplException} caused by the
     * exception thrown. The other two, a penny owed from a dollar, succeed with their nine pieces of change, so one
     * failure does not spoil the batch.
     */
    @Test
    public void calculate_runtimeExceptionInImpl_failsOnlyThatArgs_test() {
        final ChangeCalculatorBase changeCalculator = this.createCalculator(() -> {
            throw new MockCalculateImplException();
        });
        final CalculateChangeArgs firstPennyOwed = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_PENNY_VALUE)
                .build()
                ;
        final CalculateChangeArgs nickelOwed = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_NICKEL_VALUE)
                .build()
                ;
        final CalculateChangeArgs secondPennyOwed = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_PENNY_VALUE)
                .build()
                ;
        final List<CalculateChangeArgs> argsList = List.of(firstPennyOwed, nickelOwed, secondPennyOwed);

        final List<CalculateChangeResult> resultList = changeCalculator.calculate(argsList);
        MatcherAssert.assertThat(resultList, hasSize(3));

        /*
         * The first and third lines were actually calculated, so check those.
         *
         * $0.99 change is 3 quarters, 2 dimes, and 4 pennies (9 total).
         */
        for (final CalculateChangeResult succeeded : List.of(resultList.get(0), resultList.get(2))) {
            MatcherAssert.assertThat(succeeded.isSuccessful(), equalTo(true));
            MatcherAssert.assertThat(succeeded.getOutputChangeMultiSet(), hasSize(9));
        }

        final CalculateChangeResult failed = resultList.get(1);
        MatcherAssert.assertThat(failed.isSuccessful(), equalTo(false));
        final List<Throwable> exceptionList = failed.getOutputResultExceptionList();
        MatcherAssert.assertThat(exceptionList, hasSize(2));
        MatcherAssert.assertThat(exceptionList.get(0), instanceOf(ChangeCalculatorBase.CalculateImplException.class));
        MatcherAssert.assertThat(exceptionList.get(1), instanceOf(MockCalculateImplException.class));
    }

    /**
     * An {@link Error} thrown by {@code calculateImpl} is not caught; it reaches the caller of {@code calculate}.
     */
    @Test
    public void calculate_errorInImpl_propagates_test() {
        final ChangeCalculatorBase changeCalculator = this.createCalculator(() -> {
            throw new MockCalculateImplError();
        });
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_NICKEL_VALUE)
                .build()
                ;

        assertThrows(MockCalculateImplError.class, () -> {
            changeCalculator.calculate(args);
        });
    }

    /**
     * Creates a {@link FailOnNickelChangeCalculator} outside the Spring context, so other tests never see it, and
     * injects its {@code @Autowired} fields (its converter, and the validator of {@link ChangeCalculatorBase}) via
     * {@link AutowireCapableBeanFactory#autowireBean(Object)}.
     *
     * @param failure Run for a nickel owed value; a lambda that throws, e.g. {@code () -> { throw new X(); }}.
     *
     * @return The calculator.
     */
    private ChangeCalculatorBase createCalculator(final Runnable failure) {
        final FailOnNickelChangeCalculator changeCalculator = new FailOnNickelChangeCalculator(failure);
        this.beanFactory.autowireBean(changeCalculator);
        return changeCalculator;
    }

    /**
     * Calculates the fewest-pieces change (like {@link ChangeCalculatorFewest}) for every args except a nickel owed
     * value, for which it runs {@code failure} (a lambda that throws).
     * <p>
     * It delegates to {@link PhysicalConverterFewest} instead of extending {@link ChangeCalculatorFewest}, because the
     * concrete calculators are {@code final}.
     */
    private static final class FailOnNickelChangeCalculator extends ChangeCalculatorBase {
        private final Runnable failure;

        @Autowired
        private PhysicalConverterFewest physicalConverter;

        private FailOnNickelChangeCalculator(final Runnable failure) {
            this.failure = failure;
        }

        @Override
        protected CalculateChangeResult calculateImpl(final CalculateChangeArgs args) {
            if (args.getOwed().equals(USD_NICKEL_VALUE)) {
                this.failure.run();
            }
            final CurrencyValue difference = this.calculateDifference(args);
            final SortedMultiSet<PhysicalCurrency> changeMultiSet =
                    this.physicalConverter.convertToPhysicalCurrency(difference);
            return CalculateChangeResult.successful(args, difference, this.getName(), changeMultiSet);
        }

        @Override
        public String getName() {
            return "FAIL_ON_NICKEL";
        }
    }

    private static final class MockCalculateImplException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static final class MockCalculateImplError extends Error {
        private static final long serialVersionUID = 1L;
    }
}
