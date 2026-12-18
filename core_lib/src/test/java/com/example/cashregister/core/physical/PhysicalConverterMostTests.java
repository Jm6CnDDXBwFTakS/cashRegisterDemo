package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencySumUtils;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import com.example.cashregister.core.money.UnitValue;
import org.apache.commons.collections4.SortedMultiSet;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Duration;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

/**
 * Tests of {@link PhysicalConverterMost}. Runs in the Spring context from {@link TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalConverterMostTests {
    @Autowired
    private PhysicalConverterMost physicalConverter;

    /**
     * 171 cents converts to 171 pieces, the most possible, that sum to 171 cents; repeated 1,000 times.
     */
    @Test
    public void convertToPhysicalCurrency_test() {
        final CurrencyValue currencyValue = CurrencyValue.builder()
                .unitValueAsLong(171)
                .currencyCode("USD")
                .build()
                ;

        for (int i = 0; i < 1_000; i++) {
            final SortedMultiSet<PhysicalCurrency> physicalCurrencyMultiSet = this.physicalConverter
                    .convertToPhysicalCurrency(currencyValue);
            final CurrencyValue sum = CurrencySumUtils.sumPhysicalCurrency(physicalCurrencyMultiSet);

            MatcherAssert.assertThat(physicalCurrencyMultiSet, hasSize(171));
            MatcherAssert.assertThat(sum.getUnitValue(), equalTo(UnitValue.valueOf(171)));
        }
    }

    /**
     * $10,000,000 is 10^9 pennies, found with one division; adding one penny at a time would take 10^9 steps.
     * <p>
     * The time limit, 10 seconds, is far more than the fast way needs, so a slow or busy machine, or the JVM warming
     * up, does not fail the test, while the slow way would still take far longer.
     */
    @Test
    public void convertToPhysicalCurrency_largeValue_test() {
        final CurrencyValue currencyValue = FewestPiecesForTests.usd(1_000_000_000L);
        final SortedMultiSet<PhysicalCurrency> pieces = assertTimeoutPreemptively(Duration.ofSeconds(10), () -> {
            return this.physicalConverter.convertToPhysicalCurrency(currencyValue);
        });
        MatcherAssert.assertThat(pieces.size(), equalTo(1_000_000_000));
    }

    /**
     * More pennies than {@link Integer#MAX_VALUE}, the most a multiset can count, throws instead of overflowing.
     */
    @Test
    public void convertToPhysicalCurrency_countTooLarge_test() {
        final CurrencyValue currencyValue = FewestPiecesForTests.usd(Integer.MAX_VALUE + 1L);
        assertThrows(ArithmeticException.class, () -> {
            this.physicalConverter.convertToPhysicalCurrency(currencyValue);
        });
    }
}
