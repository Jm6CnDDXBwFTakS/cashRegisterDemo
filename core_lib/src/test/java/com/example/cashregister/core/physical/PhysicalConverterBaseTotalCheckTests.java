package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencyValue;
import com.example.cashregister.core.money.PhysicalCurrency;
import org.apache.commons.collections4.MultiSetUtils;
import org.apache.commons.collections4.SortedMultiSet;
import org.apache.commons.collections4.multiset.TreeMultiSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests the total check in {@link PhysicalConverterBase#convertToPhysicalCurrency(CurrencyValue)}: the pieces a
 * converter returns must add up to exactly the value it was asked to convert, or
 * {@link PhysicalConverterBase.ConvertToPhysicalCurrencyTotalMismatchException} is thrown, so that a converter bug can
 * never silently return wrong change.
 * <p>
 * The happy path (pieces that add up) is covered by every other converter test.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalConverterBaseTotalCheckTests {
    /**
     * $0.06, which the fewest-pieces converter makes as a nickel and a penny.
     */
    private static final CurrencyValue SIX_CENTS = CurrencyValue.builder()
            .unitValueAsLong(6)
            .currencyCode("USD")
            .build()
            ;

    @Autowired
    private AutowireCapableBeanFactory beanFactory;

    @Autowired
    private PhysicalConverterFewest physicalConverterFewest;

    /**
     * A converter which drops one piece (the nickel) returns $0.01 for $0.06; that is short change.
     */
    @Test
    public void convertToPhysicalCurrency_shortChange_ConvertToPhysicalCurrencyTotalMismatchException_test() {
        final PhysicalConverterBase physicalConverter = this.createConverter((final CurrencyValue currencyValue) -> {
            final SortedMultiSet<PhysicalCurrency> correct =
                    this.physicalConverterFewest.convertToPhysicalCurrency(currencyValue);
            final SortedMultiSet<PhysicalCurrency> shortChange = new TreeMultiSet<>(correct);
            final PhysicalCurrency largestPiece = correct.iterator().next();
            shortChange.remove(largestPiece, 1);
            return shortChange;
        });

        assertThrows(PhysicalConverterBase.ConvertToPhysicalCurrencyTotalMismatchException.class, () -> {
            physicalConverter.convertToPhysicalCurrency(SIX_CENTS);
        });
    }

    /**
     * No pieces at all add up to zero, not to $0.06.
     */
    @Test
    public void convertToPhysicalCurrency_noPieces_ConvertToPhysicalCurrencyTotalMismatchException_test() {
        final PhysicalConverterBase physicalConverter = this.createConverter((final CurrencyValue _) -> {
            return MultiSetUtils.emptySortedMultiSet();
        });

        assertThrows(PhysicalConverterBase.ConvertToPhysicalCurrencyTotalMismatchException.class, () -> {
            physicalConverter.convertToPhysicalCurrency(SIX_CENTS);
        });
    }

    /**
     * Creates a {@link FunctionPhysicalConverter} outside the Spring context, so other tests never see it, and injects
     * the {@code @Autowired} fields of {@link PhysicalConverterBase}, the {@link PhysicalSetMap} and the
     * {@link com.example.cashregister.core.config.CashRegisterProperties} (whose output locale the representation
     * check and the mismatch message use), via {@link AutowireCapableBeanFactory#autowireBean(Object)}.
     *
     * @param impl The conversion to use; e.g. {@code (value) -> { return MultiSetUtils.emptySortedMultiSet(); }}.
     *
     * @return The converter.
     */
    private PhysicalConverterBase createConverter(
            final Function<CurrencyValue, SortedMultiSet<PhysicalCurrency>> impl) {
        final FunctionPhysicalConverter physicalConverter = new FunctionPhysicalConverter(impl);
        this.beanFactory.autowireBean(physicalConverter);
        return physicalConverter;
    }

    /**
     * A converter whose conversion is the provided function, so each test can supply a deliberately wrong one.
     */
    private static final class FunctionPhysicalConverter extends PhysicalConverterBase {
        private final Function<CurrencyValue, SortedMultiSet<PhysicalCurrency>> impl;

        private FunctionPhysicalConverter(final Function<CurrencyValue, SortedMultiSet<PhysicalCurrency>> impl) {
            this.impl = impl;
        }

        @Override
        protected SortedMultiSet<PhysicalCurrency> convertToPhysicalCurrencyImpl(final CurrencyValue currencyValue) {
            return this.impl.apply(currencyValue);
        }
    }
}
