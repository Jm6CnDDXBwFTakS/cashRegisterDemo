package com.example.cashregister.app.repl;

import org.apache.commons.lang3.StringUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.hamcrest.core.IsEqual.equalTo;
import static org.hamcrest.core.IsInstanceOf.instanceOf;
import static org.hamcrest.core.IsNot.not;
import static org.hamcrest.core.StringContains.containsString;
import static org.hamcrest.core.StringStartsWith.startsWith;

/**
 * Runs the REPL over {@code change_all_input.txt}, which changes every value, and checks in the output that each
 * change took.
 */
@SpringBootTest(classes = ReplRunnerChangeAllInputTests.InputConfig.class)
public class ReplRunnerChangeAllInputTests extends ReplRunnerTestsBase {
    /**
     * The REPL input, a file of the input folder; see {@link ReplRunnerTestsBase#inputResource(String)}.
     */
    private static final String INPUT_FILE_NAME = "change_all_input.txt";

    /**
     * Every value is changed and the change is calculated with them: the currency to EUR, both locales to de-DE, owed
     * 5,00 and tendered 10,00 (German decimal commas, read in the new input locale), and the calculator to MOST, which
     * gives the change in 1-cent coins. The currency and the calculator are typed in lower case with spaces around
     * them, {@code " eur "} and {@code " most "}, which the REPL takes as EUR and MOST. An empty owed or tendered
     * value, which has no default, is asked again. The input then ends with {@code /exit}, signalled with
     * {@link ReplInputOutput.CheckExitException}, a normal end.
     * <p>
     * Why the output is checked: each rejected value is reported and asked again, so without these checks the test
     * would pass even if every change, or the calculation, failed.
     */
    @Test
    public void runUntilExit_changeAllInput_test() {
        final ReplInputOutput.ExitInterruptExceptionBase exit = this.completeRepl.runUntilExit();
        MatcherAssert.assertThat(exit, instanceOf(ReplInputOutput.CheckExitException.class));
        final String output = this.output();
        MatcherAssert.assertThat(output, containsString(" I: currency set to EUR"));
        MatcherAssert.assertThat(output, containsString(" I: input locale set to de-DE"));
        MatcherAssert.assertThat(output, containsString(" I: output locale set to de-DE"));
        MatcherAssert.assertThat(output, containsString(" I: owed set to 5,00"));
        MatcherAssert.assertThat(output, containsString(" I: tendered set to 10,00"));
        MatcherAssert.assertThat(output, containsString(" I: change calculator set to MOST"));
        MatcherAssert.assertThat(output, not(containsString(" E: ")));
        final int owedPrompts = StringUtils.countMatches(output, "Enter owed value");
        MatcherAssert.assertThat(owedPrompts, equalTo(2));
        MatcherAssert.assertThat(output, containsString(" Output locale: de-DE"));
        MatcherAssert.assertThat(output, containsString(" OK: "));
        MatcherAssert.assertThat(output, containsString("\"calculator\" : \"MOST\""));
        MatcherAssert.assertThat(output, containsString("\"name\" : \"1 euro cent coin\""));
    }

    /**
     * The input file keeps the spaces around {@code " eur "} and {@code " most "}: the test above relies on them to
     * check that the REPL strips its input, and an editor that trims trailing spaces would otherwise weaken it
     * silently, as the test would still pass.
     *
     * @throws IOException Not expected; the test fails if it is thrown.
     */
    @Test
    public void inputFile_keepsSpacesAroundValues_test() throws IOException {
        try (final InputStream inputStream = inputResource(INPUT_FILE_NAME)) {
            final byte[] inputBytes = inputStream.readAllBytes();
            final String input = new String(inputBytes, StandardCharsets.UTF_8);
            MatcherAssert.assertThat(input, startsWith(" eur \n"));
            MatcherAssert.assertThat(input, containsString("\n most \n"));
        }
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from {@code change_all_input.txt} and
     * the output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code change_all_input.txt}: a new value for every prompt: {@code " eur "}, {@code de-DE} for
         * both locales, owed {@code 5,00} and tendered {@code 10,00} (each after a blank line, which is asked again),
         * and {@code " most "}; then {@code /exit}.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource(INPUT_FILE_NAME);
        }
    }
}
