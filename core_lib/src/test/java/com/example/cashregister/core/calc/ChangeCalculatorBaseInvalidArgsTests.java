package com.example.cashregister.core.calc;

import com.example.cashregister.core.TestConfig;
import com.example.cashregister.core.input.CalculateChangeArgs;
import com.example.cashregister.core.shared.exceptions.InvalidInputExceptionBase;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.hamcrest.core.IsInstanceOf.instanceOf;

/**
 * Tests of the exception {@link ChangeCalculatorBase#calculate(CalculateChangeArgs)} puts first in the result of
 * invalid args: any invalid input among the reasons makes it an
 * {@link ChangeCalculatorBase.InvalidCalculateChangeArgsException}, otherwise it is an
 * {@link ChangeCalculatorBase.InvalidCalculateChangeArgsFailureException}.
 * <p>
 * Uses {@link com.example.cashregister.core.TestConfig}.
 */
@SpringBootTest(classes = TestConfig.class)
public class ChangeCalculatorBaseInvalidArgsTests {
    @Autowired
    private ChangeCalculatorFewest changeCalculator;

    /**
     * Only reasons that are not the user's fault: a failure.
     */
    @Test
    public void calculate_noInvalidInput_InvalidCalculateChangeArgsFailureException_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
        final CalculateChangeResult result = this.changeCalculator.calculate(args);
        MatcherAssert.assertThat(
                result.getOutputResultExceptionList().getFirst(),
                instanceOf(ChangeCalculatorBase.InvalidCalculateChangeArgsFailureException.class));
    }

    /**
     * One invalid input among other reasons: invalid input, since the user has to fix it first.
     */
    @Test
    public void calculate_someInvalidInput_InvalidCalculateChangeArgsException_test() {
        final CalculateChangeArgs args = CalculateChangeArgs.createIntentionallyInvalidArgs();
        final IllegalArgumentException parseFailure = new IllegalArgumentException("not a number");
        args.addInputArgsException(
                new ParseFailureException(parseFailure));
        final CalculateChangeResult result = this.changeCalculator.calculate(args);
        MatcherAssert.assertThat(
                result.getOutputResultExceptionList().getFirst(),
                instanceOf(ChangeCalculatorBase.InvalidCalculateChangeArgsException.class));
    }

    /**
     * Stands for a parser's reason that is invalid input, like its reason for an owed value that is not a number.
     */
    private static final class ParseFailureException extends InvalidInputExceptionBase {
        private static final long serialVersionUID = 1L;

        ParseFailureException(final Throwable cause) {
            super("could not parse the owed value", cause);
        }
    }
}
