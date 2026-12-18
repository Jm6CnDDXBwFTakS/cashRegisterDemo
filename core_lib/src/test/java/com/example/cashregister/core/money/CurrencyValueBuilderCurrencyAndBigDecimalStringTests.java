package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Locale;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@code CurrencyValue.CurrencyValueBuilder#currencyAndBigDecimalString}: building a value from a currency
 * and an amount string parsed in a locale, and the exceptions for invalid arguments.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueBuilderCurrencyAndBigDecimalStringTests {
    /**
     * USD and the en-US string {@code "0.05"} build the same value as a US nickel.
     */
    @Test
    public void currencyAndBigDecimalString_test() {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .currencyAndBigDecimalString(USD_CURRENCY, "0.05", Locale.US)
                .build()
                ;
        MatcherAssert.assertThat(currencyValue, notNullValue());
        MatcherAssert.assertThat(currencyValue, equalTo(USD_NICKEL_VALUE));
    }

    /**
     * A null currency is rejected with a {@code CurrencyAndBigDecimalStringNullCurrencyException}.
     */
    @Test
    public void currencyAndBigDecimalString_CurrencyAndBigDecimalStringNullCurrencyException_test() {
        assertThrows(CurrencyValue.CurrencyValueBuilder.CurrencyAndBigDecimalStringNullCurrencyException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimalString(null, "1.0", Locale.US);
        });
    }

    /**
     * A blank amount string, i.e. {@code null}, empty, or only whitespace such as a space or a tab, is rejected as
     * blank before it is parsed.
     *
     * @param bigDecimalString The blank amount string.
     */
    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    public void currencyAndBigDecimalString_blankAmount_CurrencyAndBigDecimalStringBlankBigDecimalException_test(
            final String bigDecimalString) {
        assertThrows(CurrencyValue.CurrencyValueBuilder.CurrencyAndBigDecimalStringBlankBigDecimalException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimalString(USD_CURRENCY, bigDecimalString, Locale.US);
        });
    }

    /**
     * A null locale is rejected with a {@code CurrencyAndBigDecimalStringNullLocaleException}.
     */
    @Test
    public void currencyAndBigDecimalString_CurrencyAndBigDecimalStringNullLocaleException_test() {
        assertThrows(CurrencyValue.CurrencyValueBuilder.CurrencyAndBigDecimalStringNullLocaleException.class, () -> {
            CurrencyValue.builder().currencyAndBigDecimalString(USD_CURRENCY, "1.0", null);
        });
    }
}
