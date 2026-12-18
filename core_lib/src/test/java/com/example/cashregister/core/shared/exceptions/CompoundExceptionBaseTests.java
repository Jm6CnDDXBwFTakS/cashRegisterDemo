package com.example.cashregister.core.shared.exceptions;

import com.example.cashregister.core.TestConfig;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.StringContains.containsString;

/**
 * Tests of {@link CompoundExceptionBase}, through a small concrete subclass.
 */
@SpringBootTest(classes = TestConfig.class)
public class CompoundExceptionBaseTests {
    /**
     * A concrete subclass for these tests, as {@link CompoundExceptionBase} is abstract.
     */
    private static final class TestCompoundException extends CompoundExceptionBase {
        private static final long serialVersionUID = 1L;

        private TestCompoundException(final Collection<Throwable> throwableCollection) {
            super(throwableCollection);
        }
    }

    /**
     * A compound of 100 exceptions keeps all of them, has the message {@code "100 exception(s) occurred"}, and its
     * text form contains the message of every one.
     */
    @Test
    public void toString_test() {
        final int count = 100;
        final List<String> uuidList = Stream
                .generate(UUID::randomUUID)
                .limit(count)
                .map(UUID::toString)
                .collect(Collectors.toUnmodifiableList())
                ;
        final List<Throwable> listOfThrowable = uuidList
                .stream()
                .map(RuntimeException::new)
                .collect(Collectors.toUnmodifiableList())
                ;

        final CompoundExceptionBase compoundException = new TestCompoundException(listOfThrowable);
        MatcherAssert.assertThat(compoundException.getExceptionList(), hasSize(count));
        MatcherAssert.assertThat(compoundException.getMessage(), equalTo(count + " exception(s) occurred"));

        final String toString = compoundException.toString();
        for (final String uuid : uuidList) {
            MatcherAssert.assertThat(toString, containsString(uuid));
        }
    }
}
