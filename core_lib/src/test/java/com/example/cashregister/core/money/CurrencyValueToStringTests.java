package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Locale;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringEndsWith.endsWith;
import static org.hamcrest.core.StringStartsWith.startsWith;

/**
 * Tests {@code CurrencyValue.toString}, with and without a locale.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencyValueToStringTests {
    /**
     * The no-argument toString() formats in the JVM's default format locale, here German, whatever the configured
     * output locale; it is called with {@link NoArgToStringCheck} off, as application code may not call it.
     */
    @Test
    public void toString_test() {
        final String actual = NoArgToStringCheckForTests.withDefaultLocale(Locale.GERMANY, () -> {
            return USD_PENNY_VALUE.toString();
        });
        MatcherAssert.assertThat(actual, equalTo(USD_PENNY_VALUE.toString(Locale.GERMANY)));
    }

    /**
     * A locale formats the value: German writes a US cent as {@code "0,01 $ (USD)"}, with a no-break space (U+00A0)
     * before {@code $}.
     */
    @Test
    public void toStringWithLocale_test() {
        final String actual = USD_PENNY_VALUE.toString(Locale.GERMANY);
        MatcherAssert.assertThat(actual, equalTo("0,01 $ (USD)"));
    }

    /**
     * The currency, not the locale, decides how many decimals are shown: JPY has none, so en-US, whose own currency
     * has 2, writes 900 yen without ".00".
     */
    @Test
    public void toStringWithLocale_noMinorUnit_test() {
        final CurrencyValue yen = valueOf("JPY", 900);
        MatcherAssert.assertThat(yen.toString(Locale.US), equalTo("¥900 (JPY)"));
    }

    /**
     * KWD has 3 decimals, so en-US writes all 3 instead of rounding to its own 2: 1.235 KWD, not "KWD1.24", and the
     * 5 fils coin's 0.005 KWD, not "KWD0.00".
     */
    @Test
    public void toStringWithLocale_threeDecimals_test() {
        MatcherAssert.assertThat(valueOf("KWD", 1235).toString(Locale.US), equalTo("KWD1.235 (KWD)"));
        MatcherAssert.assertThat(valueOf("KWD", 5).toString(Locale.US), equalTo("KWD0.005 (KWD)"));
    }

    /**
     * The locale still decides the decimal mark and the symbol's place: German writes a comma and the code after the
     * number.
     */
    @Test
    public void toStringWithLocale_threeDecimals_otherLocale_test() {
        final String actual = valueOf("KWD", 1235).toString(Locale.GERMANY);
        MatcherAssert.assertThat(actual, startsWith("1,235"));
        MatcherAssert.assertThat(actual, endsWith("KWD (KWD)"));
    }

    /**
     * A currency without a fixed minor unit, such as XXX ("no currency"), is written in whole units: 5 units is 5,
     * with no decimals. Moving the decimal point by its fraction digits, -1, would write it as 50, ten times too
     * large.
     */
    @Test
    public void toStringWithLocale_noFixedMinorUnit_test() {
        final String actual = valueOf("XXX", 5).toString(Locale.US);
        MatcherAssert.assertThat(actual, equalTo("¤5 (XXX)"));
    }

    /**
     * Builds a currency value from a currency code and a count of minor units.
     *
     * @param currencyCode The ISO 4217 code, e.g. {@code "KWD"}.
     * @param units The value in minor units, e.g. {@code 1235} fils.
     *
     * @return The currency value.
     */
    private static CurrencyValue valueOf(final String currencyCode, final long units) {
        return CurrencyValue.builder()
                .currencyCode(currencyCode)
                .unitValueAsLong(units)
                .build()
                ;
    }
}
