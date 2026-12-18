package com.example.cashregister.core.shared.exceptions;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;

import static org.hamcrest.collection.IsIterableContainingInOrder.contains;
import static org.hamcrest.core.IsEqual.equalTo;

/**
 * Tests of {@link ErrorOutput}: one exception as type, message and whose fault, and a list of them flattened.
 */
public class ErrorOutputTests {
    /**
     * An invalid input exception: its simple class name, its message, and {@code invalidInput} true.
     */
    @Test
    public void of_invalidInput_test() {
        final ErrorOutput output = ErrorOutput.of(new MockInvalidInputException("owed is negative"));

        final ErrorOutput expected = new ErrorOutput("MockInvalidInputException", "owed is negative", true);
        MatcherAssert.assertThat(output, equalTo(expected));
    }

    /**
     * Any other exception: {@code invalidInput} false; a missing message stays {@code null} rather than failing.
     */
    @Test
    public void of_otherExceptionWithoutMessage_test() {
        final ErrorOutput output = ErrorOutput.of(new IllegalStateException());

        final ErrorOutput expected = new ErrorOutput("IllegalStateException", null, false);
        MatcherAssert.assertThat(output, equalTo(expected));
    }

    /**
     * Compound exceptions, nested too, are replaced by their parts, and an exception met twice is listed once, where
     * it was first met: {@code [A, Compound[B, Compound[C]], B]} gives {@code [A, B, C]}.
     */
    @Test
    public void listOf_compoundsExpandedAndRepeatsDropped_test() {
        final RuntimeException first = new RuntimeException("A");
        final RuntimeException second = new RuntimeException("B");
        final RuntimeException third = new RuntimeException("C");
        final List<Throwable> innerParts = List.of(third);
        final MockCompoundException inner = new MockCompoundException(innerParts);
        final List<Throwable> outerParts = List.of(second, inner);
        final MockCompoundException outer = new MockCompoundException(outerParts);

        final List<Throwable> throwables = List.of(first, outer, second);
        final List<ErrorOutput> outputs = ErrorOutput.listOf(throwables);

        final List<String> messages = outputs
                .stream()
                .map(ErrorOutput::message)
                .toList()
                ;
        MatcherAssert.assertThat(messages, contains("A", "B", "C"));
    }

    /**
     * Two different exception objects with the same type and message are both listed: they may be about different
     * values, so only the same object counts as a repeat.
     */
    @Test
    public void listOf_equalButDistinctExceptions_bothListed_test() {
        final RuntimeException first = new RuntimeException("same");
        final RuntimeException second = new RuntimeException("same");

        final List<Throwable> throwables = List.of(first, second);
        final List<ErrorOutput> outputs = ErrorOutput.listOf(throwables);

        final ErrorOutput expected = new ErrorOutput("RuntimeException", "same", false);
        MatcherAssert.assertThat(outputs, contains(expected, expected));
    }

    /**
     * A concrete invalid input exception, as {@link InvalidInputExceptionBase} is abstract.
     */
    private static final class MockInvalidInputException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        MockInvalidInputException(final String message) {
            super(message);
        }
    }

    /**
     * A concrete compound exception, as {@link CompoundExceptionBase} is abstract.
     */
    private static final class MockCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        MockCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }
}
