package com.example.cashregister.app.repl;

import org.apache.commons.lang3.StringUtils;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;

import java.io.InputStream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

/**
 * Runs the REPL over {@code use_defaults_input.txt}, which keeps the defaults, where there are any, by entering blank
 * lines.
 */
@SpringBootTest(classes = ReplRunnerUseDefaultsInputTests.InputConfig.class)
public class ReplRunnerUseDefaultsInputTests extends ReplRunnerTestsBase {
    /**
     * Runs the REPL through {@link CompleteRepl#repl()}, the method Spring Shell invokes for the {@code repl} command.
     * The blank lines keep the defaults, USD and en-US, and the change of 5.00 from 10.00 is calculated once, with no
     * error and no value asked again. The input ends with {@code /exit}, which {@link CompleteRepl#repl()} handles, so
     * the command returns normally and reports that the REPL was exited.
     */
    @Test
    public void repl_useDefaults_test() {
        this.completeRepl.repl();
        final String output = this.output();
        MatcherAssert.assertThat(output, not(containsString(" E: ")));
        MatcherAssert.assertThat(StringUtils.countMatches(output, " OK: "), equalTo(1));
        MatcherAssert.assertThat(output, containsString(" Output locale: en-US"));
        MatcherAssert.assertThat(output, containsString("$5.00 (USD)"));
        MatcherAssert.assertThat(output, containsString(" I: exited the REPL"));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from {@code use_defaults_input.txt}
     * and the output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code use_defaults_input.txt}: blank lines that keep the currency, both locales and the
         * calculator, with owed {@code 5.00} and tendered {@code 10.00}; then {@code /exit}.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource("use_defaults_input.txt");
        }
    }
}
