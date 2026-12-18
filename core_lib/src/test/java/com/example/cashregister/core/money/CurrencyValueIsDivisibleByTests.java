package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigInteger;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.EUR_ONE_CENT_COIN_PHYSICAL;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests of the {@code isDivisibleBy} overloads of {@link CurrencyValue}: the divisible case, the remainder case, and
 * the argument checks.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueIsDivisibleByTests {
    /**
     * A count of minor units: 0.05 USD is 5 cents, which 5 divides and 3 does not; e.g. the Tango calculator asks this
     * of the owed value and its random change divisor.
     */
    @Test
    public void isDivisibleByBigInteger_divisibleAndNot_test() {
        assertTrue(USD_NICKEL_VALUE.isDivisibleBy(BigInteger.valueOf(5)));
        assertFalse(USD_NICKEL_VALUE.isDivisibleBy(BigInteger.valueOf(3)));
    }

    /**
     * A {@code null} {@link java.math.BigInteger} divisor is rejected with an
     * {@code IsDivisibleByBigIntegerNullDivisorException}.
     */
    @Test
    public void isDivisibleByBigInteger_IsDivisibleByBigIntegerNullDivisorException_test() {
        assertThrows(CurrencyValue.IsDivisibleByBigIntegerNullDivisorException.class, () -> {
            USD_PENNY_VALUE.isDivisibleBy((BigInteger) null);
        });
    }

    /**
     * A {@code null} {@link CurrencyValue} divisor is rejected with an
     * {@code IsDivisibleByCurrencyValueNullDivisorException}.
     */
    @Test
    public void isDivisibleBy_currencyValue_IsDivisibleByCurrencyValueNullDivisorException_test() {
        assertThrows(CurrencyValue.IsDivisibleByCurrencyValueNullDivisorException.class, () -> {
            USD_PENNY_VALUE.isDivisibleBy((CurrencyValue) null);
        });
    }

    /**
     * A {@link CurrencyValue} divisor in another currency (a EUR cent for a USD penny) is rejected with an
     * {@code IsDivisibleByCurrencyValueDifferentCurrencyException}.
     */
    @Test
    public void isDivisibleBy_currencyValue_IsDivisibleByCurrencyValueDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.IsDivisibleByCurrencyValueDifferentCurrencyException.class, () -> {
            USD_PENNY_VALUE.isDivisibleBy(EUR_ONE_CENT_COIN_VALUE);
        });
    }

    /**
     * A {@code null} {@link PhysicalCurrency} divisor is rejected with an
     * {@code IsDivisibleByPhysicalCurrencyNullDivisorException}.
     */
    @Test
    public void isDivisibleBy_physicalCurrency_IsDivisibleByPhysicalCurrencyNullDivisorException_test() {
        assertThrows(CurrencyValue.IsDivisibleByPhysicalCurrencyNullDivisorException.class, () -> {
            USD_PENNY_VALUE.isDivisibleBy((PhysicalCurrency) null);
        });
    }

    /**
     * A {@link PhysicalCurrency} divisor in another currency (a EUR cent coin for a USD penny) is rejected with an
     * {@code IsDivisibleByCurrencyValueDifferentCurrencyException}, as for a currency value divisor.
     */
    @Test
    public void isDivisibleBy_physicalCurrency_IsDivisibleByCurrencyValueDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.IsDivisibleByCurrencyValueDifferentCurrencyException.class, () -> {
            USD_PENNY_VALUE.isDivisibleBy(EUR_ONE_CENT_COIN_PHYSICAL);
        });
    }
}
