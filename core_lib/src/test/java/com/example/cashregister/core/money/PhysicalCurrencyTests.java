package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;
import java.util.Locale;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.EUR_ONE_CENT_COIN_PHYSICAL;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_NICKEL_PHYSICAL;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_PENNY_PHYSICAL;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsNot.not;

/**
 * Tests of {@link PhysicalCurrency}: its natural order, its equality, and its text form.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalCurrencyTests {
    /**
     * Physical currency sorts from high unit value to low: two pennies compare as 0, a penny to a nickel as 1, and a
     * nickel to a penny as -1.
     */
    @Test
    public void compareTo_test() {
        final PhysicalCurrency penny1 = USD_PENNY_PHYSICAL;
        final PhysicalCurrency penny2 = USD_PENNY_PHYSICAL;
        final PhysicalCurrency nickel = USD_NICKEL_PHYSICAL;

        final int shouldBeZero = penny1.compareTo(penny2);
        final int shouldBeOne = penny1.compareTo(nickel);
        final int shouldBeNegativeOne = nickel.compareTo(penny1);

        MatcherAssert.assertThat(shouldBeZero, equalTo(0));
        MatcherAssert.assertThat(shouldBeOne, equalTo(1));
        MatcherAssert.assertThat(shouldBeNegativeOne, equalTo(- 1));
    }

    /**
     * Two pieces with the same currency value are equal, with the same hash code, whatever their names: the name is
     * only a label.
     */
    @Test
    public void equals_sameValueDifferentName_test() {
        final PhysicalCurrency cent = PhysicalCurrency.builder()
                .currencyValue(USD_PENNY_VALUE)
                .name("cent")
                .build()
                ;

        MatcherAssert.assertThat(cent, equalTo(USD_PENNY_PHYSICAL));
        MatcherAssert.assertThat(cent.hashCode(), equalTo(USD_PENNY_PHYSICAL.hashCode()));
    }

    /**
     * Pieces with different currency values are not equal: a different amount in the same currency (penny and
     * nickel), or the same amount in another currency (one US cent and one euro cent).
     */
    @Test
    public void equals_differentValue_test() {
        MatcherAssert.assertThat(USD_PENNY_PHYSICAL, not(equalTo(USD_NICKEL_PHYSICAL)));
        MatcherAssert.assertThat(USD_PENNY_PHYSICAL, not(equalTo(EUR_ONE_CENT_COIN_PHYSICAL)));
    }

    /**
     * For pieces of the same currency, compareTo gives 0 exactly when equals is true, as {@link Comparable} recommends
     * and the sorted change multisets rely on.
     */
    @Test
    public void compareTo_consistentWithEquals_test() {
        final PhysicalCurrency cent = PhysicalCurrency.builder()
                .currencyValue(USD_PENNY_VALUE)
                .name("cent")
                .build()
                ;
        final List<PhysicalCurrency> pieces = List.of(USD_PENNY_PHYSICAL, cent, USD_NICKEL_PHYSICAL);

        for (final PhysicalCurrency left : pieces) {
            for (final PhysicalCurrency right : pieces) {
                final boolean comparesAsZero = left.compareTo(right) == 0;
                final String reason = left.toString(Locale.US) + " vs " + right.toString(Locale.US);
                MatcherAssert.assertThat(reason, comparesAsZero, equalTo(left.equals(right)));
            }
        }
    }

    /**
     * The no-argument toString() formats in the JVM's default format locale, here German; it is called with
     * {@link NoArgToStringCheck} off, as application code may not call it.
     */
    @Test
    public void toString_test() {
        final String actual = NoArgToStringCheckForTests.withDefaultLocale(Locale.GERMANY, () -> {
            return USD_PENNY_PHYSICAL.toString();
        });
        MatcherAssert.assertThat(actual, equalTo(USD_PENNY_PHYSICAL.toString(Locale.GERMANY)));
    }

    /**
     * A physical US penny written in de-DE is {@code "penny [0,01 $ (USD)]"}, with a no-break space (U+00A0) before
     * {@code $}.
     */
    @Test
    public void toString_withLocale_test() {
        final String actual = USD_PENNY_PHYSICAL.toString(Locale.GERMANY);
        MatcherAssert.assertThat(actual, equalTo("penny [0,01 $ (USD)]"));
    }
}
