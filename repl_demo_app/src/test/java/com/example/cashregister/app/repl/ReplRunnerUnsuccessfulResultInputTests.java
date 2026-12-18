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
import static org.hamcrest.core.StringContains.containsString;

/**
 * Runs the REPL over {@code unsuccessful_result_input.txt}, whose owed value is more than its tendered value, so the
 * change calculation is unsuccessful.
 * <p>
 * The REPL reports the {@link ReplWorkflowRunner.UnsuccessfulResultException} and starts the next round, instead of
 * ending; the input then exits with {@code /exit}.
 */
@SpringBootTest(classes = ReplRunnerUnsuccessfulResultInputTests.InputConfig.class)
public class ReplRunnerUnsuccessfulResultInputTests extends ReplRunnerTestsBase {
    /**
     * The REPL prints the unsuccessful result as indented error lines, then prompts again for a currency code instead
     * of ending; the input then exits through {@code /exit}.
     */
    @Test
    public void runUntilExit_reportsUnsuccessfulResultAndContinues_test() {
        final ReplInputOutput.ExitInterruptExceptionBase exit = this.completeRepl.runUntilExit();
        MatcherAssert.assertThat(exit, instanceOf(ReplInputOutput.CheckExitException.class));
        final String output = this.output();
        final String errorLines = String.join(
                System.lineSeparator(),
                " E: calculate change result was unsuccessful",
                " E:   calculate change args are invalid",
                " E:     the tendered value must not be less than the owed value");
        MatcherAssert.assertThat(output, containsString(errorLines));
        final String nextRoundPrompt = "Enter currency code [current: EUR] -> ";
        MatcherAssert.assertThat(output, containsString(nextRoundPrompt));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from
     * {@code unsuccessful_result_input.txt} and the output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code unsuccessful_result_input.txt}: EUR, {@code de-DE} for both locales, owed {@code 10,00},
         * more than the tendered {@code 5,00}, and a blank line that keeps the calculator; then {@code /exit} at the
         * next round's first prompt.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource("unsuccessful_result_input.txt");
        }
    }
}
