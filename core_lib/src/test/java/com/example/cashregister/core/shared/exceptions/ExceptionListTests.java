package com.example.cashregister.core.shared.exceptions;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests {@link ExceptionList}.
 */
@SpringBootTest(classes = TestConfig.class)
public class ExceptionListTests {
    /**
     * A list holding two exceptions throws both at once, in the order they were added, so a check reports every
     * problem rather than the first.
     */
    @Test
    public void checkAndThrow_test() {
        final Throwable first = new MockException1();
        final Throwable second = new MockException2();
        final ExceptionList exceptionList = new ExceptionList();
        exceptionList.add(first);
        exceptionList.add(second);

        final ExceptionList.CheckAndThrowCompoundException exception = assertThrows(
                ExceptionList.CheckAndThrowCompoundException.class,
                exceptionList::checkAndThrow);
        MatcherAssert.assertThat(exception.getExceptionList(), contains(first, second));
    }

    /**
     * An empty list throws nothing, so a check that found no problem passes.
     */
    @Test
    public void checkAndThrow_empty_test() {
        final ExceptionList exceptionList = new ExceptionList();

        assertDoesNotThrow(exceptionList::checkAndThrow);
    }

    private static final class MockException1 extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private static final class MockException2 extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }
}
