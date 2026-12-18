package com.example.cashregister.core.money;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.hamcrest.StringDescription;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Locale;

import static com.example.cashregister.core.CurrencyValueConstantsForTests.USD_PENNY_VALUE;
import static com.example.cashregister.core.PhysicalConstantsForTests.USD_PENNY_PHYSICAL;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests of {@link NoArgToStringCheck}.
 */
@SpringBootTest(classes = TestConfig.class)
public class NoArgToStringCheckTests {
    /**
     * Called by application code (this test class is in {@code com.example.cashregister.core.money}), the no-argument
     * toString() of a currency value fails, naming the caller.
     */
    @Test
    public void check_currencyValueCalledByApplication_test() {
        final NoArgToStringCheck.CheckCalledByApplicationException exception = NoArgToStringCheckForTests.withCheck(true, () -> {
            return assertThrows(NoArgToStringCheck.CheckCalledByApplicationException.class, () -> {
                USD_PENNY_VALUE.toString();
            });
        });
        MatcherAssert.assertThat(exception.getMessage(), containsString(NoArgToStringCheckTests.class.getName()));
        MatcherAssert.assertThat(exception.getMessage(), containsString(CurrencyValue.class.getName()));
    }

    /**
     * The same for a physical currency.
     */
    @Test
    public void check_physicalCurrencyCalledByApplication_test() {
        final NoArgToStringCheck.CheckCalledByApplicationException exception = NoArgToStringCheckForTests.withCheck(true, () -> {
            return assertThrows(NoArgToStringCheck.CheckCalledByApplicationException.class, () -> {
                USD_PENNY_PHYSICAL.toString();
            });
        });
        MatcherAssert.assertThat(exception.getMessage(), containsString(PhysicalCurrency.class.getName()));
    }

    /**
     * Called by a test framework, here Hamcrest describing a value as it does for a failed assertion, it is allowed.
     */
    @Test
    public void check_calledByTestFramework_test() {
        final String description = NoArgToStringCheckForTests.withCheck(true, () -> {
            return new StringDescription()
                    .appendValue(USD_PENNY_VALUE)
                    .toString();
        });
        MatcherAssert.assertThat(description, equalTo("<" + USD_PENNY_VALUE.toString(Locale.getDefault(Locale.Category.FORMAT)) + ">"));
    }

    /**
     * With the check off, as when the applications run, application code may call it.
     */
    @Test
    public void check_off_test() {
        final String string = NoArgToStringCheckForTests.withCheck(false, () -> {
            return USD_PENNY_VALUE.toString();
        });
        MatcherAssert.assertThat(string, equalTo(USD_PENNY_VALUE.toString(Locale.getDefault(Locale.Category.FORMAT))));
    }
}
