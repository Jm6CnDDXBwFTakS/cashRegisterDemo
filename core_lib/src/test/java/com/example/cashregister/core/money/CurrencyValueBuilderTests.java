package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.concurrent.ThreadLocalRandom;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of the {@link CurrencyValue} builder. Runs in the Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueBuilderTests {
    /**
     * {@code unitValueAsLong} sets the unit value; a random value from 1 to 99,999 USD cents reads back unchanged.
     */
    @Test
    public void unitValueAsLong_test() {
        final long randomLong = ThreadLocalRandom.current().nextLong(1, 100_000);

        final CurrencyValue actual = CurrencyValue.builder()
                .currency(USD_CURRENCY)
                .unitValueAsLong(randomLong)
                .build()
                ;

        MatcherAssert.assertThat(actual.getCurrency(), equalTo(USD_CURRENCY));
        MatcherAssert.assertThat(actual.getUnitValue(), equalTo(UnitValue.valueOf(randomLong)));
    }

    /**
     * {@code currencyCode("USD")} gives the same currency as the USD constant.
     */
    @Test
    public void currencyCode_test() {
        final long unitValue = 1;
        final CurrencyValue actual = CurrencyValue.builder()
                .currencyCode("USD")
                .unitValueAsLong(unitValue)
                .build()
                ;

        MatcherAssert.assertThat(actual.getCurrency(), equalTo(USD_CURRENCY));
        MatcherAssert.assertThat(actual.getUnitValue(), equalTo(UnitValue.valueOf(unitValue)));
    }
}
