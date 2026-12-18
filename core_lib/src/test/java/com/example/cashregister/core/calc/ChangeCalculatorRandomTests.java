package com.example.cashregister.core.calc;

import com.example.cashregister.core.CurrencyConstantsForTests;
import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_DOLLAR_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@link ChangeCalculatorRandom}. Runs in the Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorRandomTests {
    @Autowired
    private ChangeCalculatorRandom changeCalculator;

    /**
     * Paying one dollar for a one cent item succeeds, and the random change sums to 99 cents.
     */
    @Test
    public void calculate_test() {
        final CalculateChangeArgs input = CalculateChangeArgs.builder()
                .tendered(USD_DOLLAR_VALUE)
                .owed(USD_PENNY_VALUE)
                .build()
                ;

        final CalculateChangeResult result = this.changeCalculator.calculate(input);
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
}
