package com.example.cashregister.core.shared.exceptions;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.Description;
import org.hamcrest.MatcherAssert;
import org.hamcrest.StringDescription;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Collections;

import static com.example.cashregister.core.shared.exceptions.OnlyOneException.ForCollectionOfThrowable.collectionOfThrowableOnlyOneException;
import static com.example.cashregister.core.shared.exceptions.OnlyOneException.ForCompoundException.compoundExceptionOnlyOneException;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of the matchers of {@link OnlyOneException}, for the parts the other tests do not reach: their descriptions,
 * and matching an empty collection.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class OnlyOneExceptionMatcherTests {
    /**
     * {@link OnlyOneException.ForCompoundException#describeTo(Description)} says what the matcher expects, naming the
     * expected exception class; Hamcrest shows this text when an assertion with the matcher fails.
     */
    @Test
    public void compoundExceptionOnlyOneException_describeTo_test() {
        final String description = StringDescription.toString(compoundExceptionOnlyOneException(Throwable.class));
        MatcherAssert.assertThat(
                description,
                equalTo("CompoundExceptionBase contains only one exception, and the exception is of type "
                        + "<class java.lang.Throwable>"));
    }

    /**
     * {@link OnlyOneException.ForCollectionOfThrowable#describeTo(Description)} says what the matcher expects, naming
     * the expected exception class; Hamcrest shows this text when an assertion with the matcher fails.
     */
    @Test
    public void collectionOfThrowableOnlyOneException_describeTo_test() {
        final String description = StringDescription.toString(collectionOfThrowableOnlyOneException(Throwable.class));
        MatcherAssert.assertThat(
                description,
                equalTo("Collection<Throwable> contains only one exception, and the exception is of type "
                        + "<class java.lang.Throwable>"));
    }

    /**
     * Runs the {@link OnlyOneException.ForCollectionOfThrowable#matches(Object)} method.
     */
    @Test
    public void matches_test() {
        final OnlyOneException.ForCollectionOfThrowable matcher = collectionOfThrowableOnlyOneException(Throwable.class);
        final boolean actual = matcher.matches(Collections.emptyList());
        MatcherAssert.assertThat(actual, equalTo(false));
    }
}
