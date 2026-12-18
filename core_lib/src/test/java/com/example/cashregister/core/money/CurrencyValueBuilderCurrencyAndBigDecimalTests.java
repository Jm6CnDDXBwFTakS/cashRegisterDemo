package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of the argument checks of {@code currencyAndBigDecimal} on the {@link CurrencyValue} builder.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueBuilderCurrencyAndBigDecimalTests {
    /**
     * A {@code null} currency is rejected with a {@link UnitValue.ValueOfCurrencyNullException}.
     */
    @Test
    public void currencyAndBigDecimal_ValueOfCurrencyNullException_test() {
        assertThrows(UnitValue.ValueOfCurrencyNullException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimal(null, BigDecimal.ONE);
        });
    }

    /**
     * A {@code null} {@link java.math.BigDecimal} is rejected with a {@link UnitValue.ValueOfBigDecimalNullException}.
     */
    @Test
    public void currencyAndBigDecimal_ValueOfBigDecimalNullException_test() {
        assertThrows(UnitValue.ValueOfBigDecimalNullException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimal(USD_CURRENCY, null);
        });
    }

    /**
     * A negative {@link java.math.BigDecimal}, here -1, is rejected with a
     * {@link UnitValue.ValueOfBigDecimalNegativeException}.
     */
    @Test
    public void currencyAndBigDecimal_ValueOfBigDecimalNegativeException_test() {
        assertThrows(UnitValue.ValueOfBigDecimalNegativeException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimal(USD_CURRENCY, BigDecimal.ONE.negate());
        });
    }
}
