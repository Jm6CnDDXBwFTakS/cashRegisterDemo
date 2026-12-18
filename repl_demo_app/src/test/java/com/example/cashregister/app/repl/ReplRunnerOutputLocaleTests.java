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
 * Runs the REPL over {@code output_locale_input.txt}, which sets different input and output locales ({@code de-DE}
 * and {@code en-US}), and checks that the result reports the output locale, not the input locale.
 */
@SpringBootTest(classes = ReplRunnerOutputLocaleTests.InputConfig.class)
public class ReplRunnerOutputLocaleTests extends ReplRunnerTestsBase {
    /**
     * Running the input file ends with a {@code CheckExitException}, and the REPL output reports the {@code en-US}
     * output locale, not the {@code de-DE} input locale, and writes the values in it: the owed 5,00, typed in de-DE,
     * is echoed {@code €5.00 (EUR)}, and the change, 10,00 less 5,00, is written {@code "change" : "€5.00 (EUR)"},
     * not de-DE's {@code 5,00 €} (with a no-break space, U+00A0, before the euro sign). The change line itself is
     * asserted, because the owed echo alone also holds {@code €5.00 (EUR)}. (en-US is also the default output locale,
     * so the "Output locale" line alone would not show that the setting took.)
     */
    @Test
    public void runUntilExit_reportsOutputLocale_test() {
        final ReplInputOutput.ExitInterruptExceptionBase exit = this.completeRepl.runUntilExit();
        MatcherAssert.assertThat(exit, instanceOf(ReplInputOutput.CheckExitException.class));
        final String output = this.output();
        MatcherAssert.assertThat(output, not(containsString(" E: ")));
        MatcherAssert.assertThat(output, containsString(" Output locale: en-US"));
        MatcherAssert.assertThat(output, containsString(" I: owed set to €5.00 (EUR)"));
        MatcherAssert.assertThat(output, containsString("\"change\" : \"€5.00 (EUR)\""));
        MatcherAssert.assertThat(output, not(containsString("5,00\u00A0€")));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from {@code output_locale_input.txt}
     * and the output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code output_locale_input.txt}: EUR, input locale {@code de-DE}, output locale {@code en-US},
         * owed {@code 5,00} and tendered {@code 10,00} (each after a blank line), and MOST; then {@code /exit}.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource("output_locale_input.txt");
        }
    }
}
