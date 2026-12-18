package com.example.cashregister.core.shared.exceptions;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import static org.hamcrest.collection.ArrayMatching.arrayContaining;
import static org.hamcrest.collection.IsArrayWithSize.emptyArray;
import static org.hamcrest.core.IsSame.sameInstance;

/**
 * Tests {@link SuppressedExceptions}.
 */
public class SuppressedExceptionsTests {
    /**
     * A different throwable is added as suppressed.
     */
    @Test
    public void add_differentThrowable_added_test() {
        final RuntimeException failure = new RuntimeException("write failed");
        final RuntimeException closeFailure = new RuntimeException("close failed");

        SuppressedExceptions.add(failure, closeFailure);
        MatcherAssert.assertThat(failure.getSuppressed(), arrayContaining(sameInstance(closeFailure)));
    }

    /**
     * The very same throwable is not added, and no {@link IllegalArgumentException} is thrown, which
     * {@link Throwable#addSuppressed(Throwable)} alone would throw.
     */
    @Test
    public void add_sameThrowable_ignored_test() {
        final Error error = new Error("out of memory");

        SuppressedExceptions.add(error, error);
        MatcherAssert.assertThat(error.getSuppressed(), emptyArray());
    }
}
