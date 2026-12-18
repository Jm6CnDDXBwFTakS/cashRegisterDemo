package com.example.cashregister.core.input;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.money.CurrencyValue;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Iterator;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNull.notNullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link CalculateChangeArgs}: the intentionally invalid args and the validity check.
 */
@SpringBootTest(classes = TestConfig.class)
public class CalculateChangeArgsTests {
    /**
     * Intentionally invalid args start with one exception and are not valid; an exception added later is kept after it,
     * and they stay not valid.
     */
    @Test
    public void createIntentionallyInvalidArgs_test() {
        final CalculateChangeArgs intentionallyInvalidArgs = CalculateChangeArgs.createIntentionallyInvalidArgs();
        MatcherAssert.assertThat(intentionallyInvalidArgs, notNullValue());
        MatcherAssert.assertThat(intentionallyInvalidArgs.getInputArgsExceptionList(), hasSize(1));
        MatcherAssert.assertThat(intentionallyInvalidArgs.isValid(), equalTo(false));

        intentionallyInvalidArgs.addInputArgsException(new AnotherException());
        MatcherAssert.assertThat(intentionallyInvalidArgs.getInputArgsExceptionList(), hasSize(2));

        final Iterator<Throwable> iterator = intentionallyInvalidArgs.getInputArgsExceptionList().iterator();
        final Throwable firstException = iterator.next();
        final Throwable secondException = iterator.next();
        MatcherAssert.assertThat(firstException, instanceOf(CalculateChangeArgs.IntentionallyInvalidArgsException.class));
        MatcherAssert.assertThat(secondException, instanceOf(AnotherException.class));
        MatcherAssert.assertThat(intentionallyInvalidArgs.isValid(), equalTo(false));
    }

    /**
     * Asking before validation is an error, not a silent validation.
     */
    @Test
    public void isValid_IsValidNotValidatedException_test() {
        final CurrencyValue one = CurrencyValue.builder()
                .unitValueAsLong(1)
                .currencyCode("USD")
                .build()
                ;
        final CalculateChangeArgs args = CalculateChangeArgs.builder()
                .owed(one)
                .tendered(one)
                .build()
                ;
        assertThrows(CalculateChangeArgs.IsValidNotValidatedException.class, () -> {
            args.isValid();
        });
    }

    private static final class AnotherException extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
