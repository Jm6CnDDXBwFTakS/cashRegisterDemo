package com.example.cashregister.app.repl;

import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.io.InputStream;

import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;

/**
 * Runs the REPL over {@code bad_input.txt}, which mistypes the currency, the owed value, and the calculator before
 * entering good values, and then ends without {@code /exit}.
 * <p>
 * Each mistake is reported as an {@code " E: "} line and asked again, the calculation then succeeds, and the end of
 * the input exits the REPL like {@code /exit}.
 */
@SpringBootTest(classes = ReplRunnerBadInputTests.InputConfig.class)
public class ReplRunnerBadInputTests extends ReplRunnerTestsBase {
    /**
     * Bad input is reported with {@code " E: "} lines and asked again: a bad currency code {@code XYZ}, then the
     * owed value {@code abc}, whose message has several lines, then the unknown calculator {@code BOGUS}. The valid
     * values that follow are accepted, the calculation succeeds, and the end of the input is signalled with
     * {@link ReplInputOutput.ReadLineEndOfInputException}.
     */
    @Test
    public void runUntilExit_badInputIsAskedAgain_test() {
        final ReplInputOutput.ExitInterruptExceptionBase exit = this.completeRepl.runUntilExit();
        MatcherAssert.assertThat(exit, instanceOf(ReplInputOutput.ReadLineEndOfInputException.class));
        final String output = this.output();
        MatcherAssert.assertThat(output, containsString(" E: not a currency code: XYZ"));
        MatcherAssert.assertThat(
                output,
                containsString(" E:   The input currency code: \"XYZ\" is not a valid ISO 4217 code"));
        MatcherAssert.assertThat(output, containsString(" I: currency set to EUR"));
        /* the owed abc: a message of several lines, each line with its own " E: " prefix, and no blank line after */
        final String owedError = String.join(
                System.lineSeparator(),
                " E: could not parse a number from the start of the string",
                " E:  bigDecimalString => abc",
                " E:  locale => en_US");
        MatcherAssert.assertThat(output, containsString(owedError));
        MatcherAssert.assertThat(output, not(containsString(System.lineSeparator() + System.lineSeparator())));
        MatcherAssert.assertThat(output, containsString(" I: owed set to "));
        final String unknownCalculator =
                " E: unknown change calculator: BOGUS; available: [FEWEST, MOST, RANDOM, TANGO]";
        MatcherAssert.assertThat(output, containsString(unknownCalculator));
        MatcherAssert.assertThat(output, containsString(" I: change calculator set to MOST"));
        MatcherAssert.assertThat(output, containsString(" OK: "));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from {@code bad_input.txt} and the
     * output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code bad_input.txt}: a mistyped currency ({@code XYZ}) then EUR, blank lines that keep both
         * locales, a mistyped owed value ({@code abc}) then 1.00, tendered 2.00, and an unknown calculator
         * ({@code BOGUS}) then MOST; it ends without {@code /exit}.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource("bad_input.txt");
        }
    }
}
