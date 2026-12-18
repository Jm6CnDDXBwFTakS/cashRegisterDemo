package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.EUR_ONE_CENT_COIN_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_NICKEL_VALUE;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_NICKEL_PHYSICAL;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_PENNY_PHYSICAL;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests of {@link CurrencySumUtils}: summing collections of {@link CurrencyValue} and of {@link PhysicalCurrency}, and
 * the exceptions for null, empty and mixed-currency input.
 */
@SpringBootTest(classes = TestConfig.class)
public class CurrencySumUtilsTests {
    private static final CurrencyValue USD_SIX_CENTS_VALUE;

    static {
        USD_SIX_CENTS_VALUE = CurrencyValue.builder()
                .unitValueAsLong(6)
                .currencyCode("USD")
                .build()
                ;
    }

    /**
     * A US penny and a US nickel sum to 6 cents.
     */
    @Test
    public void sumCurrencyValue_test() {
        final Collection<CurrencyValue> currencyValueCollection = Arrays.asList(USD_PENNY_VALUE, USD_NICKEL_VALUE);
        final CurrencyValue actual = CurrencySumUtils.sumCurrencyValue(currencyValueCollection);
        MatcherAssert.assertThat(actual, equalTo(USD_SIX_CENTS_VALUE));
    }

    /**
     * A null collection of values is rejected with a {@link CurrencySumUtils.SumCurrencyValueNullCollectionException}.
     */
    @Test
    public void sumCurrencyValue_SumCurrencyValueNullCollectionException_test() {
        assertThrows(CurrencySumUtils.SumCurrencyValueNullCollectionException.class, () -> {
            CurrencySumUtils.sumCurrencyValue(null);
        });
    }

    /**
     * An empty collection of values is rejected, as it has no currency to sum in.
     */
    @Test
    public void sumCurrencyValue_SumCurrencyValueEmptyCollectionException_test() {
        assertThrows(CurrencySumUtils.SumCurrencyValueEmptyCollectionException.class, () -> {
            CurrencySumUtils.sumCurrencyValue(Collections.emptyList());
        });
    }

    /**
     * Values in different currencies cannot be summed: a US penny and a euro cent are rejected.
     */
    @Test
    public void sumCurrencyValue_SumCurrencyValueCurrencyMismatchException_test() {
        assertThrows(CurrencySumUtils.SumCurrencyValueCurrencyMismatchException.class, () -> {
            final Collection<CurrencyValue> currencyValueCollection = Arrays.asList(
                    USD_PENNY_VALUE, EUR_ONE_CENT_COIN_VALUE);
            CurrencySumUtils.sumCurrencyValue(currencyValueCollection);
        });
    }

    /**
     * A US penny and a US nickel, as physical currency, sum to 6 cents.
     */
    @Test
    public void sumPhysicalCurrency_test() {
        final Collection<PhysicalCurrency> physicalCurrencyCollection = Arrays.asList(
                USD_PENNY_PHYSICAL, USD_NICKEL_PHYSICAL);
        final CurrencyValue actual = CurrencySumUtils.sumPhysicalCurrency(physicalCurrencyCollection);
        MatcherAssert.assertThat(actual, equalTo(USD_SIX_CENTS_VALUE));
    }

    /**
     * A null collection of physical currency is rejected with a {@link
     * CurrencySumUtils.SumPhysicalCurrencyNullCollectionException}.
     */
    @Test
    public void sumPhysicalCurrency_SumPhysicalCurrencyNullCollectionException_test() {
        assertThrows(CurrencySumUtils.SumPhysicalCurrencyNullCollectionException.class, () -> {
            CurrencySumUtils.sumPhysicalCurrency(null);
        });
    }

    /**
     * An empty collection of physical currency is rejected, as it has no currency to sum in.
     */
    @Test
    public void sumPhysicalCurrency_SumPhysicalCurrencyEmptyCollectionException_test() {
        assertThrows(CurrencySumUtils.SumPhysicalCurrencyEmptyCollectionException.class, () -> {
            CurrencySumUtils.sumPhysicalCurrency(Collections.emptyList());
        });
    }

    /**
     * A multiset is summed as each piece's value times its count: 3 nickels and 2 pennies is 17 cents.
     */
    @Test
    public void sumPhysicalCurrency_multiSet_test() {
        final SortedMultiSet<PhysicalCurrency> multiSet = new TreeMultiSet<>();
        multiSet.add(USD_NICKEL_PHYSICAL, 3);
        multiSet.add(USD_PENNY_PHYSICAL, 2);
        final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(multiSet);
        MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(17)));
    }

    /**
     * A multiset with a huge count is summed at once, without a list of every piece: 2,000,000,000 pennies.
     * <p>
     * The time limit, 10 seconds, is far more than the fast way needs, so a slow or busy machine, or the JVM warming
     * up, does not fail the test, while the slow way, a list of every piece (2,000,000,000), would run out of memory.
     */
    @Test
    public void sumPhysicalCurrency_multiSetLargeCount_test() {
        final SortedMultiSet<PhysicalCurrency> multiSet = new TreeMultiSet<>();
        multiSet.add(USD_PENNY_PHYSICAL, 2_000_000_000);
        final CurrencyValue sum = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            return CurrencySumUtils.sumPhysicalCurrency(multiSet);
        });
        MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(2_000_000_000L)));
    }
}
