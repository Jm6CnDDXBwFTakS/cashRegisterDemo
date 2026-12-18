package com.example.cashregister.core.calc;

import com.example.cashregister.core.CurrencyConstantsForTests;
import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrencyFormat;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Locale;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_DOLLAR_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@link ChangeCalculatorFewest}, which gives change in the fewest physical currency pieces.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorFewestTests {
    @Autowired
    private ChangeCalculatorFewest changeCalculator;

    /**
     * Tendering a dollar for a one cent charge succeeds with 99 cents of change in 9 pieces.
     */
    @Test
    public void calculate_test() {
        final CalculateChangeArgs input = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_PENNY_VALUE)
                .build()
                ;

        final CalculateChangeResult result = this.changeCalculator.calculate(input);
        MatcherAssert.assertThat(result.getOutputChangeMultiSet(), hasSize(9));
        MatcherAssert.assertThat(result.isSuccessful(), equalTo(true));
        MatcherAssert.assertThat(result.isNotSuccessful(), equalTo(false));

        final CurrencyValue actualSum = CurrencySumUtils.sumPhysicalCurrency(result.getOutputChangeMultiSet());
        final CurrencyValue expectedSum = CurrencyValue.builder()
                .currency(CurrencyConstantsForTests.USD_CURRENCY)
                .unitValueAsLong(99)
                .build()
                ;
        MatcherAssert.assertThat(actualSum, equalTo(expectedSum));
    }

    /**
     * Pins the text form of the change, which the Tango change output and the converters' error messages use, via
     * {@link PhysicalCurrencyFormat}: each distinct physical currency as {@code element:count}, largest denomination
     * first, separated by {@code ", "}, as a commons-collections {@code SortedMultiSet} lists them.
     * <p>
     * Example: 99 cents of USD change is 3 quarters, 2 dimes and 4 pennies.
     */
    @Test
    public void calculate_changeToString_test() {
        final CalculateChangeArgs input = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_PENNY_VALUE)
                .build()
                ;

        final CalculateChangeResult result = this.changeCalculator.calculate(input);
        MatcherAssert.assertThat(
                PhysicalCurrencyFormat.format(result.getOutputChangeMultiSet(), Locale.US),
                equalTo("[quarter [$0.25 (USD)]:3, dime [$0.10 (USD)]:2, penny [$0.01 (USD)]:4]"));
    }
}
