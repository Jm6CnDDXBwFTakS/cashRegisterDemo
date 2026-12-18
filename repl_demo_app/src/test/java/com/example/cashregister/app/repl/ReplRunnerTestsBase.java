package com.example.cashregister.app.repl;

import com.example.cashregister.core.config.CashRegisterProperties;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * Base of the tests that run the whole REPL over a scripted input file, e.g. {@code ReplRunnerBadInputTests}, and
 * check what it printed.
 * <p>
 * Each subclass declares a nested configuration class that imports {@link TestConfig} and
 * {@link InMemoryOutputConfig}, and gives its own input with an {@code inputStream()} bean, e.g.:
 * <pre>
 * &#64;Import({TestConfig.class, ReplRunnerTestsBase.InMemoryOutputConfig.class})
 * static class InputConfig {
 *     &#64;Bean
 *     &#64;Primary
 *     &#64;Qualifier(ReplIoConfig.INPUT_STREAM_QUALIFIER)
 *     InputStream inputStream() {
 *         return inputResource("bad_input.txt");
 *     }
 * }
 * </pre>
 * How the test's stream replaces the real one: the REPL asks for its stream by the qualifier
 * {@link ReplIoConfig#INPUT_STREAM_QUALIFIER}, which both beans match (the real one by its name, the test's by its
 * {@code @Qualifier}), and of two matches Spring injects the {@code @Primary} one. No bean definition is overridden,
 * so the two can be declared in any order.
 * <p>
 * Why the configuration class is not annotated {@code @Configuration}: {@link TestConfig} scans this package, so an
 * annotated class would join every test's context, and every test's input stream would then be {@code @Primary}. A
 * plain class is used only by the test that names it in {@code @SpringBootTest(classes = ...)}; its {@code @Import}
 * and {@code @Bean} methods are processed all the same.
 * The input files are in {@code src/test/resources/com/example/cashregister/app/repl/input}, one line per answer to a prompt;
 * they double as sample input for trying the REPL by hand.
 */
abstract class ReplRunnerTestsBase {
    /**
     * The classpath folder of the input files.
     */
    private static final String INPUT_DIRECTORY = "/com/example/cashregister/app/repl/input/";

    /**
     * The REPL under test.
     */
    @Autowired
    CompleteRepl completeRepl;

    /**
     * The settings bean the REPL changes; see {@link #after()}.
     */
    @Autowired
    CashRegisterProperties cashRegisterProperties;

    /**
     * What the REPL wrote; see {@link InMemoryOutputConfig}.
     */
    @Autowired
    ByteArrayOutputStream outputStream;

    /**
     * The REPL changes the currency and locales in the settings bean of this Spring context, which Spring's test
     * context cache keeps for any later test with the same configuration; reload it so the next test starts from the
     * {@code cash_register.properties} defaults.
     */
    @AfterEach
    public void after() {
        this.cashRegisterProperties.removeSystemPropertiesOverrides();
    }

    /**
     * Everything the REPL has written so far, decoded as UTF-8, as the REPL writes it.
     *
     * @return The output.
     */
    final String output() {
        return this.outputStream.toString(StandardCharsets.UTF_8);
    }

    /**
     * Opens an input file of the input folder, e.g. {@code inputResource("bad_input.txt")}.
     *
     * @param fileName The file name, without the folder.
     *
     * @return The file's stream; {@code null} when there is no such file.
     */
    static InputStream inputResource(final String fileName) {
        final String resourceName = INPUT_DIRECTORY + fileName;
        return ReplRunnerTestsBase.class.getResourceAsStream(resourceName);
    }

    /**
     * Replaces {@link ReplIoConfig#outputStream()} with an in-memory stream, as the input stream is replaced (see the
     * class comment); the return type is {@link ByteArrayOutputStream}, so the test can autowire it and read the
     * output.
     * <p>
     * A plain class rather than a {@code @Configuration}, for the reason given in the class comment.
     */
    static class InMemoryOutputConfig {
        /**
         * The in-memory output stream.
         *
         * @return A new, empty in-memory stream.
         */
        @Bean
        @Primary
        @Qualifier(ReplIoConfig.OUTPUT_STREAM_QUALIFIER)
        ByteArrayOutputStream outputStream() {
            return new ByteArrayOutputStream();
        }
    }
}
