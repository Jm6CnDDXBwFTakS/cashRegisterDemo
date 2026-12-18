package com.example.cashregister.core.calc;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.UnitValue;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_DOLLAR_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.collection.IsEmptyCollection.empty;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests the behaviour every change calculator shares, once per calculator: {@link ChangeCalculatorFewest},
 * {@link ChangeCalculatorMost} and {@link ChangeCalculatorRandom}. Behaviour that differs, e.g. how many pieces the
 * change is in, stays in each calculator's own test class.
 * <p>
 * Why parameterized: the shared behaviour lives in {@link ChangeCalculatorBase}, so one test, run for each calculator,
 * shows each one keeps it; a calculator added later needs only its class added to each test's {@code @ValueSource}.
 * The calculator is fetched from the Spring context by class: a test-method parameter can be autowired, but the bean
 * wanted here depends on the {@code @ValueSource} class, which autowiring cannot choose by.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorCommonTests {
    /**
     * The test context, to fetch the calculator under test by its class.
     */
    @Autowired
    private ApplicationContext applicationContext;

    /**
     * Exact change (tendered equals owed) is a successful result with no physical currency: a zero change value and an
     * empty change multiset, not an error result, since exact change is a normal sale.
     *
     * @param calculatorClass The calculator under test.
     */
    @ParameterizedTest
    @ValueSource(classes = {ChangeCalculatorFewest.class, ChangeCalculatorMost.class, ChangeCalculatorRandom.class})
    public void calculate_exactChange_test(final Class<? extends ChangeCalculatorBase> calculatorClass) {
        final ChangeCalculatorBase changeCalculator = this.applicationContext.getBean(calculatorClass);
        final CalculateChangeArgs input = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_DOLLAR_VALUE)
                .build()
                ;

        final CalculateChangeResult result = changeCalculator.calculate(input);
        MatcherAssert.assertThat(result.isSuccessful(), equalTo(true));
        MatcherAssert.assertThat(result.getOutputChangeMultiSet(), empty());
        MatcherAssert.assertThat(result.getOutputChangeValue().getUnitValue(), equalTo(UnitValue.valueOf(0)));
    }

    /**
     * Tendering a penny for a nickel charge is not an exception but an unsuccessful result.
     *
     * @param calculatorClass The calculator under test.
     */
    @ParameterizedTest
    @ValueSource(classes = {ChangeCalculatorFewest.class, ChangeCalculatorMost.class, ChangeCalculatorRandom.class})
    public void calculate_tenderedLessThanOwed_test(final Class<? extends ChangeCalculatorBase> calculatorClass) {
        final ChangeCalculatorBase changeCalculator = this.applicationContext.getBean(calculatorClass);
        final CalculateChangeArgs input = CalculateChangeArgs.builder()
                .tendered(USD_PENNY_VALUE)
                .owed(USD_NICKEL_VALUE)
                .build()
                ;

        final CalculateChangeResult result = changeCalculator.calculate(input);
        MatcherAssert.assertThat(result.isSuccessful(), equalTo(false));
        MatcherAssert.assertThat(result.isNotSuccessful(), equalTo(true));
    }
}
