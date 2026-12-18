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
 * Sends text that is not plain ASCII through the REPL, both ways, to check that it decodes its input and encodes its
 * output as UTF-8. The input is a file, so this covers the scanner the REPL uses when its input is not a terminal; at a
 * terminal it reads through the console's reader instead (see {@link ReplIoConfig}).
 * <p>
 * The input, {@code non_ascii_input.txt} (UTF-8), sets the currency to EUR and both locales to {@code fr-FR}, then
 * enters the owed amount as fr-FR writes it, {@code 1 234,56}, whose digit group separator is a narrow no-break space
 * (U+202F, 3 bytes in UTF-8). The output writes amounts the fr-FR way too: the same separator, then a no-break space
 * (U+00A0) and the euro sign (U+20AC), e.g. {@code 765,44 €}. Decoding either side with another charset would garble
 * those characters, and the assertions below would fail.
 */
@SpringBootTest(classes = ReplRunnerNonAsciiInputTests.InputConfig.class)
public class ReplRunnerNonAsciiInputTests extends ReplRunnerTestsBase {
    /**
     * The fr-FR amounts are read and echoed intact, and the change is written with the euro sign: 2 000,00 € tendered
     * for 1 234,56 € owed gives 765,44 €.
     */
    @Test
    public void runUntilExit_nonAsciiInputAndOutput_test() {
        final ReplInputOutput.ExitInterruptExceptionBase exit = this.completeRepl.runUntilExit();
        MatcherAssert.assertThat(exit, instanceOf(ReplInputOutput.CheckExitException.class));
        final String output = this.output();
        MatcherAssert.assertThat(output, containsString(" I: owed set to 1\u202F234,56\u00A0\u20AC (EUR)"));
        MatcherAssert.assertThat(output, containsString(" I: tendered set to 2\u202F000,00\u00A0\u20AC (EUR)"));
        MatcherAssert.assertThat(output, containsString("\"change\" : \"765,44\u00A0\u20AC (EUR)\""));
    }

    /**
     * Spring configuration of this test: {@link TestConfig}, with the input read from {@code non_ascii_input.txt} and
     * the output kept in memory.
     */
    @Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
    static class InputConfig {
        /**
         * The input, {@code non_ascii_input.txt}: EUR, {@code fr-FR} for both locales, owed and tendered amounts whose
         * digit group separator is a narrow no-break space, and FEWEST; then {@code /exit}.
         *
         * @return The input stream of the file.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
        InputStream inputStream() {
            return inputResource("non_ascii_input.txt");
        }
    }
}
