package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link CurrencyValue#add(CurrencyValue)}.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueAddTests {
    /**
     * A USD nickel plus a USD penny is a USD value of 6 units.
     */
    @Test
    public void add_currencyValue_test() {
        final CurrencyValue sum = USD_NICKEL_VALUE.add(USD_PENNY_VALUE);
        final CurrencyValue expected = CurrencyValue.builder()
                .currency(USD_NICKEL_VALUE.getCurrency())
                .unitValueAsLong(6)
                .build()
                ;

        MatcherAssert.assertThat(sum, equalTo(expected));
    }

    /**
     * A {@code null} addend is rejected with an {@code AddCurrencyValueNullAddendException}.
     */
    @Test
    public void add_currencyValue_AddCurrencyValueNullAddendException_test() {
        assertThrows(CurrencyValue.AddCurrencyValueNullAddendException.class, () -> {
            USD_NICKEL_VALUE.add(null);
        });
    }

    /**
     * An addend in another currency (a EUR cent for a USD nickel) is rejected with an
     * {@code AddCurrencyValueDifferentCurrencyException}.
     */
    @Test
    public void add_currencyValue_AddCurrencyValueDifferentCurrencyException_test() {
        assertThrows(CurrencyValue.AddCurrencyValueDifferentCurrencyException.class, () -> {
            USD_NICKEL_VALUE.add(EUR_ONE_CENT_COIN_VALUE);
        });
    }
}
