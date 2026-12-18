package com.example.cashregister.core.physical;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.config.CashRegisterProperties;
import com.example.cashregister.core.money.CurrencyValue;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Currency;

import static com.example.cashregister.core.CurrencyConstantsForTests.USD_CURRENCY;
import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of the {@code checkRepresentation} methods of {@link PhysicalSetMap}, which check that a currency or a
 * {@link CurrencyValue} can be represented with the configured physical currency, and of
 * {@code checkConfiguredCurrency}, which checks that the configured currency has a physical currency set.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class PhysicalSetMapTests {
    @Autowired
    private PhysicalSetMap physicalSetMap;
    @Autowired
    private CashRegisterProperties cashRegisterProperties;

    /**
     * A one-cent USD value can be represented, so no exception is thrown.
     */
    @Test
    public void checkRepresentation_withCurrencyValue_test() {
        assertDoesNotThrow(() -> {
            this.physicalSetMap.checkRepresentation(USD_PENNY_VALUE, this.cashRegisterProperties::getOutputLocale);
        });
    }

    /**
     * An FJD value of 13 units is not a multiple of the smallest FJD piece (the 5-cent coin), so it cannot be paid
     * exactly and a {@code CheckRepresentationNotDivisibleException}
     * is thrown.
     */
    @Test
    public void checkRepresentation_withCurrencyValue_CheckRepresentationNotDivisibleException_test() {
        assertThrows(PhysicalSetMap.CheckRepresentationNotDivisibleException.class, () -> {
            final CurrencyValue currencyValue = CurrencyValue.builder()
                    .currencyCode("FJD")
                    .unitValueAsLong(13)
                    .build()
                    ;
            this.physicalSetMap.checkRepresentation(currencyValue, this.cashRegisterProperties::getOutputLocale);
        });
    }

    /**
     * A {@code null} {@link Currency} is rejected with a {@code CheckRepresentationNullCurrencyException}.
     */
    @Test
    public void checkRepresentation_withCurrency_CheckRepresentationNullCurrencyException_test() {
        assertThrows(PhysicalSetMap.CheckRepresentationNullCurrencyException.class, () -> {
            this.physicalSetMap.checkRepresentation((Currency) null);
        });
    }

    /**
     * A {@code null} {@link CurrencyValue} is rejected with a {@code CheckRepresentationNullCurrencyValueException}.
     */
    @Test
    public void checkRepresentation_withCurrencyValue_CheckRepresentationNullCurrencyValueException_test() {
        assertThrows(PhysicalSetMap.CheckRepresentationNullCurrencyValueException.class, () -> {
            this.physicalSetMap.checkRepresentation((CurrencyValue) null, this.cashRegisterProperties::getOutputLocale);
        });
    }

    /**
     * A currency that has no physical set configured is rejected with a
     * {@code CheckRepresentationCurrencyKeyNotPresentException}.
     */
    @Test
    public void checkRepresentation_withCurrency_CheckRepresentationCurrencyKeyNotPresentException_test() {
        assertThrows(PhysicalSetMap.CheckRepresentationCurrencyKeyNotPresentException.class, () -> {
            this.physicalSetMap.checkRepresentation(CurrencyValue.INVALID_CURRENCY);
        });
    }

    /**
     * A configured currency that has a physical currency set, USD, passes; one that has none, GBP, fails as a
     * configuration error, not invalid input, with a message that names the property to fix.
     */
    @Test
    public void checkConfiguredCurrency_test() {
        assertDoesNotThrow(() -> {
            this.physicalSetMap.checkConfiguredCurrency(USD_CURRENCY);
        });
        final PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException exception = assertThrows(
                PhysicalSetMap.CheckConfiguredCurrencyNoPhysicalSetException.class, () -> {
                    this.physicalSetMap.checkConfiguredCurrency(Currency.getInstance("GBP"));
                });
        MatcherAssert.assertThat(exception.getMessage(), containsString(CashRegisterProperties.CURRENCY_PROPERTY_NAME));
    }

    /**
     * Removes any property overrides, as a safeguard: no test here sets one, but a test added later that does cannot
     * then leak its settings into the tests that run after it.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }
}
